package com.danielitocode.facturador.di

import com.danielitocode.facturador.features.finance.data.datasource.remote.FinanceRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationWorkRemoteDataSource
import com.danielitocode.facturador.infrastructure.data.cloudinary.CloudinaryConfig
import com.danielitocode.facturador.infrastructure.data.cloudinary.CloudinaryUploader
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import com.danielitocode.facturador.infrastructure.media.ImageCompressor
import com.danielitocode.facturador.infrastructure.network.NetworkMonitor
import com.danielitocode.facturador.infrastructure.sync.FacturadorDatabase
import com.danielitocode.facturador.infrastructure.sync.MutationExecutor
import com.danielitocode.facturador.infrastructure.sync.MutationQueue
import com.danielitocode.facturador.infrastructure.sync.SyncBootstrap
import com.danielitocode.facturador.infrastructure.sync.SyncScheduler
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
    single { FacturadorDatabase.create(androidContext()) }
    single { get<FacturadorDatabase>().pendingMutationDao() }

    single {
        MutationExecutor(
            reservationRemote = get(),
            workRemote = get(),
            financeRemote = get()
        )
    }
    single { SyncScheduler(context = androidContext()) }
    single {
        MutationQueue(
            dao = get(),
            executor = get(),
            networkMonitor = get(),
            syncScheduler = get()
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

    // Datasources usados por MutationExecutor (además de los módulos feature)
    single { ReservationRemoteDataSource(clientProvider = get()) }
    single { ReservationWorkRemoteDataSource(clientProvider = get()) }
    single { FinanceRemoteDataSource(clientProvider = get()) }
}
