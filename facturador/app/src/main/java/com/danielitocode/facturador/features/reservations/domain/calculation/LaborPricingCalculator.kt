package com.danielitocode.facturador.features.reservations.domain.calculation

import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Calcula precio de mano de obra según tarifas funcionales vigentes.
 * No calcula coste interno: su metodología no está definida en la política.
 */
object LaborPricingCalculator {
    private val ZERO = BigDecimal.ZERO
    private val ONE_HUNDRED = BigDecimal("100")
    private val PANEL_RATE_STANDARD = BigDecimal("20")
    private val PANEL_RATE_VOLUME = BigDecimal("15")
    private val BASE_RATE = BigDecimal("5")
    private val GROUNDING_RATE = BigDecimal("10")

    data class Breakdown(
        val panelCount: Int,
        val panelInstallationAmount: BigDecimal,
        val baseInstallationAmount: BigDecimal,
        val roofAdjustmentPercent: BigDecimal,
        val roofAdjustmentAmount: BigDecimal,
        val backupInstallationPowerKw: BigDecimal?,
        val backupInstallationAmount: BigDecimal,
        val groundingAmount: BigDecimal,
        val originalAmount: BigDecimal,
        val discountAmount: BigDecimal,
        val finalAmount: BigDecimal
    ) {
        /** Alerta no bloqueante según coste interno calculado por fuente independiente. */
        fun isBelowMinimumLaborPrice(calculatedCost: BigDecimal): Boolean {
            require(calculatedCost >= ZERO) { "calculatedCost no puede ser negativo." }
            return finalAmount < calculatedCost.multiply(LaborEstimate.MINIMUM_COST_RATIO)
        }
    }

    fun calculate(
        panelCount: Int,
        roofAdjustmentPercent: BigDecimal = ZERO,
        backupInstallationPowerKw: BigDecimal? = null,
        groundingRequired: Boolean = false,
        discountAmount: BigDecimal = ZERO
    ): Breakdown {
        require(panelCount >= 0) { "panelCount no puede ser negativo." }
        require(
            roofAdjustmentPercent >= ZERO &&
                roofAdjustmentPercent <= LaborEstimate.MAX_ROOF_ADJUSTMENT_PERCENT
        ) { "roofAdjustmentPercent debe estar entre 0 y 30." }
        backupInstallationPowerKw?.let {
            require(it > ZERO) { "backupInstallationPowerKw debe ser mayor que cero." }
        }
        require(discountAmount >= ZERO) { "discountAmount no puede ser negativo." }

        val panelRate = if (panelCount > 10) PANEL_RATE_VOLUME else PANEL_RATE_STANDARD
        val panelAmount = money(panelRate.multiply(BigDecimal(panelCount)))
        val baseAmount = money(BASE_RATE.multiply(BigDecimal(panelCount)))
        val roofBase = panelAmount.add(baseAmount)
        val roofAmount = money(
            roofBase.multiply(roofAdjustmentPercent).divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP)
        )
        val backupAmount = backupInstallationPowerKw?.let(::backupRate) ?: ZERO.setScale(2)
        val groundingAmount = if (groundingRequired) GROUNDING_RATE else ZERO.setScale(2)
        val originalAmount = money(
            panelAmount.add(baseAmount)
                .add(roofAmount)
                .add(backupAmount)
                .add(groundingAmount)
        )
        require(discountAmount <= originalAmount) {
            "discountAmount no puede superar el precio original."
        }
        val normalizedDiscount = money(discountAmount)
        val finalAmount = money(originalAmount.subtract(normalizedDiscount))

        return Breakdown(
            panelCount = panelCount,
            panelInstallationAmount = panelAmount,
            baseInstallationAmount = baseAmount,
            roofAdjustmentPercent = roofAdjustmentPercent,
            roofAdjustmentAmount = roofAmount,
            backupInstallationPowerKw = backupInstallationPowerKw,
            backupInstallationAmount = backupAmount,
            groundingAmount = groundingAmount,
            originalAmount = originalAmount,
            discountAmount = normalizedDiscount,
            finalAmount = finalAmount
        )
    }

    private fun backupRate(powerKw: BigDecimal): BigDecimal = when {
        powerKw <= BigDecimal("2") -> BigDecimal("20.00")
        powerKw <= BigDecimal("4") -> BigDecimal("30.00")
        powerKw <= BigDecimal("8") -> BigDecimal("50.00")
        else -> BigDecimal("80.00")
    }

    private fun money(value: BigDecimal): BigDecimal =
        value.setScale(2, RoundingMode.HALF_UP)
}
