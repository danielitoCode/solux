package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.FeatureAccess
import com.danielitocode.facturador.features.auth.domain.entities.FeatureKey
import com.danielitocode.facturador.features.auth.domain.entities.JobActionGrant
import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserPermissionGrant
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReservationAuthorizationTest {

    @Test
    fun adminWithoutExplicitGrantCannotAssignEngineer() = runBlocking {
        val repository = FakeAuthRepository(user(UserRole.ADMIN), emptySet())

        val result = runCatching {
            requireAdminAction(
                GetSessionUserUseCase(repository),
                HasJobActionPermissionUseCase(repository),
                "jobs.assign_engineer"
            )
        }

        assertTrue(result.isFailure)
    }

    @Test
    fun adminWithMatchingGrantCanAssignEngineer() = runBlocking {
        val repository = FakeAuthRepository(
            user(UserRole.ADMIN),
            setOf("jobs.assign_engineer")
        )

        val authorized = requireAdminAction(
            GetSessionUserUseCase(repository),
            HasJobActionPermissionUseCase(repository),
            "jobs.assign_engineer"
        )

        assertEquals(UserRole.ADMIN, authorized.role)
    }

    @Test
    fun adminGrantForDifferentActionDoesNotAuthorizeAssignment() = runBlocking {
        val repository = FakeAuthRepository(
            user(UserRole.ADMIN),
            setOf("jobs.create")
        )

        val result = runCatching {
            requireAdminAction(
                GetSessionUserUseCase(repository),
                HasJobActionPermissionUseCase(repository),
                "jobs.assign_engineer"
            )
        }

        assertTrue(result.isFailure)
    }

    @Test
    fun inactiveAdminCannotUseGrant() = runBlocking {
        val repository = FakeAuthRepository(
            user(UserRole.ADMIN, active = false),
            setOf("jobs.assign_engineer")
        )

        val result = runCatching {
            requireAdminAction(
                GetSessionUserUseCase(repository),
                HasJobActionPermissionUseCase(repository),
                "jobs.assign_engineer"
            )
        }

        assertTrue(result.isFailure)
    }

    private fun user(role: UserRole, active: Boolean = true) = User(
        id = "staff-1",
        email = "staff@example.test",
        fullName = "Staff",
        role = role,
        isActive = active,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    )

    private class FakeAuthRepository(
        private val currentUser: User?,
        private val grants: Set<String>
    ) : AuthRepository {
        override suspend fun signIn(email: String, password: String): Result<User> =
            Result.failure(UnsupportedOperationException())

        override suspend fun signOut(): Result<Unit> = Result.success(Unit)
        override suspend fun getSessionUser(): Result<User?> = Result.success(currentUser)
        override suspend fun refreshSession(force: Boolean): Result<User?> = Result.success(currentUser)
        override suspend fun revalidateSessionForSync(): Result<User?> = Result.success(currentUser)
        override suspend fun getUserPermissions(userId: String): Result<List<UserPermissionGrant>> =
            Result.success(emptyList())

        override suspend fun getJobActionPermissions(userId: String): Result<List<JobActionGrant>> =
            Result.success(emptyList())

        override fun hasJobActionPermission(actionKey: String): Boolean = actionKey in grants
        override fun observeAuthState(): Flow<User?> = emptyFlow()
        override fun observePermissionRevision(): Flow<Long> = emptyFlow()
        override fun hasFeature(feature: FeatureKey, access: FeatureAccess): Boolean = false
    }
}
