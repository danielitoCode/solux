package com.danielitocode.facturador.features.auth.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository

class GetSessionUserUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(): Result<User?> = repository.getSessionUser()
}
