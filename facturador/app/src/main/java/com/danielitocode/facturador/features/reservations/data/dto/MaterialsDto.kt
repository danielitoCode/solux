package com.danielitocode.facturador.features.reservations.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ConsumableProductDto(
    val id: String,
    val name: String,
    val sku: String? = null,
    val category: String = "",
    val unit: String = "u",
    @SerialName("default_cost") val defaultCost: Double = 0.0,
    @SerialName("max_reported_price") val maxReportedPrice: Double = 0.0,
    @SerialName("default_markup_percent") val defaultMarkupPercent: Double = 0.0,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("is_support_material") val isSupportMaterial: Boolean = false
)

@Serializable
data class ReservationMaterialDto(
    val id: String,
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
data class CustomerProvidedMaterialDto(
    val id: String,
    @SerialName("reservation_id") val reservationId: String,
    @SerialName("consumable_estimate_id") val consumableEstimateId: String? = null,
    @SerialName("product_id") val productId: String? = null,
    val description: String,
    val quantity: Double,
    val unit: String,
    @SerialName("recorded_by") val recordedBy: String,
    val notes: String? = null
)
