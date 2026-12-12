package com.danielitocode.facturador.features.auth.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.UserPermissionGrant
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository

class GetUserPermissionsUseCase(
    private val repository: AuthRepository
) {
    suspend operator fun invoke(userId: String): Result<List<UserPermissionGrant>> =
        repository.getUserPermissions(userId)
}
