package com.danielitocode.facturador.features.reservations.domain.entities

import java.math.BigDecimal

/**
 * Consumible previsto. No representa consumo real ni genera un cargo.
 * Los costes se mantienen en precisión decimal; el redondeo de presentación
 * o facturación corresponde a la capa financiera.
 */
data class ConsumableEstimate(
    val id: String,
    val reservationId: String,
    val productId: String?,
    val description: String,
    val quantity: BigDecimal,
    val unit: String,
    val estimatedUnitCost: BigDecimal,
    val notes: String = "",
    val currency: String = "CUP"
) {
    init {
        require(id.isNotBlank()) { "id es obligatorio." }
        require(reservationId.isNotBlank()) { "reservationId es obligatorio." }
        require(productId == null || productId.isNotBlank()) {
            "productId no puede estar vacío."
        }
        require(description.isNotBlank()) { "description es obligatoria." }
        require(quantity > BigDecimal.ZERO) { "quantity debe ser mayor que cero." }
        require(unit.isNotBlank()) { "unit es obligatoria." }
        require(currency == "CUP") { "Los consumibles previstos deben expresarse en CUP." }
        require(estimatedUnitCost >= BigDecimal.ZERO) {
            "estimatedUnitCost no puede ser negativo."
        }
    }

    val estimatedTotalCost: BigDecimal
        get() = quantity.multiply(estimatedUnitCost)
}
/** Presupuesto previsto: precio de mano de obra más coste de consumibles previstos. */
fun combinedEstimateTotal(
    laborFinalAmount: BigDecimal,
    consumables: List<ConsumableEstimate>
): BigDecimal = consumables.fold(laborFinalAmount) { total, item ->
    total.add(item.estimatedTotalCost)
}


