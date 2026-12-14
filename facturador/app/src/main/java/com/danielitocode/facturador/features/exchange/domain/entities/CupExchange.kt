package com.danielitocode.facturador.features.exchange.domain.entities

data class CupExchange(
    val id: String,
    val usdReference: Float,
    val euroReference: Float,
    val updatedAt: String,
    val source: String = "DIRECTORIO_CUBANO"
) {
    init {
        require(usdReference > 0f) { "The value of USD exchange must be positive" }
        require(euroReference > 0f) { "The value of EUR exchange must be positive" }
        require(id.isNotBlank()) { "The value of exchange identifier cannot be empty" }
    }
}
