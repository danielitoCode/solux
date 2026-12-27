package com.danielitocode.facturador.di

import com.danielitocode.facturador.infrastructure.data.cloudinary.CloudinaryConfig
import com.danielitocode.facturador.features.reservations.data.datasource.remote.BusinessEstimateRemoteDataSource
import com.danielitocode.facturador.infrastructure.data.cloudinary.CloudinaryUploader
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import com.danielitocode.facturador.infrastructure.media.ImageCompressor
import com.danielitocode.facturador.infrastructure.network.NetworkMonitor
import com.danielitocode.facturador.infrastructure.network.NetworkStatus
import com.danielitocode.facturador.infrastructure.security.OfflineLeaseClient
import com.danielitocode.facturador.infrastructure.security.OfflineLeaseStore
import com.danielitocode.facturador.infrastructure.cache.BusinessEstimateDao
import com.danielitocode.facturador.infrastructure.cache.UserScopedCacheCleaner
import com.danielitocode.facturador.infrastructure.sync.FacturadorDatabase
import com.danielitocode.facturador.infrastructure.sync.MutationExecutor
import com.danielitocode.facturador.infrastructure.sync.MutationExecution
import com.danielitocode.facturador.infrastructure.sync.MutationQueue
import com.danielitocode.facturador.infrastructure.sync.SyncBootstrap
import com.danielitocode.facturador.infrastructure.sync.SyncScheduler
import com.danielitocode.facturador.infrastructure.sync.SyncScheduling
import com.danielitocode.facturador.infrastructure.sync.SyncDeviceIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val appModule = module {
    single { SupabaseClientProvider }
    single { CloudinaryConfig }
    single { CloudinaryUploader(config = get()) }
    single { ImageCompressor(appContext = androidContext().applicationContext) }

    single { NetworkMonitor(context = androidContext()) }
    single<NetworkStatus> { get<NetworkMonitor>() }
    single { OfflineLeaseStore(context = androidContext()) }
    single { OfflineLeaseClient(context = androidContext(), store = get()) }
    single { FacturadorDatabase.create(androidContext()) }
    single { UserScopedCacheCleaner(context = androidContext(), database = get()) }
    single { get<FacturadorDatabase>().pendingMutationDao() }

    // Datasources vienen de reservationsModule / financeModule (no duplicar)
    single {
        MutationExecutor(
            reservationRemote = get(),
            workRemote = get(),
            financeRemote = get(),
            reservationCache = get(),
            businessEstimateRemote = get(),
            businessEstimateDao = get(),
            technicalSurveyRemote = get(),
            cacheCleaner = get()
        )
    }
    single { SyncScheduler(context = androidContext()) }
    single<SyncScheduling> { get<SyncScheduler>() }
    single<MutationExecution> { get<MutationExecutor>() }
    single { SyncDeviceIdentity(context = androidContext()) }
    single {
        MutationQueue(
            dao = get(),
            executor = get(),
            networkMonitor = get(),
            syncScheduler = get(),
            offlineLeaseStore = get()
        )
    }

    single(createdAtStart = true) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        SyncBootstrap(
            networkMonitor = get(),
            syncScheduler = get(),
            appScope = scope
        ).also { it.start() }
    }
}
