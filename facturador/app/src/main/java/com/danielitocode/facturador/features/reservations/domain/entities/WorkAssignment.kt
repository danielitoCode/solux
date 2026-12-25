package com.danielitocode.facturador.features.reservations.domain.entities

data class OperationalUser(
    val id: String,
    val fullName: String,
    val email: String,
    val operationalRole: String
)

data class WorkAssignmentEvent(
    val eventId: String,
    val eventType: String,
    val targetUserId: String,
    val targetName: String,
    val targetRole: String?,
    val actorId: String,
    val actorName: String,
    val createdAt: String
)

data class ReservationWorkAccess(
    val engineerId: String?,
    val activeOperatorIds: Set<String>,
    val reservationStatus: ReservationStatus = ReservationStatus.PENDING
) {
    fun canManageLabor(userId: String): Boolean =
        engineerId == userId && reservationStatus !in TERMINAL_STATUSES

    fun canEditConsumables(userId: String): Boolean =
        userId in activeOperatorIds && reservationStatus == ReservationStatus.IN_PROGRESS

    private companion object {
        val TERMINAL_STATUSES = setOf(
            ReservationStatus.COMPLETED,
            ReservationStatus.CANCELLED
        )
    }
}
