package com.danielitocode.facturador.features.finance.di

import com.danielitocode.facturador.features.finance.data.datasource.remote.FinanceRemoteDataSource
import com.danielitocode.facturador.features.finance.data.repository.FinanceRepositoryImpl
import com.danielitocode.facturador.features.finance.domain.repository.FinanceRepository
import com.danielitocode.facturador.features.finance.domain.usecases.GetChargePaymentsUseCase
import com.danielitocode.facturador.features.finance.domain.usecases.GetCustomerChargeUseCase
import com.danielitocode.facturador.features.finance.domain.usecases.GetCustomerChargesUseCase
import com.danielitocode.facturador.features.finance.domain.usecases.GetFinancialSummaryUseCase
import com.danielitocode.facturador.features.finance.domain.usecases.RecordCustomerPaymentUseCase
import com.danielitocode.facturador.features.finance.ui.viewmodel.ChargeDetailViewModel
import com.danielitocode.facturador.features.finance.ui.viewmodel.FinanceListViewModel
import com.danielitocode.facturador.infrastructure.sync.FacturadorDatabase
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val financeModule = module {
    single { FinanceRemoteDataSource(clientProvider = get()) }
    single { get<FacturadorDatabase>().financeCacheDao() }

    single<FinanceRepository> {
        FinanceRepositoryImpl(
            remote = get(),
            mutationQueue = get(),
            cache = get(),
            networkMonitor = get(),
            authRepository = get(),
            cacheCleaner = get()
        )
    }

    factory { GetCustomerChargesUseCase(repository = get()) }
    factory { GetCustomerChargeUseCase(repository = get()) }
    factory { GetChargePaymentsUseCase(repository = get()) }
    factory { RecordCustomerPaymentUseCase(repository = get()) }
    factory { GetFinancialSummaryUseCase(repository = get()) }

    viewModel {
        FinanceListViewModel(
            getCustomerCharges = get(),
            getFinancialSummary = get()
        )
    }
    viewModel { (chargeId: String) ->
        ChargeDetailViewModel(
            chargeId = chargeId,
            getCharge = get(),
            getPayments = get(),
            recordPayment = get()
        )
    }
}
