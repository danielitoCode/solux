package com.danielitocode.facturador.features.reservations.di

import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.exchange.domain.usecases.GetFreshExchangeUseCase
import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.datasource.remote.BusinessEstimateRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.datasource.remote.CustomerQuotationRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationTechnicalSurveyRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.repository.ReservationTechnicalSurveyRepository
import com.danielitocode.facturador.features.reservations.data.repository.CustomerQuotationRepository
import com.danielitocode.facturador.features.reservations.ui.viewmodel.CustomerQuotationViewModel
import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationWorkRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.repository.ReservationRepositoryImpl
import com.danielitocode.facturador.features.reservations.data.repository.BusinessEstimateRepositoryImpl
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateRepository
import com.danielitocode.facturador.features.reservations.domain.usecases.GetBusinessEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetBusinessEstimateSyncStatusUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.ResolveBusinessEstimateConflictUseRemoteUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.ResolveBusinessEstimateConflictKeepLocalUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.ObserveBusinessEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.RemoveConsumableEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.ReplaceGeneratedForecastUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.RemoveCustomerProvidedMaterialUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.SaveBusinessEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.SaveConsumableEstimateUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.SaveCustomerProvidedMaterialUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.SaveLaborEstimateUseCase
import com.danielitocode.facturador.features.reservations.data.repository.ReservationWorkRepositoryImpl
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationWorkRepository
import com.danielitocode.facturador.features.reservations.domain.usecases.AddJobMaterialUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.CancelJobFinancialUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.CancelJobUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.CloseJobUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.CreateReservationUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetIncomingJobsUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetJobCloseoutDataUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetJobMaterialsDataUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationByIdUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.RemoveJobMaterialUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.SetJobMaterialsUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.UpdateJobCriteriaUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.UpdateReservationStatusUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.ListOperationalUsersUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetWorkAssignmentHistoryUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationWorkAccessUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.AssignEngineerUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.SetWorkOperatorUseCase
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobCancelViewModel
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobCloseoutViewModel
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobDetailViewModel
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobMaterialsViewModel
import com.danielitocode.facturador.features.reservations.ui.viewmodel.LaborEstimateEditorViewModel
import com.danielitocode.facturador.features.reservations.ui.viewmodel.ConsumableEstimateEditorViewModel
import com.danielitocode.facturador.features.reservations.ui.viewmodel.JobsListViewModel
import com.danielitocode.facturador.features.reservations.ui.viewmodel.CreateReservationViewModel
import com.danielitocode.facturador.features.reservations.ui.viewmodel.WorkAssignmentViewModel
import com.danielitocode.facturador.infrastructure.sync.FacturadorDatabase
import com.danielitocode.facturador.infrastructure.sync.TechnicalSurveyCacheDao
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val reservationsModule = module {
    single { ReservationRemoteDataSource(clientProvider = get()) }
    single { BusinessEstimateRemoteDataSource(clientProvider = get()) }
    single { CustomerQuotationRemoteDataSource(clientProvider = get()) }
    single { ReservationTechnicalSurveyRemoteDataSource(clientProvider = get()) }
    single { ReservationTechnicalSurveyRepository(remote = get(), cache = get(), mutationQueue = get(), authRepository = get(), cacheCleaner = get()) }
    single { CustomerQuotationRepository(remote = get()) }
    single { ReservationWorkRemoteDataSource(clientProvider = get()) }

    single { get<FacturadorDatabase>().reservationCacheDao() }
    single { get<FacturadorDatabase>().materialsCacheDao() }
    single { get<FacturadorDatabase>().businessEstimateDao() }
    single { get<FacturadorDatabase>().technicalSurveyCacheDao() }
    single { get<FacturadorDatabase>().invoiceSnapshotDao() }
    single<BusinessEstimateRepository> { BusinessEstimateRepositoryImpl(dao = get(), mutationQueue = get(), remote = get(), deviceIdentity = get(), authRepository = get(), cacheCleaner = get()) }

    single<ReservationRepository> {
        ReservationRepositoryImpl(
            remote = get(),
            cache = get(),
            networkMonitor = get(),
            mutationQueue = get(),
            cacheCleaner = get()
        )
    }
    single<ReservationWorkRepository> {
        ReservationWorkRepositoryImpl(
            remote = get(),
            mutationQueue = get(),
            materialsCache = get(),
            networkMonitor = get(),
            businessEstimateRepository = get(),
            invoiceSnapshotDao = get(),
            cacheCleaner = get()
        )
    }

    factory { GetBusinessEstimateUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }
    factory { GetBusinessEstimateSyncStatusUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }
    factory { ResolveBusinessEstimateConflictUseRemoteUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }
    factory { ResolveBusinessEstimateConflictKeepLocalUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }
    factory { ObserveBusinessEstimateUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }
    factory { SaveBusinessEstimateUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get(), getReservation = get()) }
    factory { SaveLaborEstimateUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }
    factory { SaveConsumableEstimateUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get(), getReservation = get()) }
    factory { ReplaceGeneratedForecastUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get(), getReservation = get()) }
    factory { RemoveConsumableEstimateUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get(), getReservation = get()) }
    factory { SaveCustomerProvidedMaterialUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }
    factory { RemoveCustomerProvidedMaterialUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }

    factory { GetIncomingJobsUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get()) }
    factory { CreateReservationUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get()) }
    factory { GetReservationByIdUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get()) }
    factory { UpdateReservationStatusUseCase(repository = get(), getSessionUser = get(), getWorkAccess = get(), hasJobActionPermission = get()) }
    factory { UpdateJobCriteriaUseCase(repository = get(), getSessionUser = get(), getWorkAccess = get(), hasJobActionPermission = get()) }
    factory { CancelJobUseCase(repository = get(), getSessionUser = get(), getWorkAccess = get(), hasJobActionPermission = get()) }
    factory { ListOperationalUsersUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get()) }
    factory { GetWorkAssignmentHistoryUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get()) }
    factory { GetReservationWorkAccessUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get()) }
    factory { AssignEngineerUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get()) }
    factory { SetWorkOperatorUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }

    factory { GetJobMaterialsDataUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get()) }
    factory { AddJobMaterialUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }
    factory { RemoveJobMaterialUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }
    factory { SetJobMaterialsUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get(), getWorkAccess = get()) }

    factory { GetJobCloseoutDataUseCase(repository = get(), getSessionUser = get(), hasJobActionPermission = get()) }
    factory { CloseJobUseCase(repository = get(), getSessionUser = get(), getWorkAccess = get(), hasJobActionPermission = get()) }
    factory { CancelJobFinancialUseCase(repository = get(), getSessionUser = get(), getWorkAccess = get(), hasJobActionPermission = get()) }

    viewModel { JobsListViewModel(getIncomingJobs = get(), hasJobActionPermission = get()) }
    viewModel { CreateReservationViewModel(createReservation = get()) }
    viewModel { (reservationId: String) ->
        CustomerQuotationViewModel(
            reservationId = reservationId,
            repository = get(),
            getEstimate = get(),
            observeEstimate = get(),
            getReservation = get(),
            getSessionUser = get(),
            hasJobActionPermission = get(),
            getFreshExchange = get()
        )
    }
    viewModel { (reservationId: String) ->
        LaborEstimateEditorViewModel(
            reservationId = reservationId,
            observeEstimate = get(),
            saveLaborEstimate = get(),
            getSessionUser = get(),
            getWorkAccess = get(),
            hasJobActionPermission = get()
        )
    }
    viewModel { (reservationId: String) ->
        ConsumableEstimateEditorViewModel(
            reservationId = reservationId,
            getMaterialsData = get(),
            observeEstimate = get(),
            saveConsumable = get(),
            replaceGeneratedForecastUseCase = get(),
            removeConsumable = get(),
            saveCustomerMaterial = get(),
            removeCustomerMaterial = get(),
            getSessionUser = get(),
            getWorkAccess = get(),
            getReservation = get(),
            hasJobActionPermission = get(),
            technicalSurveyRepository = get(),
            getFreshExchange = get()
        )
    }
    viewModel { (reservationId: String) ->
        WorkAssignmentViewModel(
            reservationId = reservationId,
            getReservation = get(),
            listUsers = get(),
            getHistory = get(),
            assignEngineer = get(),
            setOperator = get(),
            getSessionUser = get(),
            getWorkAccess = get(),
            hasJobActionPermission = get()
        )
    }
    viewModel { (jobId: String) ->
        JobDetailViewModel(
            jobId = jobId,
            getById = get(),
            updateStatus = get(),
            updateCriteria = get(),
            cancelJob = get(),
            getSessionUser = get(),
            getWorkAccess = get(),
            hasJobActionPermission = get()
        )
    }
    viewModel { (reservationId: String) ->
        JobMaterialsViewModel(
            reservationId = reservationId,
            getMaterialsData = get(),
            addMaterial = get(),
            removeMaterial = get(),
            getSessionUser = get(),
            getWorkAccess = get(),
            hasJobActionPermission = get()
        )
    }
    viewModel { (reservationId: String, status: ReservationStatus, onClosed: () -> Unit) ->
        JobCloseoutViewModel(
            reservationId = reservationId,
            initialStatus = status,
            getCloseoutData = get(),
            getReservationById = get(),
            closeJob = get(),
            getSessionUser = get(),
            getWorkAccess = get(),
            hasJobActionPermission = get(),
            getFreshExchange = get(),
            onClosed = onClosed
        )
    }
    viewModel { (reservationId: String, status: ReservationStatus, onCancelled: () -> Unit) ->
        JobCancelViewModel(
            reservationId = reservationId,
            initialStatus = status,
            cancelFinancial = get(),
            getSessionUser = get(),
            getWorkAccess = get(),
            hasJobActionPermission = get(),
            onCancelled = onCancelled
        )
    }
}
