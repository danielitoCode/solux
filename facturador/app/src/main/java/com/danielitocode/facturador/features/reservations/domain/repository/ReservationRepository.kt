package com.danielitocode.facturador.features.reservations.domain.repository

import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.infrastructure.sync.SyncWrite

data class CreateReservationInput(
    val id: String,
    val customerName: String,
    val customerEmail: String,
    val customerPhone: String,
    val serviceCategory: String,
    val preferredDate: String,
    val preferredTimeSlot: String,
    val address: String = "",
    val notes: String? = null
)

interface ReservationRepository {
    suspend fun getIncoming(): Result<List<Reservation>>
    suspend fun getById(id: String): Result<Reservation>
    suspend fun getByTrackingCode(code: String): Result<Reservation>
    suspend fun create(input: CreateReservationInput): Result<SyncWrite<Reservation>>
    suspend fun updateStatus(id: String, status: ReservationStatus): Result<SyncWrite<Reservation>>
    suspend fun updateCriteria(
        id: String,
        notes: String? = null,
        preferredDate: String? = null,
        preferredTimeSlot: String? = null,
        serviceCategory: String? = null,
        assignedTo: String? = null
    ): Result<Reservation>
    suspend fun setMaterials(id: String, materials: List<ReservationMaterial>): Result<Reservation>
    suspend fun cancel(id: String, reason: String?): Result<Reservation>
}
