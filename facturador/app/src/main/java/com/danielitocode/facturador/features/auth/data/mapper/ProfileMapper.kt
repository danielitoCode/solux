package com.danielitocode.facturador.features.auth.data.mapper

import com.danielitocode.facturador.features.auth.data.dto.PermissionDto
import com.danielitocode.facturador.features.auth.data.dto.ProfileDto
import com.danielitocode.facturador.features.auth.domain.entities.FeatureKey
import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserPermissionGrant
import com.danielitocode.facturador.features.auth.domain.entities.UserRole

fun ProfileDto.toDomain(): User {
    val mappedRole = when (role.lowercase()) {
        "admin" -> UserRole.ADMIN
        "support" -> UserRole.SUPPORT
        "sales" -> UserRole.SALES
        else -> UserRole.SALES
    }
    return User(
        id = id,
        email = email,
        fullName = fullName,
        phone = phone,
        role = mappedRole,
        isActive = isActive,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun PermissionDto.toDomainOrNull(): UserPermissionGrant? {
    val key = FeatureKey.fromRaw(featureKey) ?: return null
    if (revokedAt != null) return null
    return UserPermissionGrant(
        featureKey = key,
        canRead = canRead,
        canWrite = canWrite,
        expiresAt = expiresAt
    )
}
