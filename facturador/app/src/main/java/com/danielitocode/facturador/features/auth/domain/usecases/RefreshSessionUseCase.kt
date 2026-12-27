package com.danielitocode.facturador.features.auth.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository

/** Recarga perfil + permisos (p. ej. al volver a foreground). */
class RefreshSessionUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(force: Boolean = true): Result<User?> =
        repository.refreshSession(force)
}

/** Emite cuando cambian los grants en memoria — la nav se recompone. */
class ObservePermissionRevisionUseCase(
    private val repository: AuthRepository
) {
    operator fun invoke() = repository.observePermissionRevision()
}
