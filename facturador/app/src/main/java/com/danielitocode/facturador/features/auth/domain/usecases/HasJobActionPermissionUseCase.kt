package com.danielitocode.facturador.features.auth.domain.usecases

import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository

class HasJobActionPermissionUseCase(
    private val repository: AuthRepository
) {
    operator fun invoke(actionKey: String): Boolean =
        repository.hasJobActionPermission(actionKey)
}
