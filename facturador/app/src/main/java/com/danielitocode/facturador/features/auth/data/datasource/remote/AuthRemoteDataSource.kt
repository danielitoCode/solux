package com.danielitocode.facturador.features.auth.data.datasource.remote

import com.danielitocode.facturador.features.auth.data.dto.PermissionDto
import com.danielitocode.facturador.features.auth.data.dto.JobActionPermissionDto
import com.danielitocode.facturador.features.auth.data.dto.ProfileDto
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AuthRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun signIn(email: String, password: String) {
        clientProvider.assertConfigured()
        client.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    suspend fun signOut() {
        clientProvider.assertConfigured()
        client.auth.signOut()
    }

    suspend fun currentUserId(): String? {
        if (!clientProvider.isConfigured) return null
        // Auth carga sesión persistida de forma asíncrona al crear SupabaseClient.
        // No interpretar currentUserOrNull() == null como logout antes de terminar esa carga.
        client.auth.awaitInitialization()
        return client.auth.currentUserOrNull()?.id
    }

    suspend fun currentAccessToken(): String? {
        if (!clientProvider.isConfigured) return null
        client.auth.awaitInitialization()
        return client.auth.currentSessionOrNull()?.accessToken
    }

    suspend fun getProfile(userId: String): ProfileDto? {
        clientProvider.assertConfigured()
        return client
            .from("profiles")
            .select {
                filter {
                    eq("id", userId)
                    eq("is_active", true)
                }
            }
            .decodeSingleOrNull<ProfileDto>()
    }

    suspend fun getUserPermissions(userId: String): List<PermissionDto> {
        clientProvider.assertConfigured()
        return client
            .from("user_permissions")
            .select {
                filter {
                    eq("user_id", userId)
                    exact("revoked_at", null)
                }
            }
            .decodeList<PermissionDto>()
    }

    suspend fun getJobActionPermissions(userId: String): List<JobActionPermissionDto> {
        clientProvider.assertConfigured()
        return client
            .from("job_action_permissions")
            .select {
                filter {
                    eq("user_id", userId)
                    exact("revoked_at", null)
                }
            }
            .decodeList<JobActionPermissionDto>()
    }

    /** Emite userId o null según el estado de sesión. */
    fun observeAuthUserId(): Flow<String?> {
        if (!clientProvider.isConfigured) {
            return kotlinx.coroutines.flow.flowOf(null)
        }
        return client.auth.sessionStatus.map { status ->
            when (status) {
                is SessionStatus.Authenticated -> status.session.user?.id
                else -> null
            }
        }
    }
}
