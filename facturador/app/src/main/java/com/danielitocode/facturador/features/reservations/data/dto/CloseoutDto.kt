package com.danielitocode.facturador.features.reservations.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class JobLaborDto(
    @SerialName("role_description") val roleDescription: String = "",
    val hours: Double = 0.0,
    @SerialName("agreed_amount") val agreedAmount: Double = 0.0,
    val status: String = ""
)

@Serializable
data class JobCloseoutDto(
    val id: String,
    @SerialName("reservation_id") val reservationId: String = "",
    @SerialName("material_cost") val materialCost: Double = 0.0,
    @SerialName("materials_charge") val materialsCharge: Double = 0.0,
    @SerialName("labor_cost") val laborCost: Double = 0.0,
    @SerialName("labor_charge") val laborCharge: Double = 0.0,
    @SerialName("other_charge") val otherCharge: Double = 0.0,
    @SerialName("total_charge") val totalCharge: Double = 0.0,
    @SerialName("estimated_margin") val estimatedMargin: Double = 0.0,
    val notes: String? = null,
    @SerialName("closed_at") val closedAt: String = "",
    @SerialName("materials_confirmed_by") val materialsConfirmedBy: String? = null,
    @SerialName("materials_confirmed_at") val materialsConfirmedAt: String? = null,
    @SerialName("material_cost_usd") val materialCostUsd: Double = 0.0,
    @SerialName("materials_charge_usd") val materialsChargeUsd: Double = 0.0,
    @SerialName("exchange_rate") val exchangeRate: Double? = null,
    @SerialName("exchange_rate_at") val exchangeRateAt: String? = null,
    @SerialName("exchange_rate_source") val exchangeRateSource: String? = null,
    @SerialName("material_consumption_snapshot")
    val materialConsumptionSnapshot: List<CloseoutMaterialLineDto> = emptyList(),
    @SerialName("customer_materials_snapshot")
    val customerMaterialsSnapshot: List<CustomerProvidedMaterialDto> = emptyList(),
    @SerialName("labor_snapshot")
    val laborSnapshot: List<JobLaborDto>? = null,
    @SerialName("reservation_snapshot")
    val reservationSnapshot: InvoiceReservationSnapshotDto? = null
)

@Serializable
data class CloseoutMaterialLineDto(
    val id: String = "",
    @SerialName("product_id") val productId: String? = null,
    @SerialName("product_name") val productName: String = "",
    val unit: String = "u",
    val quantity: Double = 0.0,
    @SerialName("unit_cost") val unitCost: Double = 0.0,
    @SerialName("adjustment_type") val adjustmentType: String = "none",
    @SerialName("adjustment_percent") val adjustmentPercent: Double = 0.0,
    val notes: String? = null
)

@Serializable
data class InvoiceReservationSnapshotDto(
    val id: String = "",
    @SerialName("tracking_code") val trackingCode: String = "",
    @SerialName("customer_name") val customerName: String = "",
    @SerialName("customer_email") val customerEmail: String = "",
    @SerialName("customer_phone") val customerPhone: String = "",
    @SerialName("service_category") val serviceCategory: String = "",
    @SerialName("preferred_date") val preferredDate: String = "",
    @SerialName("preferred_time_slot") val preferredTimeSlot: String = "",
    val address: String = "",
    val notes: String? = null,
    val status: String = "completed",
    @SerialName("assigned_to") val assignedTo: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)
