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
    @SerialName("material_consumption_snapshot")
    val materialConsumptionSnapshot: List<CloseoutMaterialLineDto> = emptyList(),
    @SerialName("customer_materials_snapshot")
    val customerMaterialsSnapshot: List<CustomerProvidedMaterialDto> = emptyList()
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
