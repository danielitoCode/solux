package com.danielitocode.facturador.features.auth.data.repository

import android.util.Log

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
    private val sessionLeaseTag = "SESSION_LEASE"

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
        Log.i(sessionLeaseTag, "signIn:authenticated userId=$userId")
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
        }.onSuccess { lease ->
            Log.i(sessionLeaseTag, "signIn:lease_issued userId=${user.id} exp=${lease.expiresAtEpochSeconds}")
        }.onFailure { error ->
            Log.e(sessionLeaseTag, "signIn:lease_issue_failed userId=${user.id} type=${error.javaClass.simpleName} message=${error.message}", error)
        }
        user
        }
    }

    override suspend fun signOut(): Result<Unit> = runCatching {
        Log.w(sessionLeaseTag, "signOut:start")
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
        Log.d(sessionLeaseTag, "getSessionUser:start suppressOfflineRestore=$suppressOfflineRestore")
        // Arranque local-first: restaurar lease antes de consultar Supabase.
        // La UI puede entrar al Shell sin esperar inicialización ni conectividad remota.
        if (!suppressOfflineRestore) {
            val offlineUserId = offlineLeaseStore.storedUserId()
            Log.d(sessionLeaseTag, "getSessionUser:storedLeaseUserId=${offlineUserId ?: "none"}")
            val localUser = offlineUserId?.let { restoreOfflineSession(it) }
            if (localUser != null) {
                Log.i(sessionLeaseTag, "getSessionUser:restored_offline userId=${localUser.id}")
                return@runCatching localUser
            }
        }

        val authResult = runCatching { remote.currentUserId() }
        val authenticatedUserId = authResult.getOrNull()
        Log.d(sessionLeaseTag, "getSessionUser:remoteUserId=${authenticatedUserId ?: "none"} remoteError=${authResult.exceptionOrNull()?.javaClass?.simpleName ?: "none"}")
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
        Log.d(sessionLeaseTag, "refreshSession:start force=$force")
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
        Log.d(sessionLeaseTag, "revalidateSessionForSync:start")
        val userId = remote.currentUserId() ?: run {
            Log.w(sessionLeaseTag, "revalidateSessionForSync:no_remote_user; clearing cache")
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
        Log.d(sessionLeaseTag, "loadSessionFromRemote:start forcePermissions=$forcePermissions suppressOfflineRestore=$suppressOfflineRestore")
        if (suppressOfflineRestore) {
            Log.w(sessionLeaseTag, "loadSessionFromRemote:restore_suppressed")
            return null
        }
        val authResult = runCatching { remote.currentUserId() }
        val authenticatedUserId = authResult.getOrNull()
        Log.d(sessionLeaseTag, "loadSessionFromRemote:remoteUserId=${authenticatedUserId ?: "none"} remoteError=${authResult.exceptionOrNull()?.javaClass?.simpleName ?: "none"}")
        if (authenticatedUserId == null) {
            val offlineUserId = offlineLeaseStore.storedUserId()
            Log.w(sessionLeaseTag, "loadSessionFromRemote:no_remote_user storedLeaseUserId=${offlineUserId ?: "none"}")
            return if (offlineUserId != null) restoreOfflineSession(offlineUserId) else {
                mutex.withLock { writeCache(null) }
                null
            }
        }
        val userId = authenticatedUserId
        cacheCleaner.ensureOwner(userId)

        val profile = try {
            remote.getProfile(userId)
        } catch (error: Exception) {
            Log.w(sessionLeaseTag, "loadSessionFromRemote:profile_fetch_failed userId=$userId type=${error.javaClass.simpleName} message=${error.message}", error)
            return restoreOfflineSession(userId)
        }
        if (profile == null) {
            Log.e(sessionLeaseTag, "loadSessionFromRemote:profile_missing_or_inactive userId=$userId; clearing lease")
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
        Log.i(sessionLeaseTag, "loadSessionFromRemote:remote_session_valid userId=$userId permissions=${permissions.size} jobActions=${jobActions.size}")
        // Renovación online best-effort; nunca invalida una sesión remota válida.
        runCatching {
            val accessToken = remote.currentAccessToken() ?: error("Supabase access token unavailable")
            try {
                offlineLeaseClient.renew(accessToken, user)
            } catch (renewError: Exception) {
                Log.w(sessionLeaseTag, "loadSessionFromRemote:renew_failed userId=$userId message=${renewError.message}; trying issue", renewError)
                offlineLeaseClient.issue(accessToken, user)
            }
        }.onSuccess { lease ->
            Log.i(sessionLeaseTag, "loadSessionFromRemote:lease_refreshed userId=$userId exp=${lease.expiresAtEpochSeconds}")
        }.onFailure { error ->
            Log.e(sessionLeaseTag, "loadSessionFromRemote:lease_refresh_failed userId=$userId message=${error.message}", error)
        }
        return user
    }

    private suspend fun restoreOfflineSession(userId: String): User? {
        Log.d(sessionLeaseTag, "restoreOfflineSession:start userId=$userId")
        val lease = offlineLeaseStore.validate(userId)
        if (lease == null) {
            Log.w(sessionLeaseTag, "restoreOfflineSession:lease_invalid userId=$userId")
            mutex.withLock { writeCache(null) }
            return null
        }
        cacheCleaner.ensureOwner(userId)
        val user = offlineLeaseStore.restoreUser(userId)
        if (user == null || !user.isActive || user.id != userId) {
            Log.e(sessionLeaseTag, "restoreOfflineSession:snapshot_invalid userId=$userId userFound=${user != null} active=${user?.isActive}")
            mutex.withLock { writeCache(null) }
            return null
        }
        mutex.withLock {
            writeCache(user, lease.permissions, fromOfflineLease = true, jobActions = lease.jobActionGrants)
        }
        Log.i(sessionLeaseTag, "restoreOfflineSession:success userId=$userId role=${lease.role} exp=${lease.expiresAtEpochSeconds}")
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
