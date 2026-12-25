package com.danielitocode.facturador.features.finance.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FinancialOperationDto(
    val id: String,
    @SerialName("operation_key") val operationKey: String = "",
    @SerialName("operation_type") val operationType: String,
    val status: String = "posted",
    val amount: Double = 0.0,
    val currency: String = "USD",
    @SerialName("occurred_at") val occurredAt: String = "",
    @SerialName("reservation_id") val reservationId: String? = null,
    val category: String = "",
    val description: String = "",
    @SerialName("document_reference") val documentReference: String? = null,
    @SerialName("related_operation_id") val relatedOperationId: String? = null,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class ReservationBriefDto(
    val id: String,
    @SerialName("tracking_code") val trackingCode: String = "",
    @SerialName("customer_name") val customerName: String = ""
)
