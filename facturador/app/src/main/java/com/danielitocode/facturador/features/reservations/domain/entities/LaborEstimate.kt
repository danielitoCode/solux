package com.danielitocode.facturador.features.reservations.domain.entities

import java.math.BigDecimal

/**
 * Mano de obra presupuestada. Los importes son valores monetarios en USD.
 *
 * calculatedCost representa coste interno; originalAmount y finalAmount
 * representan precio al cliente. El aviso del 80% no bloquea el presupuesto.
 */
data class LaborEstimate(
    val id: String,
    val reservationId: String,
    val panelCount: Int,
    val panelInstallationAmount: BigDecimal,
    val baseInstallationAmount: BigDecimal,
    val roofAdjustmentPercent: BigDecimal,
    val roofAdjustmentAmount: BigDecimal,
    val backupInstallationPowerKw: BigDecimal?,
    val backupInstallationAmount: BigDecimal,
    val groundingAmount: BigDecimal,
    val calculatedCost: BigDecimal,
    val originalAmount: BigDecimal,
    val discountAmount: BigDecimal,
    val finalAmount: BigDecimal,
    val policyVersion: String,
    val createdBy: String
) {
    init {
        require(id.isNotBlank()) { "id es obligatorio." }
        require(reservationId.isNotBlank()) { "reservationId es obligatorio." }
        require(panelCount >= 0) { "panelCount no puede ser negativo." }
        requireNonNegative("panelInstallationAmount", panelInstallationAmount)
        requireNonNegative("baseInstallationAmount", baseInstallationAmount)
        require(roofAdjustmentPercent >= BigDecimal.ZERO &&
            roofAdjustmentPercent <= MAX_ROOF_ADJUSTMENT_PERCENT) {
            "roofAdjustmentPercent debe estar entre 0 y 30."
        }
        requireNonNegative("roofAdjustmentAmount", roofAdjustmentAmount)
        backupInstallationPowerKw?.let {
            require(it > BigDecimal.ZERO) { "backupInstallationPowerKw debe ser mayor que cero." }
        }
        requireNonNegative("backupInstallationAmount", backupInstallationAmount)
        requireNonNegative("groundingAmount", groundingAmount)
        requireNonNegative("calculatedCost", calculatedCost)
        requireNonNegative("originalAmount", originalAmount)
        requireNonNegative("discountAmount", discountAmount)
        require(discountAmount <= originalAmount) {
            "discountAmount no puede superar originalAmount."
        }
        requireNonNegative("finalAmount", finalAmount)
        require(policyVersion.isNotBlank()) { "policyVersion es obligatorio." }
        require(createdBy.isNotBlank()) { "createdBy es obligatorio." }
    }

    /** true si precio final cae por debajo del 80% del coste interno. Es una alerta, no un bloqueo. */
    val belowMinimumLaborPrice: Boolean
        get() = finalAmount < calculatedCost.multiply(MINIMUM_COST_RATIO)

    companion object {
        val MAX_ROOF_ADJUSTMENT_PERCENT: BigDecimal = BigDecimal("30")
        val MINIMUM_COST_RATIO: BigDecimal = BigDecimal("0.80")
    }
}

private fun requireNonNegative(field: String, value: BigDecimal) {
    require(value >= BigDecimal.ZERO) { "$field no puede ser negativo." }
}
