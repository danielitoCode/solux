package com.danielitocode.facturador.features.auth.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository

class SignInUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(email: String, password: String): Result<User> {
        val normalizedEmail = email.trim()
        if (normalizedEmail.isEmpty() || password.isEmpty()) {
            return Result.failure(IllegalArgumentException("Email y contraseña son obligatorios"))
        }
        return repository.signIn(normalizedEmail, password)
    }
}
