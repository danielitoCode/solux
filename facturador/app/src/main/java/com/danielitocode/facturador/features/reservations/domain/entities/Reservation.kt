package com.danielitocode.facturador.features.reservations.domain.entities

/**
 * Trabajo / reserva operativa.
 * Campos alineados con tabla `reservations` (Solux web).
 */
enum class ReservationStatus {
    PENDING,
    CONFIRMED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED;

    fun toDb(): String = name.lowercase()

    companion object {
        fun fromDb(raw: String): ReservationStatus =
            entries.find { it.name.equals(raw, ignoreCase = true) }
                ?: entries.find { it.toDb() == raw.lowercase() }
                ?: CANCELLED
    }
}

data class ReservationMaterial(
    val id: String,
    val catalogItemId: String? = null,
    val name: String,
    val quantity: Double,
    val unit: String,
    val unitCost: Double? = null
)

data class Reservation(
    val id: String,
    val trackingCode: String,
    val customerName: String,
    val customerEmail: String,
    val customerPhone: String,
    val serviceCategory: String,
    val preferredDate: String,
    val preferredTimeSlot: String,
    val address: String,
    val notes: String? = null,
    val status: ReservationStatus,
    val assignedTo: String? = null,
    val source: String = "direct",
    val intent: String = "install",
    val materials: List<ReservationMaterial> = emptyList(),
    val createdAt: String,
    val updatedAt: String
)
