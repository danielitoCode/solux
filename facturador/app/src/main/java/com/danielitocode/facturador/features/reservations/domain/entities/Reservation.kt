package com.danielitocode.facturador.features.reservations.domain.entities

/**
 * Operational job / reservation.
 * Mirrors Solux web philosophy: status flow + materials + financial closeout.
 */
enum class ReservationStatus {
    PENDING,
    CONFIRMED,
    IN_PROGRESS,
    WAITING_MATERIALS,
    READY_FOR_CLOSEOUT,
    COMPLETED,
    CANCELLED
}

data class ReservationMaterial(
    val id: String,
    val catalogItemId: String?,
    val name: String,
    val quantity: Double,
    val unit: String,
    val unitCost: Double? = null
)

data class Reservation(
    val id: String,
    val trackingCode: String,          // SLX-XXXXXXXX
    val clientName: String,
    val clientPhone: String?,
    val clientEmail: String?,
    val address: String?,
    val status: ReservationStatus,
    val serviceType: String?,
    val notes: String?,
    val scheduledAt: String?,
    val materials: List<ReservationMaterial> = emptyList(),
    val leadSource: String? = null,
    val leadIntent: String? = null,
    val assignedTo: String? = null,
    val createdAt: String,
    val updatedAt: String
)
