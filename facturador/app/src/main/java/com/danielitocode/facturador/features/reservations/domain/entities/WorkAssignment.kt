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
