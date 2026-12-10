package com.danielitocode.facturador.features.auth.domain.entities

/**
 * Staff only — clients do not authenticate (same rule as Solux web).
 */
enum class UserRole {
    ADMIN,
    SUPPORT,
    SALES
}

data class User(
    val id: String,
    val email: String,
    val fullName: String,
    val phone: String? = null,
    val role: UserRole,
    val isActive: Boolean,
    val permissions: Set<String> = emptySet(),
    val createdAt: String,
    val updatedAt: String
)
