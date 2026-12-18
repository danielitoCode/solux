package com.danielitocode.facturador.features.reservations.domain.calculation

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaborPricingCalculatorTest {

    @Test
    fun standardRateAppliesThroughTenPanels() {
        val result = LaborPricingCalculator.calculate(panelCount = 10)

        assertMoney("200.00", result.panelInstallationAmount)
        assertMoney("50.00", result.baseInstallationAmount)
        assertMoney("250.00", result.originalAmount)
    }

    @Test
    fun volumeRateAppliesToEveryPanelAboveTen() {
        val result = LaborPricingCalculator.calculate(panelCount = 11)

        assertMoney("165.00", result.panelInstallationAmount)
        assertMoney("55.00", result.baseInstallationAmount)
        assertMoney("220.00", result.originalAmount)
    }

    @Test
    fun roofAdjustmentAppliesOnlyToPanelsAndBases() {
        val result = LaborPricingCalculator.calculate(
            panelCount = 2,
            roofAdjustmentPercent = BigDecimal("30"),
            backupInstallationPowerKw = BigDecimal("4"),
            groundingRequired = true
        )

        assertMoney("40.00", result.panelInstallationAmount)
        assertMoney("10.00", result.baseInstallationAmount)
        assertMoney("15.00", result.roofAdjustmentAmount)
        assertMoney("30.00", result.backupInstallationAmount)
        assertMoney("10.00", result.groundingAmount)
        assertMoney("105.00", result.originalAmount)
    }

    @Test
    fun backupRatesUseInclusiveUpperBounds() {
        assertMoney("20.00", backupRate("2"))
        assertMoney("30.00", backupRate("2.01"))
        assertMoney("30.00", backupRate("4"))
        assertMoney("50.00", backupRate("4.01"))
        assertMoney("50.00", backupRate("8"))
        assertMoney("80.00", backupRate("8.01"))
    }

    @Test
    fun discountPreservesOriginalAndCalculatesFinalPrice() {
        val result = LaborPricingCalculator.calculate(
            panelCount = 2,
            discountAmount = BigDecimal("12.50")
        )

        assertMoney("50.00", result.originalAmount)
        assertMoney("12.50", result.discountAmount)
        assertMoney("37.50", result.finalAmount)
    }

    @Test
    fun minimumPriceAlertIsNonBlockingAndUsesEightyPercentOfInternalCost() {
        val belowThreshold = LaborPricingCalculator.calculate(
            panelCount = 2,
            discountAmount = BigDecimal("10.01")
        )
        val atThreshold = LaborPricingCalculator.calculate(
            panelCount = 2,
            discountAmount = BigDecimal("10.00")
        )
        val aboveThreshold = LaborPricingCalculator.calculate(
            panelCount = 2,
            discountAmount = BigDecimal("9.99")
        )

        assertTrue(belowThreshold.isBelowMinimumLaborPrice(BigDecimal("50")))
        assertFalse(atThreshold.isBelowMinimumLaborPrice(BigDecimal("50")))
        assertFalse(aboveThreshold.isBelowMinimumLaborPrice(BigDecimal("50")))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsRoofAdjustmentAboveThirtyPercent() {
        LaborPricingCalculator.calculate(
            panelCount = 2,
            roofAdjustmentPercent = BigDecimal("30.01")
        )
    }

    private fun backupRate(power: String) =
        LaborPricingCalculator.calculate(
            panelCount = 0,
            backupInstallationPowerKw = BigDecimal(power)
        ).backupInstallationAmount

    private fun assertMoney(expected: String, actual: BigDecimal) {
        assertEquals(0, BigDecimal(expected).compareTo(actual))
    }
}
