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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    private val _permissionRevision = MutableStateFlow(0L)

    private fun bumpPermissionRevision() {
        _permissionRevision.value = _permissionRevision.value + 1L
    }

    private fun invalidateCache() {
        cachedUser = null
        cachedPermissions = emptyList()
        cacheAtMs = 0L
        bumpPermissionRevision()
    }

    private fun writeCache(user: User?, permissions: List<UserPermissionGrant> = emptyList()) {
        val previousKeys = cachedPermissions.map { it.featureKey to it.canRead to it.canWrite }.toSet()
        val nextKeys = permissions.map { it.featureKey to it.canRead to it.canWrite }.toSet()
        val userChanged = cachedUser?.id != user?.id || cachedUser?.role != user?.role
        cachedUser = user
        cachedPermissions = permissions
        cacheAtMs = System.currentTimeMillis()
        if (userChanged || previousKeys != nextKeys) {
            bumpPermissionRevision()
        }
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
        loadSessionFromRemote(forcePermissions = true)
    }

    override suspend fun refreshSession(force: Boolean): Result<User?> = runCatching {
        if (!force) {
            mutex.withLock {
                val now = System.currentTimeMillis()
                if (cachedUser != null && now - cacheAtMs < sessionTtlMs) {
                    return@runCatching cachedUser
                }
            }
        }
        loadSessionFromRemote(forcePermissions = true)
    }

    private suspend fun loadSessionFromRemote(forcePermissions: Boolean): User? {
        val userId = remote.currentUserId() ?: run {
            mutex.withLock { writeCache(null) }
            return null
        }
        val profile = try {
            remote.getProfile(userId)
        } catch (_: Exception) {
            // Offline: conserva caché si existe
            return mutex.withLock { cachedUser }
        }
        if (profile == null) {
            mutex.withLock { writeCache(null) }
            return null
        }
        val user = profile.toDomain()
        val permissions = try {
            if (forcePermissions) {
                loadPermissions(userId)
            } else {
                mutex.withLock { cachedPermissions }.ifEmpty { loadPermissions(userId) }
            }
        } catch (_: Exception) {
            mutex.withLock { cachedPermissions }
        }
        mutex.withLock { writeCache(user, permissions) }
        return user
    }

    override suspend fun getUserPermissions(userId: String): Result<List<UserPermissionGrant>> =
        runCatching {
            val grants = loadPermissions(userId)
            mutex.withLock {
                if (cachedUser?.id == userId) {
                    val previous = cachedPermissions.map { it.featureKey to it.canRead to it.canWrite }.toSet()
                    val next = grants.map { it.featureKey to it.canRead to it.canWrite }.toSet()
                    cachedPermissions = grants
                    if (previous != next) bumpPermissionRevision()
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

    override fun observePermissionRevision(): Flow<Long> = _permissionRevision.asStateFlow()

    override fun hasFeature(feature: FeatureKey, access: FeatureAccess): Boolean {
        val user = cachedUser ?: return false
        if (!user.isActive) return false
        if (user.role == UserRole.ADMIN) return true
        val grant = cachedPermissions.find { it.featureKey == feature } ?: return false
        if (grant.expiresAt != null) {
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
