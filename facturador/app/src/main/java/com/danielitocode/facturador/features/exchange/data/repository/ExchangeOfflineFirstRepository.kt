package com.danielitocode.facturador.features.exchange.data.repository

import com.danielitocode.facturador.features.exchange.data.dao.ExchangeDao
import com.danielitocode.facturador.features.exchange.data.datasource.remote.ExchangeNetRepository
import com.danielitocode.facturador.features.exchange.data.mapper.toDomain
import com.danielitocode.facturador.features.exchange.data.mapper.toLocalDto
import com.danielitocode.facturador.features.exchange.domain.entities.CupExchange
import com.danielitocode.facturador.features.exchange.domain.repository.ExchangeRepository

class ExchangeOfflineFirstRepository(
    private val net: ExchangeNetRepository,
    private val dao: ExchangeDao
) : ExchangeRepository {

    companion object {
        const val TODAY_CACHE_ID = "directorioCubano-today"
    }

    override suspend fun getToday(): CupExchange {
        return try {
            val remoteDto = net.getExchangeToday()
            val domain = remoteDto.toDomain()
            // Clave estable del día para lectura offline (como en web).
            dao.insertExchange(domain.copy(id = TODAY_CACHE_ID).toLocalDto())
            domain
        } catch (e: Exception) {
            dao.getExchangeById(TODAY_CACHE_ID)?.toDomain() ?: throw e
        }
    }

    override suspend fun getFresh(): CupExchange {
        val domain = net.getExchangeToday().toDomain()
        dao.insertExchange(domain.copy(id = TODAY_CACHE_ID).toLocalDto())
        return domain
    }

    override suspend fun getCachedToday(): CupExchange? {
        return dao.getExchangeById(TODAY_CACHE_ID)?.toDomain()
    }
}
