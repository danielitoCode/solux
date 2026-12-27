package com.danielitocode.facturador.features.reservations.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OperationalUserDto(
    val id: String,
    @SerialName("full_name") val fullName: String,
    val email: String,
    @SerialName("operational_role") val operationalRole: String
)

@Serializable
data class WorkAssignmentEventDto(
    @SerialName("event_id") val eventId: String,
    @SerialName("event_type") val eventType: String,
    @SerialName("target_user_id") val targetUserId: String,
    @SerialName("target_name") val targetName: String,
    @SerialName("target_role") val targetRole: String? = null,
    @SerialName("actor_id") val actorId: String,
    @SerialName("actor_name") val actorName: String,
    @SerialName("created_at") val createdAt: String
)
