package com.danielitocode.facturador.features.exchange.di

import com.danielitocode.facturador.features.exchange.data.dao.ExchangeDao
import com.danielitocode.facturador.features.exchange.data.datasource.remote.ExchangeNetRepository
import com.danielitocode.facturador.features.exchange.data.repository.ExchangeOfflineFirstRepository
import com.danielitocode.facturador.features.exchange.domain.repository.ExchangeRepository
import com.danielitocode.facturador.features.exchange.domain.usecases.GetCachedTodayExchangeUseCase
import com.danielitocode.facturador.features.exchange.domain.usecases.GetTodayExchangeUseCase
import com.danielitocode.facturador.features.exchange.domain.usecases.GetFreshExchangeUseCase
import com.danielitocode.facturador.infrastructure.sync.FacturadorDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.koin.core.qualifier.named
import org.koin.dsl.module

val exchangeModule = module {
    single(named("exchangeHttpClient")) {
        HttpClient(Android) {
            expectSuccess = false
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                        explicitNulls = false
                    }
                )
            }
        }
    }

    single<ExchangeDao> { get<FacturadorDatabase>().exchangeDao() }
    single { ExchangeNetRepository(httpClient = get(named("exchangeHttpClient"))) }
    single<ExchangeRepository> {
        ExchangeOfflineFirstRepository(
            net = get(),
            dao = get()
        )
    }
    factory { GetTodayExchangeUseCase(repository = get()) }
    factory { GetFreshExchangeUseCase(repository = get()) }
    factory { GetCachedTodayExchangeUseCase(repository = get()) }
}
