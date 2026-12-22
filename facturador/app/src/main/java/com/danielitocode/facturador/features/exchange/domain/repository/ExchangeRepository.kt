package com.danielitocode.facturador.features.exchange.domain.repository

import com.danielitocode.facturador.features.exchange.domain.entities.CupExchange

interface ExchangeRepository {
    /** Red primero; si falla, cache Room. */
    suspend fun getToday(): CupExchange

    /** Consulta de red obligatoria; nunca devuelve caché antigua. */
    suspend fun getFresh(): CupExchange = getToday()

    /** Solo lectura de cache local. */
    suspend fun getCachedToday(): CupExchange?
}
