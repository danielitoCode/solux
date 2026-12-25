package com.danielitocode.facturador.features.reservations.domain.entities

enum class AdjustmentType {
    NONE,
    MARKUP,
    DISCOUNT;

    fun toDb(): String = when (this) {
        NONE -> "none"
        MARKUP -> "markup"
        DISCOUNT -> "discount"
    }

    companion object {
        fun fromDb(raw: String?): AdjustmentType = when (raw?.lowercase()) {
            "markup" -> MARKUP
            "discount" -> DISCOUNT
            else -> NONE
        }
    }
}

data class ConsumableProduct(
    val id: String,
    val name: String,
    val sku: String? = null,
    val category: String = "",
    val unit: String = "u",
    val defaultCost: Double = 0.0,
    val maxReportedPrice: Double = 0.0,
    val defaultMarkupPercent: Double = 0.0,
    val isActive: Boolean = true,
    val isSupportMaterial: Boolean = false
) {
    val forecastReferencePrice: Double
        get() = maxReportedPrice.takeIf { it > 0.0 } ?: defaultCost
}

data class ReservationMaterialLine(
    val id: String,
    val productId: String? = null,
    val productName: String,
    val unit: String,
    val quantity: Double,
    val unitCost: Double,
    val adjustmentType: AdjustmentType = AdjustmentType.NONE,
    val adjustmentPercent: Double = 0.0,
    val notes: String = ""
) {
    val lineTotal: Double
        get() {
            val factor = when (adjustmentType) {
                AdjustmentType.MARKUP -> 1.0 + adjustmentPercent / 100.0
                AdjustmentType.DISCOUNT -> 1.0 - adjustmentPercent / 100.0
                AdjustmentType.NONE -> 1.0
            }
            return kotlin.math.round(quantity * unitCost * factor * 100.0) / 100.0
        }
}

data class AddMaterialInput(
    val reservationId: String,
    val productId: String,
    val quantity: Double,
    val unitCost: Double,
    val adjustmentType: AdjustmentType,
    val adjustmentPercent: Double,
    val notes: String = ""
)
