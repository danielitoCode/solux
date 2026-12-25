package com.danielitocode.facturador.features.exchange.domain.usecases

import com.danielitocode.facturador.features.exchange.domain.entities.CupExchange
import com.danielitocode.facturador.features.exchange.domain.repository.ExchangeRepository

class GetFreshExchangeUseCase(
    private val repository: ExchangeRepository
) {
    suspend operator fun invoke(): Result<CupExchange> = runCatching {
        repository.getFresh()
    }
}
