package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.mapper.toDomain
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository

class ReservationRepositoryImpl(
    private val remote: ReservationRemoteDataSource
) : ReservationRepository {

    override suspend fun getIncoming(): Result<List<Reservation>> = runCatching {
        remote.listAll()
            .map { it.toDomain() }
            .filter { it.status != ReservationStatus.COMPLETED && it.status != ReservationStatus.CANCELLED }
    }

    override suspend fun getById(id: String): Result<Reservation> = runCatching {
        remote.getById(id)?.toDomain()
            ?: error("Trabajo no encontrado")
    }

    override suspend fun getByTrackingCode(code: String): Result<Reservation> = runCatching {
        remote.getByTrackingCode(code)?.toDomain()
            ?: error("Código de seguimiento no encontrado")
    }

    override suspend fun updateStatus(
        id: String,
        status: ReservationStatus
    ): Result<Reservation> = runCatching {
        remote.updateStatus(id, status).toDomain()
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
        remote.updateFields(id, fields).toDomain()
    }

    override suspend fun setMaterials(
        id: String,
        materials: List<ReservationMaterial>
    ): Result<Reservation> = runCatching {
        // Materials panel del web usa tablas/work flow aparte; por ahora no-op + reload
        getById(id).getOrThrow()
    }

    override suspend fun cancel(id: String, reason: String?): Result<Reservation> = runCatching {
        val fields = buildMap<String, Any?> {
            put("status", ReservationStatus.CANCELLED.toDb())
            if (reason != null) put("notes", reason)
        }
        remote.updateFields(id, fields).toDomain()
    }
}
