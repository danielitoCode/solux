package com.danielitocode.facturador.infrastructure.sync

import com.danielitocode.facturador.infrastructure.network.NetworkStatus
import com.danielitocode.facturador.infrastructure.security.OfflineLeaseStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject

/**
 * Cola offline-first:
 * - Con red: intenta ejecutar ya; si falla de red, encola.
 * - Sin red: encola y programa WorkManager.
 * El usuario no sincroniza a mano.
 */
class MutationQueue(
    private val dao: PendingMutationDao,
    private val executor: MutationExecution,
    private val networkMonitor: NetworkStatus,
    private val syncScheduler: SyncScheduling,
    private val offlineLeaseStore: OfflineLeaseStore
) {

    fun observePendingCount(): Flow<Int> = flow {
        val actor = currentActorUserId()
        if (actor == null) emit(0) else emitAll(dao.observePendingCount(actor))
    }
    fun observeRejectedCount(): Flow<Int> = flow {
        val actor = currentActorUserId()
        if (actor == null) emit(0) else emitAll(dao.observeRejectedCount(actor))
    }
    suspend fun listRejected(limit: Int = 50): List<PendingMutationEntity> {
        val actor = currentActorUserId() ?: return emptyList()
        return dao.listRejected(actor, limit)
    }

    /** Encola snapshots en orden, incluso con red, para evitar sobrescrituras fuera de orden. */
    suspend fun enqueuePending(
        type: String,
        payload: JsonObject,
        idempotencyKey: String
    ): Result<QueueResult> = runCatching {
        val actorUserId = actorUserIdForEnqueue(type)
        val existing = dao.findByKey(idempotencyKey, actorUserId)
        if (existing != null && existing.actorUserId != actorUserId) {
            error("La operación pertenece a otra sesión")
        }
        if (existing?.status == MutationStatus.REJECTED.name) {
            error(existing.lastError ?: "Operación rechazada por permisos vigentes")
        }
        if (existing != null) {
            if (existing.status == MutationStatus.FAILED.name) {
                if (!networkMonitor.isOnline()) ensureOfflineLeaseScope(type, actorUserId)
                dao.updateProgress(
                    id = existing.id,
                    actorUserId = actorUserId,
                    status = MutationStatus.PENDING.name,
                    attempts = existing.attempts,
                    lastError = null
                )
                syncScheduler.enqueueNow()
            }
            return@runCatching QueueResult.Queued(existing.id)
        }
        if (!networkMonitor.isOnline()) ensureOfflineLeaseScope(type, actorUserId)
        val id = insertPending(type, payload.toString(), idempotencyKey, actorUserId, lastError = null)
        syncScheduler.enqueueNow()
        QueueResult.Queued(id)
    }

    /**
     * @return [QueueResult.Executed] si se aplicó en remoto,
     * [QueueResult.Queued] si quedó pendiente para sync automático.
     */
    suspend fun enqueueOrExecute(
        type: String,
        payload: JsonObject,
        idempotencyKey: String
    ): Result<QueueResult> = runCatching {
        val actorUserId = actorUserIdForEnqueue(type)
        val existing = dao.findByKey(idempotencyKey, actorUserId)
        if (existing != null && existing.actorUserId != actorUserId) {
            error("La operación pertenece a otra sesión")
        }
        if (existing?.status == MutationStatus.REJECTED.name) {
            error(existing.lastError ?: "Operación rechazada por permisos vigentes")
        }
        if (existing != null && existing.status != MutationStatus.FAILED.name) {
            return@runCatching QueueResult.Queued(existing.id)
        }

        val payloadJson = payload.toString()

        if (networkMonitor.isOnline()) {
            val executed = ActorSessionLock.mutex.withLock {
                executor.execute(type, payloadJson, actorUserId)
            }
            if (executed.isSuccess) {
                if (existing != null) dao.delete(existing.id, actorUserId)
                return@runCatching QueueResult.Executed
            }
            val error = executed.exceptionOrNull() ?: IllegalStateException("Error de sincronización")
            if (isPermanentRejection(error)) {
                if (existing != null) {
                    dao.updateProgress(
                        id = existing.id,
                        actorUserId = actorUserId,
                        status = MutationStatus.REJECTED.name,
                        attempts = existing.attempts + 1,
                        lastError = error.message?.take(500)
                    )
                }
                throw error
            }
            // Fallo transitorio en línea: conservar la fila e identidad original.
            if (!networkMonitor.isOnline()) ensureOfflineLeaseScope(type, actorUserId)
            val id = if (existing != null) {
                dao.updateProgress(
                    id = existing.id,
                    actorUserId = actorUserId,
                    status = MutationStatus.PENDING.name,
                    attempts = existing.attempts,
                    lastError = error.message?.take(500)
                )
                existing.id
            } else {
                insertPending(type, payloadJson, idempotencyKey, actorUserId, error.message)
            }
            syncScheduler.enqueueNow()
            QueueResult.Queued(id)
        } else {
            ensureOfflineLeaseScope(type, actorUserId)
            val id = if (existing != null) {
                dao.updateProgress(
                    id = existing.id,
                    actorUserId = actorUserId,
                    status = MutationStatus.PENDING.name,
                    attempts = existing.attempts,
                    lastError = "offline"
                )
                existing.id
            } else {
                insertPending(type, payloadJson, idempotencyKey, actorUserId, lastError = "offline")
            }
            syncScheduler.enqueueNow()
            QueueResult.Queued(id)
        }
    }

    /** Marca conflicto resuelto solo después de aplicar USE_REMOTE o rebasar KEEP_LOCAL.
     * La fila original queda auditada como RESOLVED; nunca se reescribe su payload.
     */
    suspend fun resolveConflictForReservation(
        reservationId: String,
        resolution: ConflictResolution
    ): Boolean {
        require(reservationId.isNotBlank())
        val actor = currentActorUserId() ?: error("Sesión no disponible")
        val needle = "\"reservationId\":\"" + reservationId + "\""
        val conflict = dao.listConflicts(actor).firstOrNull { needle in it.payloadJson } ?: return false
        return dao.resolveConflict(
            id = conflict.id,
            actorUserId = actor,
            resolution = "resolved:" + resolution.name.lowercase()
        ) == 1
    }

    suspend fun processPending(max: Int = 25, expectedActorUserId: String? = null): Int {
        if (!networkMonitor.isOnline()) return 0
        val currentActor = executor.currentUserId() ?: return 0
        if (expectedActorUserId != null && currentActor != expectedActorUserId) return 0
        val batch = dao.listReady(actorUserId = currentActor, limit = max)
        var done = 0
        for (item in batch) {
            val actorBeforeMutation = executor.currentUserId() ?: return done
            if (actorBeforeMutation != currentActor ||
                (expectedActorUserId != null && actorBeforeMutation != expectedActorUserId)
            ) return done
            if (item.actorUserId.isNullOrBlank() || item.actorUserId != actorBeforeMutation) {
                dao.updateProgress(
                    id = item.id,
                    actorUserId = currentActor,
                    status = MutationStatus.REJECTED.name,
                    attempts = item.attempts,
                    lastError = "actor_session_changed"
                )
                continue
            }
            dao.updateProgress(
                id = item.id,
                actorUserId = currentActor,
                status = MutationStatus.RUNNING.name,
                attempts = item.attempts + 1,
                lastError = null
            )
            // Releer actor inmediatamente antes de ejecutar; RPC/RLS vuelve a validar permisos y asignación.
            val actorAtExecution = executor.currentUserId()
            if (actorAtExecution != item.actorUserId) {
                dao.updateProgress(
                    id = item.id,
                    actorUserId = currentActor,
                    status = if (actorAtExecution == null) MutationStatus.FAILED.name else MutationStatus.REJECTED.name,
                    attempts = item.attempts + 1,
                    lastError = if (actorAtExecution == null) "session_unavailable_before_sync" else "actor_session_changed"
                )
                if (actorAtExecution == null) return done
                continue
            }
            val result = ActorSessionLock.mutex.withLock {
                executor.execute(item.type, item.payloadJson, item.actorUserId)
            }
            if (result.isSuccess) {
                dao.delete(item.id, currentActor)
                done++
            } else {
                val error = result.exceptionOrNull()?.message.orEmpty()
                val status = when {
                    item.type == MutationTypes.SAVE_BUSINESS_ESTIMATE &&
                        error.contains("business_estimate_conflict", ignoreCase = true) ->
                        MutationStatus.CONFLICT
                    isPermanentRejection(result.exceptionOrNull() ?: Exception(error)) ->
                        MutationStatus.REJECTED
                    else -> MutationStatus.FAILED
                }
                dao.updateProgress(
                    id = item.id,
                    actorUserId = currentActor,
                    status = status.name,
                    attempts = item.attempts + 1,
                    lastError = error.take(500)
                )
                // Un conflicto rompe la secuencia: no ejecutar snapshots posteriores
                // sobre una base remota cuyo estado ya diverge del estado local.
                if (status == MutationStatus.CONFLICT) return done
            }
        }
        return done
    }


    private suspend fun currentActorUserId(): String? =
        executor.currentUserId() ?: offlineLeaseStore.storedUserId()?.takeIf {
            offlineLeaseStore.validate(it) != null
        }

    private suspend fun actorUserIdForEnqueue(type: String): String {
        val online = networkMonitor.isOnline()
        val authenticatedUserId = runCatching { executor.currentUserId() }.getOrNull()
        if (online) return authenticatedUserId ?: error("Sesión no disponible")

        val leaseUserId = offlineLeaseStore.storedUserId()
            ?: error("offline_lease_missing")
        if (authenticatedUserId != null && authenticatedUserId != leaseUserId) {
            error("offline_lease_user_mismatch")
        }
        ensureOfflineLeaseScope(type, leaseUserId)
        return leaseUserId
    }

    private fun ensureOfflineLeaseScope(type: String, userId: String) {
        val lease = offlineLeaseStore.validate(userId)
            ?: error("offline_lease_invalid_or_expired")
        if ("jobs.read_team" !in lease.offlineScopes) error("offline_scope_not_granted")
        val requiredScopes = when (type) {
            MutationTypes.SAVE_BUSINESS_ESTIMATE,
            MutationTypes.SAVE_TECHNICAL_SURVEY -> {
                if (lease.role != "ingeniero") error("offline_role_not_authorized")
                setOf("jobs.budget.write", "jobs.forecast.write")
            }
            MutationTypes.ADD_RESERVATION_MATERIAL -> {
                if (lease.role != "operador") error("offline_role_not_authorized")
                setOf("jobs.consumption.write")
            }
            MutationTypes.CLOSE_RESERVATION_JOB -> {
                if (lease.role != "ingeniero") error("offline_role_not_authorized")
                setOf("jobs.close")
            }
            else -> emptySet()
        }
        if (requiredScopes.isEmpty() || !lease.offlineScopes.containsAll(requiredScopes)) {
            error("offline_scope_not_granted")
        }
    }

    private fun isPermanentRejection(error: Throwable): Boolean {
        val message = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return listOf(
            "forbidden",
            "permission denied",
            "row-level security",
            "rls",
            "http 401",
            "http 403",
            "not assigned",
            "not authorized",
            "unauthorized",
            "only_admin",
            "only_assigned",
            "only_engineer",
            "engineer_reservation_fields_restricted",
            "invalid_engineer",
            "invalid_operator",
            "terminal_reservation",
            "terminal_reservation_assignment_immutable",
            "reservation_not_found",
            "not_in_progress",
            "42501",
            "status_transition",
            "invalid_technical_survey_payload",
            "technical_survey_locked_after_completion",
            "terminal_reservation_estimate_immutable",
            "business_estimate_consumable_id_conflict",
            "business_estimate_customer_material_id_conflict",
            "business_estimate_duplicate_ids",
            "invalid_business_estimate_payload",
            "invalid_business_estimate_sync_parameters",
            "reservation_assignment_actor_mismatch",
            "reservation_initial_status_must_be_pending",
            "reservation_creator_immutable",
            "invalid_reservation_parameters",
            "tipo de mutación desconocido"
        ).any(message::contains)
    }

    private suspend fun insertPending(
        type: String,
        payloadJson: String,
        idempotencyKey: String,
        actorUserId: String,
        lastError: String?
    ): Long {
        val insertedId = dao.insert(
            PendingMutationEntity(
                type = type,
                payloadJson = payloadJson,
                idempotencyKey = idempotencyKey,
                status = MutationStatus.PENDING.name,
                lastError = lastError,
                actorUserId = actorUserId
            )
        )
        if (insertedId >= 0L) return insertedId
        return dao.findByKey(idempotencyKey, actorUserId)?.id
            ?: error("mutation_enqueue_conflict")
    }
}

sealed class QueueResult {
    data object Executed : QueueResult()
    data class Queued(val localId: Long) : QueueResult()
}
