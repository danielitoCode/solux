package com.danielitocode.facturador.features.reservations.domain.entities

import java.math.BigDecimal

enum class ForecastRoofType { CONCRETE, ZINC, FIBERCEMENT, OTHER }
enum class ForecastMaterialType { EXPANSER, PANEL_SCREW, BASE_SCREW, SUPPORT, CUTTING_DISC }

data class ForecastMaterial(val type: ForecastMaterialType, val quantity: BigDecimal, val unit: String)

data class ConsumableForecastInput(
    val panelCount: Int,
    val roofType: ForecastRoofType = ForecastRoofType.OTHER,
    val baseCount: Int = panelCount,
    val requiresWelding: Boolean = false,
    val hasSupportBeam: Boolean = false
) {
    init { require(panelCount > 0) { "panelCount debe ser mayor que cero." } }
}

/** Reglas vigentes. No extrapola tornillos de bases fuera de cantidades confirmadas. */
object ConsumableForecastCalculator {
    private val confirmedBaseScrews = mapOf(1 to 16L, 2 to 20L, 3 to 28L, 4 to 32L, 5 to 40L)

    fun calculate(input: ConsumableForecastInput): List<ForecastMaterial> {
        val n = input.panelCount.toLong()
        val supportMeters = 4L * n
        val quantities = linkedMapOf(
            ForecastMaterialType.EXPANSER to (2L * n + 2L),
            ForecastMaterialType.PANEL_SCREW to (4L * n),
            ForecastMaterialType.SUPPORT to supportMeters,
            ForecastMaterialType.CUTTING_DISC to ((supportMeters + 2L) / 3L)
        )
        confirmedBaseScrews[input.panelCount]?.let { quantities[ForecastMaterialType.BASE_SCREW] = it }
        return quantities.map { (type, quantity) ->
            ForecastMaterial(type, BigDecimal.valueOf(quantity), if (type == ForecastMaterialType.SUPPORT) "m" else "unidad")
        }
    }

    fun requiresManualBaseScrews(panelCount: Int): Boolean = panelCount !in confirmedBaseScrews
}

fun highestCostSupportProduct(products: List<ConsumableProduct>): ConsumableProduct? =
    products.asSequence().filter { it.isActive && it.isSupportMaterial }.maxByOrNull { it.forecastReferencePrice }

fun isForecastUnitCompatible(forecastUnit: String, catalogUnit: String): Boolean {
    fun normalize(value: String): String = when (value.trim().lowercase()) {
        "u", "unidad", "unidades", "pieza", "piezas" -> "unidad"
        "m", "metro", "metros" -> "m"
        else -> value.trim().lowercase()
    }
    return normalize(forecastUnit) == normalize(catalogUnit)
}

fun obsoleteGeneratedForecastEstimates(
    existing: List<ConsumableEstimate>,
    replacement: List<ConsumableEstimate>
): List<ConsumableEstimate> {
    val desiredIdsByMarker = replacement.associate { it.notes.substringBefore(" ·") to it.id }
    return existing.filter { estimate ->
        val marker = estimate.notes.substringBefore(" ·")
        marker.startsWith("auto_forecast:") && desiredIdsByMarker[marker] != estimate.id
    }.distinctBy { it.id }
}
