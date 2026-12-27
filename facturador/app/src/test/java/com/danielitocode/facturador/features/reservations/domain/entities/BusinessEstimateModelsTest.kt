package com.danielitocode.facturador.features.reservations.domain.entities

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessEstimateModelsTest {

    @Test
    fun laborEstimate_flagsPriceBelowEightyPercentOfCalculatedCost() {
        val estimate = laborEstimate(
            calculatedCost = "100.00",
            finalAmount = "79.99"
        )

        assertTrue(estimate.belowMinimumLaborPrice)
    }

    @Test
    fun laborEstimate_doesNotFlagPriceAtExactlyEightyPercent() {
        val estimate = laborEstimate(
            calculatedCost = "100.00",
            finalAmount = "80.00"
        )

        assertFalse(estimate.belowMinimumLaborPrice)
    }

    @Test
    fun laborEstimate_acceptsRoofAdjustmentAtThirtyPercent() {
        val estimate = laborEstimate(roofAdjustmentPercent = "30")

        assertEquals(BigDecimal("30"), estimate.roofAdjustmentPercent)
    }

    @Test(expected = IllegalArgumentException::class)
    fun laborEstimate_rejectsRoofAdjustmentAboveThirtyPercent() {
        laborEstimate(roofAdjustmentPercent = "30.01")
    }

    @Test(expected = IllegalArgumentException::class)
    fun laborEstimate_rejectsNegativeDiscount() {
        laborEstimate(discountAmount = "-1")
    }

    @Test(expected = IllegalArgumentException::class)
    fun laborEstimate_rejectsDiscountAboveOriginalPrice() {
        laborEstimate(originalAmount = "100", discountAmount = "100.01")
    }

    @Test
    fun consumableEstimate_calculatesEstimatedTotalWithoutRounding() {
        val estimate = ConsumableEstimate(
            id = "estimate-1",
            reservationId = "job-1",
            productId = "product-1",
            description = "Cable",
            quantity = BigDecimal("1.5"),
            unit = "m",
            estimatedUnitCost = BigDecimal("2.35")
        )

        assertEquals(BigDecimal("3.525"), estimate.estimatedTotalCost)
    }

    @Test(expected = IllegalArgumentException::class)
    fun consumableEstimate_rejectsZeroQuantity() {
        ConsumableEstimate(
            id = "estimate-1",
            reservationId = "job-1",
            productId = null,
            description = "Cable",
            quantity = BigDecimal.ZERO,
            unit = "m",
            estimatedUnitCost = BigDecimal("2.35")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun consumableEstimate_rejectsNegativeUnitCost() {
        ConsumableEstimate(
            id = "estimate-1",
            reservationId = "job-1",
            productId = null,
            description = "Cable",
            quantity = BigDecimal.ONE,
            unit = "m",
            estimatedUnitCost = BigDecimal("-0.01")
        )
    }

    @Test
    fun customerProvidedMaterial_acceptsMaterialLinkedToEstimate() {
        val material = CustomerProvidedMaterial(
            id = "customer-material-1",
            reservationId = "job-1",
            consumableEstimateId = "estimate-1",
            productId = "product-1",
            description = "Cable",
            quantity = BigDecimal("5"),
            unit = "m",
            recordedBy = "admin-1"
        )

        assertEquals("estimate-1", material.consumableEstimateId)
        assertEquals(BigDecimal("5"), material.quantity)
    }

    @Test(expected = IllegalArgumentException::class)
    fun customerProvidedMaterial_rejectsBlankRecorder() {
        CustomerProvidedMaterial(
            id = "customer-material-1",
            reservationId = "job-1",
            consumableEstimateId = null,
            productId = null,
            description = "Cable",
            quantity = BigDecimal.ONE,
            unit = "m",
            recordedBy = " "
        )
    }

    private fun laborEstimate(
        calculatedCost: String = "100.00",
        finalAmount: String = "100.00",
        originalAmount: String = "100.00",
        discountAmount: String = "0.00",
        roofAdjustmentPercent: String = "0"
    ) = LaborEstimate(
        id = "labor-1",
        reservationId = "job-1",
        panelCount = 2,
        panelInstallationAmount = BigDecimal("40"),
        baseInstallationAmount = BigDecimal("10"),
        roofAdjustmentPercent = BigDecimal(roofAdjustmentPercent),
        roofAdjustmentAmount = BigDecimal("0"),
        backupInstallationPowerKw = null,
        backupInstallationAmount = BigDecimal.ZERO,
        groundingAmount = BigDecimal.ZERO,
        calculatedCost = BigDecimal(calculatedCost),
        originalAmount = BigDecimal(originalAmount),
        discountAmount = BigDecimal(discountAmount),
        finalAmount = BigDecimal(finalAmount),
        policyVersion = "2026-12-13",
        createdBy = "admin-1"
    )
}
