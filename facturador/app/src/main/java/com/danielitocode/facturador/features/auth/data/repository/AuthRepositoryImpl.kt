package com.danielitocode.facturador.features.auth.data.repository

import com.danielitocode.facturador.features.auth.data.datasource.remote.AuthRemoteDataSource
import com.danielitocode.facturador.features.auth.data.mapper.toDomain
import com.danielitocode.facturador.features.auth.data.mapper.toDomainOrNull
import com.danielitocode.facturador.features.auth.domain.entities.FeatureAccess
import com.danielitocode.facturador.features.auth.domain.entities.FeatureKey
import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserPermissionGrant
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AuthRepositoryImpl(
    private val remote: AuthRemoteDataSource = AuthRemoteDataSource()
) : AuthRepository {

    private val mutex = Mutex()
    private var cachedUser: User? = null
    private var cachedPermissions: List<UserPermissionGrant> = emptyList()
    private var cacheAtMs: Long = 0L

    private val sessionTtlMs = 45_000L

    private fun invalidateCache() {
        cachedUser = null
        cachedPermissions = emptyList()
        cacheAtMs = 0L
    }

    private fun writeCache(user: User?, permissions: List<UserPermissionGrant> = emptyList()) {
        cachedUser = user
        cachedPermissions = permissions
        cacheAtMs = System.currentTimeMillis()
    }

    override suspend fun signIn(email: String, password: String): Result<User> = runCatching {
        mutex.withLock { invalidateCache() }
        remote.signIn(email, password)
        val userId = remote.currentUserId()
            ?: error("No user returned after sign-in")
        val profile = remote.getProfile(userId)
            ?: error("Perfil staff no encontrado o inactivo")
        val user = profile.toDomain()
        val permissions = loadPermissions(userId)
        mutex.withLock { writeCache(user, permissions) }
        user
    }

    override suspend fun signOut(): Result<Unit> = runCatching {
        mutex.withLock { invalidateCache() }
        remote.signOut()
    }

    override suspend fun getSessionUser(): Result<User?> = runCatching {
        mutex.withLock {
            val now = System.currentTimeMillis()
            if (cachedUser != null && now - cacheAtMs < sessionTtlMs) {
                return@runCatching cachedUser
            }
        }
        val userId = remote.currentUserId() ?: run {
            mutex.withLock { writeCache(null) }
            return@runCatching null
        }
        val profile = remote.getProfile(userId)
        if (profile == null) {
            mutex.withLock { writeCache(null) }
            return@runCatching null
        }
        val user = profile.toDomain()
        val permissions = loadPermissions(userId)
        mutex.withLock { writeCache(user, permissions) }
        user
    }

    override suspend fun getUserPermissions(userId: String): Result<List<UserPermissionGrant>> =
        runCatching {
            val grants = loadPermissions(userId)
            mutex.withLock {
                if (cachedUser?.id == userId) {
                    cachedPermissions = grants
                }
            }
            grants
        }

    override fun observeAuthState(): Flow<User?> {
        return remote.observeAuthUserId().map { userId ->
            if (userId == null) {
                mutex.withLock { invalidateCache() }
                null
            } else {
                getSessionUser().getOrNull()
            }
        }
    }

    override fun hasFeature(feature: FeatureKey, access: FeatureAccess): Boolean {
        val user = cachedUser ?: return false
        if (!user.isActive) return false
        // Admin: full access (same philosophy as web BO)
        if (user.role == UserRole.ADMIN) return true
        val grant = cachedPermissions.find { it.featureKey == feature } ?: return false
        if (grant.expiresAt != null) {
            // Simple ISO instant check; invalid parse → treat as expired
            try {
                val exp = java.time.Instant.parse(grant.expiresAt).toEpochMilli()
                if (exp <= System.currentTimeMillis()) return false
            } catch (_: Exception) {
                return false
            }
        }
        return grant.allows(access)
    }

    private suspend fun loadPermissions(userId: String): List<UserPermissionGrant> {
        return remote.getUserPermissions(userId).mapNotNull { it.toDomainOrNull() }
    }
}
