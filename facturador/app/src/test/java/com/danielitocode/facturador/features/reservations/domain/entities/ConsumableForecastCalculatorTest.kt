package com.danielitocode.facturador.features.reservations.domain.entities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ConsumableForecastCalculatorTest {
    private fun calculate(panels: Int) =
        ConsumableForecastCalculator.calculate(ConsumableForecastInput(panelCount = panels))
            .associate { it.type to it.quantity.toInt() }

    @Test
    fun confirmed_material_quantities_for_one_to_five_panels() {
        val expectedExpanders = listOf(4, 6, 8, 10, 12)
        val expectedPanelScrews = listOf(4, 8, 12, 16, 20)
        val expectedBaseScrews = listOf(16, 20, 28, 32, 40)
        val expectedSupportMeters = listOf(4, 8, 12, 16, 20)
        val expectedCuttingDiscs = listOf(2, 3, 4, 6, 7)

        for (panels in 1..5) {
            val actual = calculate(panels)
            assertEquals(expectedExpanders[panels - 1], actual[ForecastMaterialType.EXPANSER])
            assertEquals(expectedPanelScrews[panels - 1], actual[ForecastMaterialType.PANEL_SCREW])
            assertEquals(expectedBaseScrews[panels - 1], actual[ForecastMaterialType.BASE_SCREW])
            assertEquals(expectedSupportMeters[panels - 1], actual[ForecastMaterialType.SUPPORT])
            assertEquals(expectedCuttingDiscs[panels - 1], actual[ForecastMaterialType.CUTTING_DISC])
            assertFalse(ConsumableForecastCalculator.requiresManualBaseScrews(panels))
        }
    }

    @Test
    fun base_screws_are_not_extrapolated_after_five_panels() {
        for (panels in 6..20) {
            assertEquals(null, calculate(panels)[ForecastMaterialType.BASE_SCREW])
            assertTrue(ConsumableForecastCalculator.requiresManualBaseScrews(panels))
        }
    }

    @Test
    fun material_rules_do_not_depend_on_roof_or_welding_flags() {
        val baseline = ConsumableForecastCalculator.calculate(ConsumableForecastInput(panelCount = 3))
        val withSurveyFlags = ConsumableForecastCalculator.calculate(
            ConsumableForecastInput(
                panelCount = 3,
                roofType = ForecastRoofType.ZINC,
                requiresWelding = true,
                hasSupportBeam = true
            )
        )
        assertEquals(baseline, withSurveyFlags)
    }

    @Test
    fun combined_budget_adds_labor_and_forecasted_consumables() {
        val labor = BigDecimal("1250.00")
        val consumables = listOf(
            ConsumableEstimate(
                id = "line-1",
                reservationId = "job-1",
                productId = "product-1",
                description = "Cable",
                quantity = BigDecimal("3"),
                unit = "m",
                estimatedUnitCost = BigDecimal("2.50")
            )
        )
        assertEquals(BigDecimal("1257.50"), combinedEstimateTotal(labor, consumables))
    }

    @Test
    fun catalog_unit_must_match_forecast_unit() {
        assertTrue(isForecastUnitCompatible("m", "metros"))
        assertTrue(isForecastUnitCompatible("unidad", "u"))
        assertFalse(isForecastUnitCompatible("m", "unidad"))
    }

    @Test
    fun highest_cost_active_support_product_is_selected() {
        val products = listOf(
            ConsumableProduct("a", "Support A", defaultCost = 8.0, maxReportedPrice = 18.0, isSupportMaterial = true),
            ConsumableProduct("b", "Support B", defaultCost = 12.5, maxReportedPrice = 14.0, isSupportMaterial = true),
            ConsumableProduct("c", "Inactive support", defaultCost = 99.0, isActive = false, isSupportMaterial = true),
            ConsumableProduct("d", "Other", defaultCost = 100.0, isSupportMaterial = false)
        )
        assertEquals("a", highestCostSupportProduct(products)?.id)
        assertEquals(null, highestCostSupportProduct(emptyList()))
    }

    @Test
    fun forecast_reference_uses_maximum_report_and_falls_back_to_catalog_cost() {
        val reported = ConsumableProduct("reported", "Cable", defaultCost = 5.0, maxReportedPrice = 17.5)
        val noReports = ConsumableProduct("base", "Cable", defaultCost = 8.0)
        assertEquals(17.5, reported.forecastReferencePrice, 0.0)
        assertEquals(8.0, noReports.forecastReferencePrice, 0.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun zero_panels_are_rejected() {
        calculate(0)
    }

    @Test
    fun reconciliation_removes_obsolete_generated_lines_and_keeps_manual_lines() {
        fun estimate(id: String, marker: String) = ConsumableEstimate(
            id = id,
            reservationId = "reservation-1",
            productId = "product-$id",
            description = id,
            quantity = BigDecimal.ONE,
            unit = "unidad",
            estimatedUnitCost = BigDecimal.ONE,
            notes = marker
        )
        val existing = listOf(
            estimate("expander-1", "auto_forecast:EXPANSER · Previsión automática"),
            estimate("screw-1", "auto_forecast:BASE_SCREW · Previsión automática"),
            estimate("obsolete-1", "auto_forecast:CUTTING_DISC · Previsión automática"),
            estimate("manual-1", "Ajuste manual")
        )
        val replacement = listOf(
            estimate("expander-1", "auto_forecast:EXPANSER · Previsión automática"),
            estimate("screw-1", "auto_forecast:BASE_SCREW · Previsión automática")
        )
        assertEquals(
            setOf("obsolete-1"),
            obsoleteGeneratedForecastEstimates(existing, replacement).map { it.id }.toSet()
        )
    }
}
