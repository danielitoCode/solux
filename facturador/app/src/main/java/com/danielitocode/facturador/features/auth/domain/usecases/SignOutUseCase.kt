package com.danielitocode.facturador.features.auth.domain.usecases

import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository

class SignOutUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(): Result<Unit> = repository.signOut()
}
