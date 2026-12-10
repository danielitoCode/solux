package com.danielitocode.facturador.features.reservations.di

import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.repository.ReservationRepositoryImpl
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository
import com.danielitocode.facturador.features.reservations.domain.usecases.CancelJobUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetIncomingJobsUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationByIdUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.UpdateJobCriteriaUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.UpdateReservationStatusUseCase
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobDetailViewModel
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobsListViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val reservationsModule = module {
    single { ReservationRemoteDataSource(clientProvider = get()) }
    single<ReservationRepository> { ReservationRepositoryImpl(remote = get()) }

    factory { GetIncomingJobsUseCase(repository = get()) }
    factory { GetReservationByIdUseCase(repository = get()) }
    factory { UpdateReservationStatusUseCase(repository = get()) }
    factory { UpdateJobCriteriaUseCase(repository = get()) }
    factory { CancelJobUseCase(repository = get()) }

    viewModel { JobsListViewModel(getIncomingJobs = get()) }
    viewModel { (jobId: String) ->
        JobDetailViewModel(
            jobId = jobId,
            getById = get(),
            updateStatus = get(),
            updateCriteria = get(),
            cancelJob = get()
        )
    }
}
