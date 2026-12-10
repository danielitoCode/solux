package com.danielitocode.facturador.features.auth.domain.repository

import com.danielitocode.facturador.features.auth.domain.entities.User

interface AuthRepository {
    suspend fun signIn(email: String, password: String): Result<User>
    suspend fun signOut(): Result<Unit>
    suspend fun currentUser(): Result<User?>
    suspend fun refreshSession(): Result<User?>
    fun hasFeature(feature: String): Boolean
}
