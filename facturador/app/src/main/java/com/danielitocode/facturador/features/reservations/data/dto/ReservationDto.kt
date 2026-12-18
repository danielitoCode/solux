package com.danielitocode.facturador.features.reservations.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReservationDto(
    val id: String,
    @SerialName("tracking_code") val trackingCode: String,
    @SerialName("customer_name") val customerName: String,
    @SerialName("customer_email") val customerEmail: String = "",
    @SerialName("customer_phone") val customerPhone: String = "",
    @SerialName("service_category") val serviceCategory: String = "",
    @SerialName("preferred_date") val preferredDate: String = "",
    @SerialName("preferred_time_slot") val preferredTimeSlot: String = "",
    val address: String = "",
    val notes: String? = null,
    val status: String = "pending",
    @SerialName("assigned_to") val assignedTo: String? = null,
    val source: String? = null,
    val intent: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)
