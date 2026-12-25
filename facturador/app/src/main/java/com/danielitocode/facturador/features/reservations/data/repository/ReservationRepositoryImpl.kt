package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.mapper.toCacheEntity
import com.danielitocode.facturador.features.reservations.data.mapper.toDomain
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.repository.CreateReservationInput
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository
import com.danielitocode.facturador.infrastructure.cache.ReservationCacheDao
import com.danielitocode.facturador.infrastructure.cache.UserScopedCacheCleaner
import com.danielitocode.facturador.infrastructure.cache.CachedReservationWorkAccessEntity
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationWorkAccess
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.infrastructure.network.NetworkMonitor
import com.danielitocode.facturador.infrastructure.sync.MutationTypes
import com.danielitocode.facturador.infrastructure.sync.MutationQueue
import com.danielitocode.facturador.infrastructure.sync.QueueResult
import com.danielitocode.facturador.infrastructure.sync.SyncWrite
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.OffsetDateTime
import java.util.UUID

class ReservationRepositoryImpl(
    private val remote: ReservationRemoteDataSource,
    private val cache: ReservationCacheDao,
    private val networkMonitor: NetworkMonitor,
    private val mutationQueue: MutationQueue,
    private val cacheCleaner: UserScopedCacheCleaner
) : ReservationRepository {


    override suspend fun listOperationalUsers(role: String) = runCatching {
        remote.listOperationalUsers(role).map {
            com.danielitocode.facturador.features.reservations.domain.entities.OperationalUser(
                id = it.id,
                fullName = it.fullName,
                email = it.email,
                operationalRole = it.operationalRole
            )
        }
    }

    override suspend fun getWorkAssignmentHistory(reservationId: String) = runCatching {
        remote.getWorkAssignmentHistory(reservationId).map {
            com.danielitocode.facturador.features.reservations.domain.entities.WorkAssignmentEvent(
                eventId = it.eventId,
                eventType = it.eventType,
                targetUserId = it.targetUserId,
                targetName = it.targetName,
                targetRole = it.targetRole,
                actorId = it.actorId,
                actorName = it.actorName,
                createdAt = it.createdAt
            )
        }
    }

    override suspend fun getWorkAccess(reservationId: String): Result<ReservationWorkAccess> = runCatching {
        val userId = currentUserId()
        if (!networkMonitor.isOnline()) {
            val cachedAccess = cache.getWorkAccess(reservationId, userId)
                ?: error("Sin conexión y sin permisos de trabajo en caché")
            val cachedReservation = cache.getById(reservationId, userId)
                ?: error("Sin conexión y sin estado de trabajo en caché")
            ReservationWorkAccess(
                engineerId = cachedAccess.engineerId,
                activeOperatorIds = cachedAccess.activeOperatorIds
                    .split(',')
                    .filter(String::isNotBlank)
                    .toSet(),
                reservationStatus = ReservationStatus.fromDb(cachedReservation.status)
            )
        }

        try {
            val reservation = remote.getById(reservationId)
            if (reservation == null) {
                cache.deleteForUser(reservationId, userId)
                cache.deleteWorkAccess(reservationId, userId)
                throw NoSuchElementException("Trabajo no encontrado o sin acceso")
            }

            val events = remote.getWorkAssignmentHistory(reservationId)
            val activeOperatorIds = linkedSetOf<String>()
            events.sortedBy { it.createdAt }.forEach { event ->
                when (event.eventType) {
                    "operator_assigned" -> activeOperatorIds.add(event.targetUserId)
                    "operator_removed" -> activeOperatorIds.remove(event.targetUserId)
                }
            }

            cache.upsertWorkAccess(
                CachedReservationWorkAccessEntity(
                    reservationId = reservationId,
                    accessUserId = userId,
                    engineerId = reservation.assignedTo,
                    activeOperatorIds = activeOperatorIds.joinToString(",")
                )
            )
            ReservationWorkAccess(
                engineerId = reservation.assignedTo,
                activeOperatorIds = activeOperatorIds,
                reservationStatus = reservation.status
            )
        } catch (error: Exception) {
            if (error is NoSuchElementException) throw error
            if (error.isAuthorizationFailure()) {
                cache.deleteForUser(reservationId, userId)
                cache.deleteWorkAccess(reservationId, userId)
                throw error
            }
            val cachedAccess = cache.getWorkAccess(reservationId, userId)
                ?: throw error
            val cachedReservation = cache.getById(reservationId, userId)
                ?: throw error
            ReservationWorkAccess(
                engineerId = cachedAccess.engineerId,
                activeOperatorIds = cachedAccess.activeOperatorIds
                    .split(',')
                    .filter(String::isNotBlank)
                    .toSet(),
                reservationStatus = ReservationStatus.fromDb(cachedReservation.status)
            )
        }
    }

    override suspend fun assignEngineer(reservationId: String, engineerId: String?): Result<Unit> =
        runCatching {
            remote.assignEngineer(reservationId, engineerId)
            cache.deleteWorkAccess(reservationId, currentUserId())
        }

    override suspend fun setOperator(
        reservationId: String,
        operatorId: String,
        assigned: Boolean
    ): Result<Unit> = runCatching {
        remote.setOperator(reservationId, operatorId, assigned)
        cache.deleteWorkAccess(reservationId, currentUserId())
    }

    override suspend fun getIncoming(): Result<List<Reservation>> = runCatching {
        val userId = currentUserId()
        if (networkMonitor.isOnline()) {
            try {
                val remoteList = remote.listAll().map { it.toDomain() }
                cache.replaceAll(remoteList.map { it.toCacheEntity().copy(accessUserId = userId) }, userId)
                remoteList.filter {
                    it.status != ReservationStatus.COMPLETED &&
                        it.status != ReservationStatus.CANCELLED
                }
            } catch (error: Exception) {
                if (error.isAuthorizationFailure()) {
                    cache.clearRemoteForUser(userId)
                    cache.clearWorkAccessForUser(userId)
                    throw error
                }
                cache.listIncoming(userId).map { it.toDomain() }
                    .ifEmpty { throw IllegalStateException("Sin trabajos en caché") }
            }
        } else {
            cache.listIncoming(userId).map { it.toDomain() }
                .ifEmpty { error("Sin conexión y sin trabajos en caché") }
        }
    }

    override suspend fun getById(id: String): Result<Reservation> = runCatching {
        val userId = currentUserId()
        if (networkMonitor.isOnline()) {
            try {
                val dto = remote.getById(id)
                if (dto == null) {
                    cache.deleteForUser(id, userId)
                    cache.deleteWorkAccess(id, userId)
                    throw NoSuchElementException("Trabajo no encontrado")
                }
                val remoteItem = dto.toDomain()
                cache.upsert(remoteItem.toCacheEntity().copy(accessUserId = userId))
                remoteItem
            } catch (e: Exception) {
                if (e is NoSuchElementException) throw e
                if (e.isAuthorizationFailure()) {
                    cache.deleteForUser(id, userId)
                    cache.deleteWorkAccess(id, userId)
                    throw e
                }
                cache.getById(id, userId)?.toDomain() ?: throw e
            }
        } else {
            cache.getById(id, userId)?.toDomain()
                ?: error("Sin conexión y trabajo no está en caché")
        }
    }

    override suspend fun getByTrackingCode(code: String): Result<Reservation> = runCatching {
        val userId = currentUserId()
        if (networkMonitor.isOnline()) {
            try {
                val dto = remote.getByTrackingCode(code)
                if (dto == null) {
                    cache.deleteByTrackingCodeForUser(code, userId)
                    throw NoSuchElementException("Código de seguimiento no encontrado")
                }
                val remoteItem = dto.toDomain()
                cache.upsert(remoteItem.toCacheEntity().copy(accessUserId = userId))
                remoteItem
            } catch (e: Exception) {
                if (e is NoSuchElementException) throw e
                if (e.isAuthorizationFailure()) {
                    val cached = cache.getByTrackingCode(code, userId)
                    cache.deleteByTrackingCodeForUser(code, userId)
                    cached?.let { cache.deleteWorkAccess(it.id, userId) }
                    throw e
                }
                cache.getByTrackingCode(code, userId)?.toDomain() ?: throw e
            }
        } else {
            cache.getByTrackingCode(code, userId)?.toDomain()
                ?: error("Sin conexión y código no está en caché")
        }
    }

    override suspend fun create(input: CreateReservationInput): Result<SyncWrite<Reservation>> = runCatching {
        require(input.id.isNotBlank()) { "ID de trabajo vacío" }
        require(input.customerName.isNotBlank()) { "Nombre de cliente obligatorio" }
        require(input.customerEmail.isNotBlank()) { "Correo de cliente obligatorio" }
        require(input.customerPhone.isNotBlank()) { "Teléfono de cliente obligatorio" }
        require(input.serviceCategory.isNotBlank()) { "Tipo de servicio obligatorio" }
        require(input.preferredDate.isNotBlank()) { "Fecha obligatoria" }
        require(input.preferredTimeSlot.isNotBlank()) { "Horario obligatorio" }

        val userId = currentUserId()
        val now = OffsetDateTime.now().toString()
        val local = Reservation(
            id = input.id,
            trackingCode = "LOCAL-${input.id.take(8).uppercase()}",
            customerName = input.customerName.trim(),
            customerEmail = input.customerEmail.trim(),
            customerPhone = input.customerPhone.trim(),
            serviceCategory = input.serviceCategory.trim(),
            preferredDate = input.preferredDate,
            preferredTimeSlot = input.preferredTimeSlot.trim(),
            address = input.address.trim(),
            notes = input.notes?.trim()?.ifBlank { null },
            status = ReservationStatus.PENDING,
            source = "direct",
            intent = "install",
            createdAt = now,
            updatedAt = now
        )
        cache.upsert(local.toCacheEntity().copy(accessUserId = userId))

        val payload = buildJsonObject {
            put("reservationId", input.id)
            put("customerName", local.customerName)
            put("customerEmail", local.customerEmail)
            put("customerPhone", local.customerPhone)
            put("serviceCategory", local.serviceCategory)
            put("preferredDate", local.preferredDate)
            put("preferredTimeSlot", local.preferredTimeSlot)
            put("address", local.address)
            put("notes", local.notes)
        }
        val result = mutationQueue.enqueueOrExecute(
            type = MutationTypes.CREATE_RESERVATION,
            payload = payload,
            idempotencyKey = "create_reservation_${input.id}"
        ).getOrThrow()

        if (result is QueueResult.Queued) {
            SyncWrite(data = local, queued = true)
        } else {
            val synced = remote.getById(input.id)?.toDomain()
                ?: error("Trabajo creado en servidor, pero no se pudo recuperar")
            cache.upsert(synced.toCacheEntity().copy(accessUserId = userId))
            SyncWrite(data = synced, queued = false)
        }
    }

    override suspend fun updateStatus(
        id: String,
        status: ReservationStatus
    ): Result<SyncWrite<Reservation>> {
        val userId = runCatching { currentUserId() }.getOrElse { return Result.failure(it) }
        val key = "status_${id}_${status.toDb()}_${UUID.randomUUID()}"
        val payload = buildJsonObject {
            put("reservationId", id)
            put("status", status.toDb())
        }
        return mutationQueue.enqueueOrExecute(
            type = MutationTypes.UPDATE_RESERVATION_STATUS,
            payload = payload,
            idempotencyKey = key
        ).map { result ->
            val base = cache.getById(id, userId)?.toDomain()
                ?: runCatching { remote.getById(id)?.toDomain() }.getOrNull()
                ?: error("Trabajo no encontrado")
            val updated = base.copy(status = status)
            cache.upsert(updated.toCacheEntity().copy(accessUserId = userId))
            SyncWrite(
                data = updated,
                queued = result is QueueResult.Queued
            )
        }
    }

    override suspend fun updateCriteria(
        id: String,
        notes: String?,
        preferredDate: String?,
        preferredTimeSlot: String?,
        serviceCategory: String?,
        assignedTo: String?
    ): Result<Reservation> = runCatching {
        val userId = currentUserId()
        require(assignedTo == null) { "La asignación de Ingeniero requiere RPC de asignación" }
        val fields = buildMap<String, Any?> {
            if (notes != null) put("notes", notes)
        }
        if (fields.isEmpty()) {
            return@runCatching getById(id).getOrThrow()
        }
        val updated = remote.updateFields(id, fields).toDomain()
        cache.upsert(updated.toCacheEntity().copy(accessUserId = userId))
        updated
    }

    override suspend fun setMaterials(
        id: String,
        materials: List<ReservationMaterial>
    ): Result<Reservation> = runCatching {
        getById(id).getOrThrow()
    }

    override suspend fun cancel(id: String, reason: String?): Result<Reservation> = runCatching {
        val userId = currentUserId()
        val fields = buildMap<String, Any?> {
            put("status", ReservationStatus.CANCELLED.toDb())
            if (reason != null) put("notes", reason)
        }
        val updated = remote.updateFields(id, fields).toDomain()
        cache.upsert(updated.toCacheEntity().copy(accessUserId = userId))
        updated
    }
    private suspend fun currentUserId(): String {
        val userId = remote.currentUserId() ?: error("Sesión no disponible")
        cacheCleaner.ensureOwner(userId)
        return userId
    }
}


private fun Throwable.isAuthorizationFailure(): Boolean {
    val message = generateSequence(this) { it.cause }
        .mapNotNull { it.message }
        .joinToString(" ")
        .lowercase()
    return listOf(
        "forbidden",
        "unauthorized",
        "not authorized",
        "not assigned",
        "permission denied",
        "row-level security",
        "42501",
        "http 401",
        "http 403"
    ).any(message::contains)
}
