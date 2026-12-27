package com.danielitocode.facturador.features.exchange.domain.usecases

import com.danielitocode.facturador.features.exchange.domain.entities.CupExchange
import com.danielitocode.facturador.features.exchange.domain.repository.ExchangeRepository

class GetCachedTodayExchangeUseCase(
    private val repository: ExchangeRepository
) {
    suspend operator fun invoke(): CupExchange? = repository.getCachedToday()
}
