package com.danielitocode.facturador.features.reservations.domain.entities

import java.math.BigDecimal

enum class ForecastRoofType { CONCRETE, ZINC, FIBERCEMENT, OTHER }
enum class ForecastMaterialType { EXPANSER, BASE_SCREW, SUPPORT, WELDING_ROD, FIBERCEMENT_L_ANGLE }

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
        val multiplier = if (input.panelCount > 3) 2L else 1L
        val baseCount = input.baseCount.toLong()
        val extraPanels = (input.panelCount - 3).coerceAtLeast(0).toLong()
        val quantities = linkedMapOf<ForecastMaterialType, BigDecimal>()
        fun add(type: ForecastMaterialType, quantity: Long) {
            if (quantity > 0) {
                quantities[type] = quantities[type]
                    ?.add(BigDecimal.valueOf(quantity))
                    ?: BigDecimal.valueOf(quantity)
            }
        }

        if (input.roofType == ForecastRoofType.CONCRETE) {
            val expanders = when (basePanels) { 1 -> 4L; 2 -> 6L; else -> 2L * basePanels }
            add(ForecastMaterialType.EXPANSER, expanders * multiplier)
        }
        var screwQuantity = 12L * (basePanels + 1)
        add(ForecastMaterialType.SUPPORT, supportMeters(basePanels) * multiplier)

        if (input.requiresWelding) add(ForecastMaterialType.WELDING_ROD, 3L * baseCount * multiplier)
        when (input.roofType) {
            ForecastRoofType.ZINC -> if (input.hasSupportBeam) {
                screwQuantity += 8L * baseCount
            }
            ForecastRoofType.FIBERCEMENT -> {
                screwQuantity += 8L * baseCount
                add(ForecastMaterialType.FIBERCEMENT_L_ANGLE, input.baseCount.toLong() * multiplier)
            }
            ForecastRoofType.CONCRETE, ForecastRoofType.OTHER -> Unit
        }
        add(ForecastMaterialType.BASE_SCREW, screwQuantity * multiplier)
        if (extraPanels > 0) {
            if (input.roofType == ForecastRoofType.CONCRETE) {
                add(ForecastMaterialType.EXPANSER, 2L * extraPanels)
            }
            add(ForecastMaterialType.BASE_SCREW, 12L * extraPanels)
            add(ForecastMaterialType.SUPPORT, 3L * extraPanels)
        }
        return quantities.map { (type, quantity) ->
            ForecastMaterial(type, quantity, when (type) {
                ForecastMaterialType.SUPPORT, ForecastMaterialType.FIBERCEMENT_L_ANGLE -> "m"
                ForecastMaterialType.WELDING_ROD -> "varilla"
                else -> "unidad"
            })
        }
    }

    private fun supportMeters(panels: Int): Long = when (panels) {
        1 -> 4L
        2 -> 8L
        else -> 11L + 3L * (panels - 3)
    }
}

/** Selecciona producto activo de soporte con mayor coste unitario; null obliga a selección manual. */
fun highestCostSupportProduct(products: List<ConsumableProduct>): ConsumableProduct? =
    products.asSequence()
        .filter { it.isActive && it.isSupportMaterial }
        .maxByOrNull { it.defaultCost }

fun isForecastUnitCompatible(forecastUnit: String, catalogUnit: String): Boolean {
    fun normalize(value: String): String = when (value.trim().lowercase()) {
        "u", "unidad", "unidades", "pieza", "piezas" -> "unidad"
        "m", "metro", "metros" -> "m"
        "varilla", "varillas" -> "varilla"
        else -> value.trim().lowercase()
    }
    return normalize(forecastUnit) == normalize(catalogUnit)
}

/** Líneas automáticas antiguas que deben retirarse tras guardar el nuevo conjunto. */
fun obsoleteGeneratedForecastEstimates(
    existing: List<ConsumableEstimate>,
    replacement: List<ConsumableEstimate>
): List<ConsumableEstimate> {
    val desiredIdsByMarker = replacement.associate { estimate ->
        estimate.notes.substringBefore(" ·") to estimate.id
    }
    return existing.filter { estimate ->
        val marker = estimate.notes.substringBefore(" ·")
        marker.startsWith("auto_forecast:") && desiredIdsByMarker[marker] != estimate.id
    }.distinctBy { it.id }
}
