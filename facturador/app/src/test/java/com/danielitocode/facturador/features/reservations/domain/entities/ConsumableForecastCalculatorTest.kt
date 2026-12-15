package com.danielitocode.facturador.features.reservations.domain.entities

import org.junit.Assert.assertEquals
import org.junit.Test

class ConsumableForecastCalculatorTest {
    private fun calculate(panels: Int, roof: ForecastRoofType = ForecastRoofType.CONCRETE, bases: Int = 1, welding: Boolean = false, beam: Boolean = false) =
        ConsumableForecastCalculator.calculate(ConsumableForecastInput(panels, roof, bases, welding, beam))
            .associate { it.type to it.quantity.toInt() }

    @Test fun base_quantities_for_one_two_and_three_panels() {
        assertEquals(4, calculate(1)[ForecastMaterialType.EXPANSER])
        assertEquals(24, calculate(1)[ForecastMaterialType.BASE_SCREW])
        assertEquals(4, calculate(1)[ForecastMaterialType.SUPPORT])
        assertEquals(6, calculate(2)[ForecastMaterialType.EXPANSER])
        assertEquals(36, calculate(2)[ForecastMaterialType.BASE_SCREW])
        assertEquals(8, calculate(2)[ForecastMaterialType.SUPPORT])
        assertEquals(6, calculate(3)[ForecastMaterialType.EXPANSER])
        assertEquals(48, calculate(3)[ForecastMaterialType.BASE_SCREW])
        assertEquals(11, calculate(3)[ForecastMaterialType.SUPPORT])
    }

    @Test fun expander_formula_is_independent_of_roof_type() {
        ForecastRoofType.values().forEach { roof ->
            assertEquals(4, calculate(1, roof)[ForecastMaterialType.EXPANSER])
            assertEquals(6, calculate(2, roof)[ForecastMaterialType.EXPANSER])
            assertEquals(6, calculate(3, roof)[ForecastMaterialType.EXPANSER])
            assertEquals(14, calculate(4, roof)[ForecastMaterialType.EXPANSER])
            assertEquals(16, calculate(5, roof)[ForecastMaterialType.EXPANSER])
        }
    }

    @Test fun more_than_three_panels_doubles_three_panel_base_then_adds_increments() {
        val four = calculate(4)
        assertEquals(14, four[ForecastMaterialType.EXPANSER])
        assertEquals(108, four[ForecastMaterialType.BASE_SCREW])
        assertEquals(25, four[ForecastMaterialType.SUPPORT])
        val five = calculate(5)
        assertEquals(16, five[ForecastMaterialType.EXPANSER])
        assertEquals(120, five[ForecastMaterialType.BASE_SCREW])
        assertEquals(28, five[ForecastMaterialType.SUPPORT])
    }

    @Test fun roof_screws_are_added_to_base_screw_total_per_base() {
        assertEquals(40, calculate(1, ForecastRoofType.ZINC, 2, beam = true)[ForecastMaterialType.BASE_SCREW])
        assertEquals(4, calculate(1, ForecastRoofType.ZINC, 2, beam = true)[ForecastMaterialType.EXPANSER])
        assertEquals(4, calculate(1, ForecastRoofType.ZINC, 2, beam = true)[ForecastMaterialType.SUPPORT])
        assertEquals(24, calculate(1, ForecastRoofType.ZINC, 2, beam = false)[ForecastMaterialType.BASE_SCREW])

        assertEquals(40, calculate(1, ForecastRoofType.FIBERCEMENT, 2)[ForecastMaterialType.BASE_SCREW])
        assertEquals(2, calculate(1, ForecastRoofType.FIBERCEMENT, 2)[ForecastMaterialType.FIBERCEMENT_L_ANGLE])

        // 3-panel base: (48 + 8) × 2, then +12 screws for panel 4.
        assertEquals(124, calculate(4, ForecastRoofType.ZINC, beam = true)[ForecastMaterialType.BASE_SCREW])
        assertEquals(124, calculate(4, ForecastRoofType.FIBERCEMENT)[ForecastMaterialType.BASE_SCREW])
        assertEquals(2, calculate(4, ForecastRoofType.FIBERCEMENT)[ForecastMaterialType.FIBERCEMENT_L_ANGLE])

        // Dos bases: 8 tornillos por base forman parte de la base duplicada.
        assertEquals(140, calculate(4, ForecastRoofType.ZINC, bases = 2, beam = true)[ForecastMaterialType.BASE_SCREW])
        assertEquals(140, calculate(4, ForecastRoofType.FIBERCEMENT, bases = 2)[ForecastMaterialType.BASE_SCREW])
        assertEquals(4, calculate(4, ForecastRoofType.FIBERCEMENT, bases = 2)[ForecastMaterialType.FIBERCEMENT_L_ANGLE])
    }

