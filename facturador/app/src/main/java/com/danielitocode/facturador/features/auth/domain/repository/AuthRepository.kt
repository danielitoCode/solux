package com.danielitocode.facturador.features.auth.domain.repository

import com.danielitocode.facturador.features.auth.domain.entities.FeatureAccess
import com.danielitocode.facturador.features.auth.domain.entities.FeatureKey
import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserPermissionGrant
import com.danielitocode.facturador.features.auth.domain.entities.JobActionGrant
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de autenticación staff.
 * La capa data implementa remoto (Supabase) + caché de sesión/permisos.
 */
interface AuthRepository {

    suspend fun signIn(email: String, password: String): Result<User>

    suspend fun signOut(): Result<Unit>

    /** Usuario de sesión actual (profile staff activo) o null si no hay sesión. */
    suspend fun getSessionUser(): Result<User?>

    /**
     * Recarga perfil + permisos desde red (ignora TTL si [force]).
     * Usado al volver a foreground.
     */
    suspend fun refreshSession(force: Boolean = true): Result<User?>

    /** Revalidación estrictamente online antes de ejecutar mutaciones en cola. */
    suspend fun revalidateSessionForSync(): Result<User?>

    /** Grants de permisos del usuario (user_permissions). */
    suspend fun getUserPermissions(userId: String): Result<List<UserPermissionGrant>>

    /** Grants persistentes por acción jobs.*. */
    suspend fun getJobActionPermissions(userId: String): Result<List<JobActionGrant>>

    /** Comprueba grant jobs.* vigente en la sesión actual. */
    fun hasJobActionPermission(actionKey: String): Boolean

    /**
     * Observa cambios de auth (login/logout/token refresh).
     * Emite User? — null cuando no hay sesión.
     */
    fun observeAuthState(): Flow<User?>

    /**
     * Sube cuando cambian los grants en memoria (login, refresh, logout).
     * La nav observa este flujo para recomponerse.
     */
    fun observePermissionRevision(): Flow<Long>

    /**
     * Comprueba si el usuario en sesión tiene acceso a la feature.
     * Se basa exclusivamente en grants explícitos en memoria.
     */
    fun hasFeature(feature: FeatureKey, access: FeatureAccess = FeatureAccess.READ): Boolean
}
