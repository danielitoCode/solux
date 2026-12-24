package com.danielitocode.facturador.features.reservations.ui.viewmodel

import com.danielitocode.facturador.features.reservations.domain.calculation.LaborPricingCalculator
import java.math.BigDecimal
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaborEstimateEditorStateTest {

    @Test
    fun minimumPriceWarningAppearsOnlyBelowEightyPercentOfInternalCost() {
        val cost = BigDecimal("50.00")
        val below = LaborPricingCalculator.calculate(
            panelCount = 2,
            discountAmount = BigDecimal("20.01")
        )
        val atMinimum = LaborPricingCalculator.calculate(
            panelCount = 2,
            discountAmount = BigDecimal("20.00")
        )
        val above = LaborPricingCalculator.calculate(
            panelCount = 2,
            discountAmount = BigDecimal("19.99")
        )

        assertTrue(
            LaborEstimateEditorState(breakdown = below, calculatedCost = cost)
                .belowMinimumLaborPrice
        )
        assertFalse(
            LaborEstimateEditorState(breakdown = atMinimum, calculatedCost = cost)
                .belowMinimumLaborPrice
        )
        assertFalse(
            LaborEstimateEditorState(breakdown = above, calculatedCost = cost)
                .belowMinimumLaborPrice
        )
    }

    @Test
    fun minimumPriceWarningIsNotRaisedWhenInternalCostIsUnavailable() {
        val breakdown = LaborPricingCalculator.calculate(
            panelCount = 2,
            discountAmount = BigDecimal("60.00")
        )

        assertFalse(
            LaborEstimateEditorState(breakdown = breakdown, calculatedCost = null)
                .belowMinimumLaborPrice
        )
    }
}