    @Test fun welding_rods_are_three_per_base_and_duplicate_with_base() {
        assertEquals(6, calculate(2, bases = 2, welding = true)[ForecastMaterialType.WELDING_ROD])
        assertEquals(6, calculate(4, welding = true)[ForecastMaterialType.WELDING_ROD])
    }

    @Test fun combined_budget_adds_labor_and_forecasted_consumables() {
        val laborFinalAmount = java.math.BigDecimal("1250.00")
        val consumables = listOf(
            ConsumableEstimate(
                id = "line-1",
                reservationId = "job-1",
                productId = "product-1",
                description = "Cable",
                quantity = java.math.BigDecimal("3"),
                unit = "m",
                estimatedUnitCost = java.math.BigDecimal("2.50")
            )
        )
        assertEquals(
            java.math.BigDecimal("1257.50"),
            combinedEstimateTotal(laborFinalAmount, consumables)
        )
    }

    @Test fun catalog_unit_must_match_forecast_unit() {
        assertEquals(true, isForecastUnitCompatible("m", "metros"))
        assertEquals(true, isForecastUnitCompatible("unidad", "u"))
        assertEquals(true, isForecastUnitCompatible("varilla", "varillas"))
        assertEquals(false, isForecastUnitCompatible("m", "unidad"))
    }

    @Test fun highest_cost_active_support_product_is_selected() {
        val products = listOf(
            ConsumableProduct("a", "Support A", defaultCost = 8.0, isSupportMaterial = true),
            ConsumableProduct("b", "Support B", defaultCost = 12.5, isSupportMaterial = true),
            ConsumableProduct("c", "Inactive support", defaultCost = 99.0, isActive = false, isSupportMaterial = true),
            ConsumableProduct("d", "Other", defaultCost = 100.0, isSupportMaterial = false)
        )
        assertEquals("b", highestCostSupportProduct(products)?.id)
        assertEquals(null, highestCostSupportProduct(emptyList()))
    }

    @Test(expected = IllegalArgumentException::class) fun zero_panels_rejected() { calculate(0) }
    @Test(expected = IllegalArgumentException::class) fun zero_bases_rejected() { calculate(1, bases = 0) }

    @Test fun reconciliation_removes_obsolete_generated_lines_and_keeps_manual_lines() {
        fun estimate(id: String, marker: String) = ConsumableEstimate(
            id = id,
            reservationId = "reservation-1",
            productId = "product-$id",
            description = id,
            quantity = java.math.BigDecimal.ONE,
            unit = "unidad",
            estimatedUnitCost = java.math.BigDecimal.ONE,
            notes = marker
        )
        val existing = listOf(
            estimate("expander-1", "auto_forecast:EXPANSER · Previsión automática"),
            estimate("screw-1", "auto_forecast:BASE_SCREW · Previsión automática"),
            estimate("welding-1", "auto_forecast:WELDING_ROD · Previsión automática"),
            estimate("screw-duplicate", "auto_forecast:BASE_SCREW · Previsión automática"),
            estimate("manual-1", "Ajuste manual")
        )
        val replacement = listOf(
            estimate("expander-1", "auto_forecast:EXPANSER · Previsión automática"),
            estimate("screw-1", "auto_forecast:BASE_SCREW · Previsión automática"),
            estimate("support-1", "auto_forecast:SUPPORT · Previsión automática")
        )
        assertEquals(
            setOf("welding-1", "screw-duplicate"),
            obsoleteGeneratedForecastEstimates(existing, replacement).map { it.id }.toSet()
        )
    }

}
