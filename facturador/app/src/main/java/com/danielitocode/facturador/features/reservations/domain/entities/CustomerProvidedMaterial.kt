package com.danielitocode.facturador.features.reservations.domain.entities

import java.math.BigDecimal

/**
 * Material aportado por el cliente. No se imputa como coste de material
 * suministrado por Solux ni se convierte automáticamente en consumo real.
 */
data class CustomerProvidedMaterial(
    val id: String,
    val reservationId: String,
    val consumableEstimateId: String?,
    val productId: String?,
    val description: String,
    val quantity: BigDecimal,
    val unit: String,
    val recordedBy: String,
    val notes: String = ""
) {
    init {
        require(id.isNotBlank()) { "id es obligatorio." }
        require(reservationId.isNotBlank()) { "reservationId es obligatorio." }
        require(consumableEstimateId == null || consumableEstimateId.isNotBlank()) {
            "consumableEstimateId no puede estar vacío."
        }
        require(productId == null || productId.isNotBlank()) {
            "productId no puede estar vacío."
        }
        require(description.isNotBlank()) { "description es obligatoria." }
        require(quantity > BigDecimal.ZERO) { "quantity debe ser mayor que cero." }
        require(unit.isNotBlank()) { "unit es obligatoria." }
        require(recordedBy.isNotBlank()) { "recordedBy es obligatorio." }
    }
}
