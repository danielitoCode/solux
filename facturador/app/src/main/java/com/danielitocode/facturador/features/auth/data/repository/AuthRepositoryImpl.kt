package com.danielitocode.facturador.features.auth.data.repository

import com.danielitocode.facturador.features.auth.data.datasource.remote.AuthRemoteDataSource
import com.danielitocode.facturador.features.auth.data.mapper.toDomain
import com.danielitocode.facturador.features.auth.data.mapper.toDomainOrNull
import com.danielitocode.facturador.features.auth.domain.entities.FeatureAccess
import com.danielitocode.facturador.features.auth.domain.entities.FeatureKey
import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserPermissionGrant
import com.danielitocode.facturador.features.auth.domain.entities.JobActionGrant
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository
import com.danielitocode.facturador.infrastructure.security.OfflineLeaseClient
import com.danielitocode.facturador.infrastructure.security.OfflineLeaseStore
import com.danielitocode.facturador.infrastructure.cache.UserScopedCacheCleaner
import com.danielitocode.facturador.infrastructure.sync.PendingMutationDao
import com.danielitocode.facturador.infrastructure.sync.ActorSessionLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AuthRepositoryImpl(
    private val remote: AuthRemoteDataSource = AuthRemoteDataSource(),
    private val offlineLeaseClient: OfflineLeaseClient,
    private val offlineLeaseStore: OfflineLeaseStore,
    private val pendingMutationDao: PendingMutationDao,
    private val cacheCleaner: UserScopedCacheCleaner
) : AuthRepository {

    private val mutex = Mutex()
    private var cachedUser: User? = null
    private var cachedPermissions: List<UserPermissionGrant> = emptyList()
    private var cachedJobActionGrants: List<JobActionGrant> = emptyList()
    private var cacheAtMs: Long = 0L
    private var cachedFromOfflineLease: Boolean = false
    @Volatile private var suppressOfflineRestore: Boolean = false

    private val sessionTtlMs = 45_000L

    private val _permissionRevision = MutableStateFlow(0L)

    private fun bumpPermissionRevision() {
        _permissionRevision.value = _permissionRevision.value + 1L
    }

    private fun invalidateCache() {
        cachedUser = null
        cachedPermissions = emptyList()
        cachedJobActionGrants = emptyList()
        cacheAtMs = 0L
        cachedFromOfflineLease = false
        bumpPermissionRevision()
    }

    private fun writeCache(
        user: User?,
        permissions: List<UserPermissionGrant> = emptyList(),
        fromOfflineLease: Boolean = false,
        jobActions: List<JobActionGrant> = emptyList()
    ) {
        val previousKeys = cachedPermissions.map { it.featureKey to it.canRead to it.canWrite }.toSet()
        val nextKeys = permissions.map { it.featureKey to it.canRead to it.canWrite }.toSet()
        val previousJobActions = cachedJobActionGrants.toSet()
        val nextJobActions = jobActions.toSet()
        val userChanged = cachedUser?.id != user?.id || cachedUser?.role != user?.role
        val offlineStateChanged = cachedFromOfflineLease != fromOfflineLease
        cachedUser = user
        cachedPermissions = permissions
        cachedJobActionGrants = jobActions
        cacheAtMs = System.currentTimeMillis()
        cachedFromOfflineLease = fromOfflineLease
        if (userChanged || offlineStateChanged || previousKeys != nextKeys || previousJobActions != nextJobActions) {
            bumpPermissionRevision()
        }
    }

    override suspend fun signIn(email: String, password: String): Result<User> = runCatching {
        ActorSessionLock.mutex.withLock {
        val currentActor = remote.currentUserId()
        if (currentActor != null && pendingMutationDao.countRunning(currentActor) > 0) {
            error("running_mutation_must_finish_before_account_switch")
        }
        mutex.withLock { invalidateCache() }
        remote.signIn(email, password)
        suppressOfflineRestore = false
        val userId = remote.currentUserId()
            ?: error("No user returned after sign-in")
        val previousLeaseUserId = offlineLeaseStore.storedUserId()
        if (previousLeaseUserId != null && previousLeaseUserId != userId) {
            offlineLeaseStore.clear()
        }
        cacheCleaner.ensureOwner(userId)
        val profile = remote.getProfile(userId)
            ?: error("Perfil staff no encontrado o inactivo")
        val user = profile.toDomain()
        val permissions = loadPermissions(userId)
        val jobActions = loadJobActionPermissions(userId)
        mutex.withLock { writeCache(user, permissions, jobActions = jobActions) }
        runCatching {
            val accessToken = remote.currentAccessToken() ?: error("Supabase access token unavailable")
            offlineLeaseClient.issue(accessToken, user)
        }
        user
        }
    }

    override suspend fun signOut(): Result<Unit> = runCatching {
        ActorSessionLock.mutex.withLock {
        val currentActor = remote.currentUserId()
        if (currentActor != null && pendingMutationDao.countRunning(currentActor) > 0) {
            error("running_mutation_must_finish_before_logout")
        }
        suppressOfflineRestore = true
        var remoteSignedOut = false
        try {
            remote.signOut()
            remoteSignedOut = true
            mutex.withLock { invalidateCache() }
            offlineLeaseStore.clear()
            cacheCleaner.clear()
        } catch (error: Throwable) {
            if (!remoteSignedOut) suppressOfflineRestore = false
            throw error
        }
        }
    }

    override suspend fun getSessionUser(): Result<User?> = runCatching {
        // Arranque local-first: restaurar lease antes de consultar Supabase.
        // La UI puede entrar al Shell sin esperar inicialización ni conectividad remota.
        if (!suppressOfflineRestore) {
            val offlineUserId = offlineLeaseStore.storedUserId()
            val localUser = offlineUserId?.let { restoreOfflineSession(it) }
            if (localUser != null) return@runCatching localUser
        }

        val authenticatedUserId = runCatching { remote.currentUserId() }.getOrNull()
        mutex.withLock {
            val now = System.currentTimeMillis()
            if (cachedUser != null && cachedUser?.id == authenticatedUserId && now - cacheAtMs < sessionTtlMs &&
                !cachedFromOfflineLease
            ) {
                return@runCatching cachedUser
            }
        }
        loadSessionFromRemote(forcePermissions = true)
    }

    override suspend fun refreshSession(force: Boolean): Result<User?> = runCatching {
        if (!force) {
            val authenticatedUserId = runCatching { remote.currentUserId() }.getOrNull()
            mutex.withLock {
                val now = System.currentTimeMillis()
                if (cachedUser != null && cachedUser?.id == authenticatedUserId && now - cacheAtMs < sessionTtlMs &&
                    (!cachedFromOfflineLease || offlineLeaseStore.validate(cachedUser!!.id) != null)
                ) {
                    return@runCatching cachedUser
                }
            }
        }
        loadSessionFromRemote(forcePermissions = true)
    }

    override suspend fun revalidateSessionForSync(): Result<User?> = runCatching {
        val userId = remote.currentUserId() ?: run {
            mutex.withLock { writeCache(null) }
            return@runCatching null
        }
        cacheCleaner.ensureOwner(userId)
        val profile = remote.getProfile(userId) ?: run {
            offlineLeaseStore.clear()
            cacheCleaner.clear()
            mutex.withLock { writeCache(null) }
            return@runCatching null
        }
        val user = profile.toDomain()
        val permissions = loadPermissions(userId)
        val jobActions = loadJobActionPermissions(userId)
        mutex.withLock { writeCache(user, permissions, jobActions = jobActions) }
        runCatching {
            val accessToken = remote.currentAccessToken() ?: error("Supabase access token unavailable")
            try {
                offlineLeaseClient.renew(accessToken, user)
            } catch (_: Exception) {
                offlineLeaseClient.issue(accessToken, user)
            }
        }
        user
    }

    private suspend fun loadSessionFromRemote(forcePermissions: Boolean): User? {
        if (suppressOfflineRestore) return null
        val authenticatedUserId = runCatching { remote.currentUserId() }.getOrNull()
        if (authenticatedUserId == null) {
            val offlineUserId = offlineLeaseStore.storedUserId()
            return if (offlineUserId != null) restoreOfflineSession(offlineUserId) else {
                mutex.withLock { writeCache(null) }
                null
            }
        }
        val userId = authenticatedUserId
        cacheCleaner.ensureOwner(userId)

        val profile = try {
            remote.getProfile(userId)
        } catch (_: Exception) {
            return restoreOfflineSession(userId)
        }
        if (profile == null) {
            // Respuesta remota válida sin perfil activo: revocación/inactivación confirmada.
            offlineLeaseStore.clear()
            cacheCleaner.clear()
            mutex.withLock { writeCache(null) }
            return null
        }

        val user = profile.toDomain()
        val permissions = try {
            if (forcePermissions) loadPermissions(userId)
            else mutex.withLock { cachedPermissions }.ifEmpty { loadPermissions(userId) }
        } catch (_: Exception) {
            return restoreOfflineSession(userId)
        }
        val jobActions = try {
            loadJobActionPermissions(userId)
        } catch (_: Exception) {
            return restoreOfflineSession(userId)
        }

        mutex.withLock { writeCache(user, permissions, jobActions = jobActions) }
        // Renovación online best-effort; nunca invalida una sesión remota válida.
        runCatching {
            val accessToken = remote.currentAccessToken() ?: error("Supabase access token unavailable")
            try {
                offlineLeaseClient.renew(accessToken, user)
            } catch (_: Exception) {
                offlineLeaseClient.issue(accessToken, user)
            }
        }
        return user
    }

    private suspend fun restoreOfflineSession(userId: String): User? {
        val lease = offlineLeaseStore.validate(userId)
        if (lease == null) {
            mutex.withLock { writeCache(null) }
            return null
        }
        cacheCleaner.ensureOwner(userId)
        val user = offlineLeaseStore.restoreUser(userId)
        if (user == null || !user.isActive || user.id != userId) {
            mutex.withLock { writeCache(null) }
            return null
        }
        mutex.withLock {
            writeCache(user, lease.permissions, fromOfflineLease = true, jobActions = lease.jobActionGrants)
        }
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

    override suspend fun getJobActionPermissions(userId: String): Result<List<JobActionGrant>> =
        runCatching {
            val grants = loadJobActionPermissions(userId)
            mutex.withLock {
                if (cachedUser?.id == userId) {
                    if (cachedJobActionGrants.toSet() != grants.toSet()) bumpPermissionRevision()
                    cachedJobActionGrants = grants
                }
            }
            grants
        }

    override fun hasJobActionPermission(actionKey: String): Boolean {
        val user = cachedUser ?: return false
        if (!user.isActive) return false
        if (cachedFromOfflineLease && offlineLeaseStore.validate(user.id) == null) return false
        val grant = cachedJobActionGrants.find { it.actionKey == actionKey } ?: return false
        return grant.expiresAt?.let { expiresAt ->
            runCatching { java.time.Instant.parse(expiresAt).toEpochMilli() > System.currentTimeMillis() }
                .getOrDefault(false)
        } ?: true
    }

    private suspend fun loadJobActionPermissions(userId: String): List<JobActionGrant> =
        remote.getJobActionPermissions(userId)
            .filter { it.revokedAt == null }
            .mapNotNull { dto ->
                val key = dto.actionKey.takeIf { it.startsWith("jobs.") && it.length > 5 } ?: return@mapNotNull null
                val expiry = dto.expiresAt
                if (expiry != null && runCatching {
                    java.time.Instant.parse(expiry).toEpochMilli() <= System.currentTimeMillis()
                }.getOrDefault(true)) return@mapNotNull null
                JobActionGrant(key, expiry)
            }

    override fun observeAuthState(): Flow<User?> {
        return remote.observeAuthUserId().map { userId ->
            if (userId == null) {
                if (suppressOfflineRestore) {
                    mutex.withLock { invalidateCache() }
                    return@map null
                }
                val offlineUserId = offlineLeaseStore.storedUserId()
                val offlineUser = offlineUserId?.let { restoreOfflineSession(it) }
                if (offlineUser == null) mutex.withLock { invalidateCache() }
                offlineUser
            } else {
                loadSessionFromRemote(forcePermissions = true)
            }
        }
    }

    override fun observePermissionRevision(): Flow<Long> = _permissionRevision.asStateFlow()

    override fun hasFeature(feature: FeatureKey, access: FeatureAccess): Boolean {
        val user = cachedUser ?: return false
        if (!user.isActive) return false
        if (cachedFromOfflineLease && offlineLeaseStore.validate(user.id) == null) return false
        // ADMIN conserva acceso global a módulos; los demás roles requieren grants explícitos.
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
