package com.danielitocode.facturador.features.reservations.domain.entities

import java.math.BigDecimal

enum class ForecastRoofType { CONCRETE, ZINC, FIBERCEMENT, OTHER }
enum class ForecastMaterialType { EXPANSER, BASE_SCREW, SUPPORT, WELDING_ROD, ZINC_SCREW, FIBERCEMENT_SCREW, FIBERCEMENT_L_ANGLE }

data class ForecastMaterial(val type: ForecastMaterialType, val quantity: BigDecimal, val unit: String)

data class ConsumableForecastInput(
    val panelCount: Int,
    val roofType: ForecastRoofType,
    val baseCount: Int,
    val requiresWelding: Boolean,
    val hasSupportBeam: Boolean
) {
    init {
        require(panelCount > 0) { "panelCount debe ser mayor que cero." }
        require(baseCount > 0) { "baseCount debe ser mayor que cero." }
    }
}

/** Cálculo determinista de previsión. No registra consumo ni genera cargos. */
object ConsumableForecastCalculator {
    fun calculate(input: ConsumableForecastInput): List<ForecastMaterial> {
        val basePanels = minOf(input.panelCount, 3)
        val multiplier = if (input.panelCount > 3) 2 else 1
        val extraPanels = (input.panelCount - 3).coerceAtLeast(0)
        val quantities = linkedMapOf<ForecastMaterialType, BigDecimal>()
        fun add(type: ForecastMaterialType, quantity: Int) {
            if (quantity > 0) quantities[type] = BigDecimal.valueOf(quantity.toLong())
        }

        val expanders = when (basePanels) { 1 -> 4; 2 -> 6; else -> 2 * basePanels }
        add(ForecastMaterialType.EXPANSER, expanders * input.baseCount * multiplier)
        add(ForecastMaterialType.BASE_SCREW, 12 * (basePanels + 1) * input.baseCount * multiplier)
        add(ForecastMaterialType.SUPPORT, supportMeters(basePanels) * input.baseCount * multiplier)

        if (input.requiresWelding) add(ForecastMaterialType.WELDING_ROD, 3 * input.baseCount * multiplier)
        when (input.roofType) {
            ForecastRoofType.ZINC -> if (input.hasSupportBeam) {
                add(ForecastMaterialType.ZINC_SCREW, 8 * input.baseCount * multiplier)
            }
            ForecastRoofType.FIBERCEMENT -> {
                add(ForecastMaterialType.FIBERCEMENT_SCREW, 8 * input.baseCount * multiplier)
                add(ForecastMaterialType.FIBERCEMENT_L_ANGLE, input.baseCount * multiplier)
            }
            ForecastRoofType.CONCRETE, ForecastRoofType.OTHER -> Unit
        }
        if (extraPanels > 0) {
            add(ForecastMaterialType.EXPANSER, 2 * extraPanels * input.baseCount)
            add(ForecastMaterialType.BASE_SCREW, 12 * extraPanels * input.baseCount)
            add(ForecastMaterialType.SUPPORT, 3 * extraPanels * input.baseCount)
        }
        return quantities.map { (type, quantity) ->
            ForecastMaterial(type, quantity, when (type) {
                ForecastMaterialType.SUPPORT, ForecastMaterialType.FIBERCEMENT_L_ANGLE -> "m"
                ForecastMaterialType.WELDING_ROD -> "varilla"
                else -> "unidad"
            })
        }
    }

    private fun supportMeters(panels: Int): Int = when (panels) {
        1 -> 4
        2 -> 8
        else -> 11 + 3 * (panels - 3)
    }
}

/** Selecciona producto activo de soporte con mayor coste unitario; null obliga a selección manual. */
fun highestCostSupportProduct(products: List<ConsumableProduct>): ConsumableProduct? =
    products.asSequence()
        .filter { it.isActive && it.isSupportMaterial }
        .maxByOrNull { it.defaultCost }
