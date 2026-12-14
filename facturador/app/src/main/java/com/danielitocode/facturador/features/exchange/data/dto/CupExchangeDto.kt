package com.danielitocode.facturador.features.exchange.data.dto

import kotlinx.serialization.Serializable

@Serializable
data class CurrencyRateDto(
    val CUP: Float? = null,
    val MLC: Float? = null,
    val USD: Float? = null,
    val EUR: Float? = null
)

@Serializable
data class CupExchangeDto(
    val ok: Boolean,
    val fecha: String,
    val hora: String,
    val actualizado: String? = null,
    val tasas: Map<String, CurrencyRateDto>
)
