package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.FeatureAccess
import com.danielitocode.facturador.features.auth.domain.entities.FeatureKey
import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserPermissionGrant
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimate
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateRepository
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateSyncStatus
import java.math.BigDecimal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessEstimateUseCasesTest {

    @Test
    fun saveBusinessEstimate_allowsActiveAdmin() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val useCase = SaveBusinessEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ADMIN, active = true)))
        )

        val result = useCase("job-1", BusinessEstimate())

        assertTrue(result.isSuccess)
        assertEquals("job-1", repository.savedReservationId)
    }

    @Test
    fun saveBusinessEstimate_rejectsOperator() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val useCase = SaveBusinessEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.SUPPORT, active = true)))
        )

        val result = useCase("job-1", BusinessEstimate())

        assertTrue(result.isFailure)
        assertFalse(repository.saveAllCalled)
    }

    @Test
    fun saveBusinessEstimate_rejectsInactiveAdmin() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val useCase = SaveBusinessEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ADMIN, active = false)))
        )

        val result = useCase("job-1", BusinessEstimate())

        assertTrue(result.isFailure)
        assertFalse(repository.saveAllCalled)
    }

    @Test
    fun resolveConflictUseRemote_allowsActiveAdmin() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val useCase = ResolveBusinessEstimateConflictUseRemoteUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ADMIN, active = true)))
        )

        val result = useCase("job-1")

        assertTrue(result.isSuccess)
        assertTrue(repository.resolveRemoteCalled)
    }

    @Test
    fun resolveConflictKeepLocal_rejectsOperator() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val useCase = ResolveBusinessEstimateConflictKeepLocalUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.SUPPORT, active = true)))
        )

        val result = useCase("job-1")

        assertTrue(result.isFailure)
        assertFalse(repository.keepLocalCalled)
    }

    private fun user(role: UserRole, active: Boolean) = User(
        id = "staff-1",
        email = "staff@example.com",
        fullName = "Staff",
        role = role,
        isActive = active,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    )

    private class FakeAuthRepository(private val currentUser: User?) : AuthRepository {
        override suspend fun signIn(email: String, password: String) = Result.failure<User>(UnsupportedOperationException())
        override suspend fun signOut() = Result.success(Unit)
        override suspend fun getSessionUser() = Result.success(currentUser)
        override suspend fun refreshSession(force: Boolean) = Result.success(currentUser)
        override suspend fun getUserPermissions(userId: String) = Result.success(emptyList<UserPermissionGrant>())
        override fun observeAuthState(): Flow<User?> = emptyFlow()
        override fun observePermissionRevision(): Flow<Long> = emptyFlow()
        override fun hasFeature(feature: FeatureKey, access: FeatureAccess) = false
    }

    private class FakeBusinessEstimateRepository : BusinessEstimateRepository {
        var saveAllCalled = false
        var savedReservationId: String? = null
        var resolveRemoteCalled = false
        var keepLocalCalled = false

        override suspend fun getByReservation(reservationId: String) = BusinessEstimate()
        override suspend fun refreshFromRemote(reservationId: String) =
            BusinessEstimateSyncStatus(0, false, false, null)
        override suspend fun enqueuePendingLocalChanges() = Unit
        override suspend fun getSyncStatus(reservationId: String) =
            BusinessEstimateSyncStatus(0, false, false, null)
        override suspend fun resolveConflictUseRemote(reservationId: String) {
            resolveRemoteCalled = true
        }
        override suspend fun resolveConflictKeepLocal(reservationId: String) {
            keepLocalCalled = true
        }
        override fun observeByReservation(reservationId: String): Flow<BusinessEstimate> = emptyFlow()
        override suspend fun saveLabor(estimate: LaborEstimate) = Unit
        override suspend fun saveConsumable(estimate: ConsumableEstimate) = Unit
        override suspend fun removeConsumable(reservationId: String, estimateId: String) = Unit
        override suspend fun saveCustomerProvidedMaterial(material: CustomerProvidedMaterial) = Unit
        override suspend fun removeCustomerProvidedMaterial(reservationId: String, materialId: String) = Unit
        override suspend fun saveAll(reservationId: String, estimate: BusinessEstimate) {
            saveAllCalled = true
            savedReservationId = reservationId
        }
    }
}
