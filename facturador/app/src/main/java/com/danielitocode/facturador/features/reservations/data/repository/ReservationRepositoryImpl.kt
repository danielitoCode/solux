package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.mapper.toCacheEntity
import com.danielitocode.facturador.features.reservations.data.mapper.toDomain
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository
import com.danielitocode.facturador.infrastructure.cache.ReservationCacheDao
import com.danielitocode.facturador.infrastructure.network.NetworkMonitor
import com.danielitocode.facturador.infrastructure.sync.MutationTypes
import com.danielitocode.facturador.infrastructure.sync.MutationQueue
import com.danielitocode.facturador.infrastructure.sync.QueueResult
import com.danielitocode.facturador.infrastructure.sync.SyncWrite
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

class ReservationRepositoryImpl(
    private val remote: ReservationRemoteDataSource,
    private val cache: ReservationCacheDao,
    private val networkMonitor: NetworkMonitor,
    private val mutationQueue: MutationQueue
) : ReservationRepository {

    override suspend fun getIncoming(): Result<List<Reservation>> = runCatching {
        if (networkMonitor.isOnline()) {
            try {
                val remoteList = remote.listAll().map { it.toDomain() }
                cache.replaceAll(remoteList.map { it.toCacheEntity() })
                remoteList.filter {
                    it.status != ReservationStatus.COMPLETED &&
                        it.status != ReservationStatus.CANCELLED
                }
            } catch (_: Exception) {
                cache.listIncoming().map { it.toDomain() }
                    .ifEmpty { throw IllegalStateException("Sin trabajos en caché") }
            }
        } else {
            cache.listIncoming().map { it.toDomain() }
                .ifEmpty { error("Sin conexión y sin trabajos en caché") }
        }
    }

    override suspend fun getById(id: String): Result<Reservation> = runCatching {
        if (networkMonitor.isOnline()) {
            try {
                val remoteItem = remote.getById(id)?.toDomain()
                    ?: error("Trabajo no encontrado")
                cache.upsert(remoteItem.toCacheEntity())
                remoteItem
            } catch (e: Exception) {
                cache.getById(id)?.toDomain() ?: throw e
            }
        } else {
            cache.getById(id)?.toDomain()
                ?: error("Sin conexión y trabajo no está en caché")
        }
    }

    override suspend fun getByTrackingCode(code: String): Result<Reservation> = runCatching {
        if (networkMonitor.isOnline()) {
            try {
                val remoteItem = remote.getByTrackingCode(code)?.toDomain()
                    ?: error("Código de seguimiento no encontrado")
                cache.upsert(remoteItem.toCacheEntity())
                remoteItem
            } catch (e: Exception) {
                cache.getByTrackingCode(code)?.toDomain() ?: throw e
            }
        } else {
            cache.getByTrackingCode(code)?.toDomain()
                ?: error("Sin conexión y código no está en caché")
        }
    }

    override suspend fun updateStatus(
        id: String,
        status: ReservationStatus
    ): Result<SyncWrite<Reservation>> {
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
            val base = cache.getById(id)?.toDomain()
                ?: runCatching { remote.getById(id)?.toDomain() }.getOrNull()
                ?: error("Trabajo no encontrado")
            val updated = base.copy(status = status)
            cache.upsert(updated.toCacheEntity())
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
        val fields = buildMap<String, Any?> {
            if (notes != null) put("notes", notes)
            if (preferredDate != null) put("preferred_date", preferredDate)
            if (preferredTimeSlot != null) put("preferred_time_slot", preferredTimeSlot)
            if (serviceCategory != null) put("service_category", serviceCategory)
            if (assignedTo != null) put("assigned_to", assignedTo)
        }
        if (fields.isEmpty()) {
            return@runCatching getById(id).getOrThrow()
        }
        val updated = remote.updateFields(id, fields).toDomain()
        cache.upsert(updated.toCacheEntity())
        updated
    }

    override suspend fun setMaterials(
        id: String,
        materials: List<ReservationMaterial>
    ): Result<Reservation> = runCatching {
        getById(id).getOrThrow()
    }

    override suspend fun cancel(id: String, reason: String?): Result<Reservation> = runCatching {
        val fields = buildMap<String, Any?> {
            put("status", ReservationStatus.CANCELLED.toDb())
            if (reason != null) put("notes", reason)
        }
        val updated = remote.updateFields(id, fields).toDomain()
        cache.upsert(updated.toCacheEntity())
        updated
    }
}
