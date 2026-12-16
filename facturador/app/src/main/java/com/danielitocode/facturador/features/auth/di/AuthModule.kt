package com.danielitocode.facturador.features.auth.di

import com.danielitocode.facturador.features.auth.data.datasource.remote.AuthRemoteDataSource
import com.danielitocode.facturador.features.auth.data.repository.AuthRepositoryImpl
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.GetUserPermissionsUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasFeatureUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.ObserveAuthStateUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.ObservePermissionRevisionUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.RefreshSessionUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.SignInUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.SignOutUseCase
import com.danielitocode.facturador.features.auth.ui.viewmodel.AuthViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val authModule = module {
    single { AuthRemoteDataSource(clientProvider = get()) }
    single<AuthRepository> {
        AuthRepositoryImpl(
            remote = get(),
            offlineLeaseClient = get(),
            offlineLeaseStore = get(),
            pendingMutationDao = get(),
            cacheCleaner = get()
        )
    }

    factory { SignInUseCase(repository = get()) }
    factory { SignOutUseCase(repository = get()) }
    factory { GetSessionUserUseCase(repository = get()) }
    factory { HasJobActionPermissionUseCase(repository = get()) }
    factory { GetUserPermissionsUseCase(repository = get()) }
    factory { ObserveAuthStateUseCase(repository = get()) }
    factory { HasFeatureUseCase(repository = get()) }
    factory { RefreshSessionUseCase(repository = get()) }
    factory { ObservePermissionRevisionUseCase(repository = get()) }

    viewModel {
        AuthViewModel(
            signIn = get(),
            signOut = get(),
            getSessionUser = get(),
            observeAuthState = get(),
            refreshSession = get()
        )
    }
}
