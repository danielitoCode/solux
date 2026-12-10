package com.danielitocode.facturador.features.auth.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository

class SignInUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(email: String, password: String): Result<User> =
        repository.signIn(email, password)
}

class SignOutUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(): Result<Unit> = repository.signOut()
}

class GetCurrentUserUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(): Result<User?> = repository.currentUser()
}

class RefreshSessionUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(): Result<User?> = repository.refreshSession()
}

class HasFeatureUseCase(
    private val repository: AuthRepository
) {
    operator fun invoke(feature: String): Boolean = repository.hasFeature(feature)
}
