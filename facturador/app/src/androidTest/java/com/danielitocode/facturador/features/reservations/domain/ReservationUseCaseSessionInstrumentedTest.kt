package com.danielitocode.facturador.features.reservations.domain

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.danielitocode.facturador.features.auth.domain.entities.FeatureAccess
import com.danielitocode.facturador.features.auth.domain.entities.FeatureKey
import com.danielitocode.facturador.features.auth.domain.entities.JobActionGrant
import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserPermissionGrant
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.OperationalUser
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.entities.WorkAssignmentEvent
import com.danielitocode.facturador.features.reservations.domain.repository.CreateReservationInput
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository
import com.danielitocode.facturador.features.reservations.domain.usecases.GetIncomingJobsUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.CreateReservationUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.ListOperationalUsersUseCase
import com.danielitocode.facturador.infrastructure.sync.SyncWrite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReservationUseCaseSessionInstrumentedTest {

    @Test
    fun engineerAndAdminCanCreateWithExplicitGrantButOperatorCannot() = runBlocking {
        val auth = FakeAuthRepository()
        val repository = FakeReservationRepository()
        val useCase = CreateReservationUseCase(
            repository,
            GetSessionUserUseCase(auth),
            HasJobActionPermissionUseCase(auth)
        )
        val input = CreateReservationInput(
            id = "reservation-1",
            customerName = "Cliente",
            customerEmail = "cliente@example.test",
            customerPhone = "+5350000000",
            serviceCategory = "Instalación",
            preferredDate = "2026-12-23",
            preferredTimeSlot = "morning"
        )

        auth.currentUser = user("engineer")
        assertTrue(useCase(input).isFailure)
        assertEquals(0, repository.createCalls)

        auth.grants += "jobs.create"
        assertTrue(useCase(input).isSuccess)
        assertEquals(1, repository.createCalls)

        auth.currentUser = user("admin").copy(role = UserRole.ADMIN)
        assertTrue(useCase(input).isSuccess)
        assertEquals(2, repository.createCalls)

        auth.currentUser = user("operator").copy(role = UserRole.OPERATOR)
        assertTrue(useCase(input).isFailure)
        assertEquals(2, repository.createCalls)
    }

    @Test
    fun incomingJobsRequiresActiveSessionAndExplicitReadGrant() = runBlocking {
        val auth = FakeAuthRepository()
        val repository = FakeReservationRepository()
        val useCase = GetIncomingJobsUseCase(
            repository,
            GetSessionUserUseCase(auth),
            HasJobActionPermissionUseCase(auth)
        )

        assertTrue(useCase().isFailure)
        assertEquals(0, repository.incomingCalls)

        auth.currentUser = user("inactive", active = false)
        auth.grants += "jobs.read_team"
        assertTrue(useCase().isFailure)
        assertEquals(0, repository.incomingCalls)

        auth.currentUser = user("staff-a")
        auth.grants.clear()
        assertTrue(useCase().isFailure)
        assertEquals(0, repository.incomingCalls)

        auth.grants += "jobs.read_team"
        assertTrue(useCase().isSuccess)
        assertEquals(1, repository.incomingCalls)
    }

    @Test
    fun operationalUserListingEnforcesRoleAndGrantMatrix() = runBlocking {
        val auth = FakeAuthRepository()
        val repository = FakeReservationRepository()
        val useCase = ListOperationalUsersUseCase(
            repository,
            GetSessionUserUseCase(auth),
            HasJobActionPermissionUseCase(auth)
        )

        // Admin can request only Engineer and Operator with assign_engineer.
        auth.currentUser = user("admin").copy(role = UserRole.ADMIN)
        assertTrue(useCase("engineer").isFailure)
        assertTrue(useCase("operator").isFailure)
        auth.grants += "jobs.assign_engineer"
        assertTrue(useCase(" ENGINEER ").isSuccess)
        assertTrue(useCase("Operator").isSuccess)
        assertTrue(useCase("admin").isFailure)
        assertTrue(useCase("engineer;operator").isFailure)
        assertEquals(listOf("engineer", "operator"), repository.requestedOperationalRoles)

        // Engineer can request only Operator with assign_operators.
        auth.currentUser = user("engineer")
        auth.grants.clear()
        assertTrue(useCase("operator").isFailure)
        auth.grants += "jobs.assign_operators"
        assertTrue(useCase(" OPERATOR ").isSuccess)
        assertTrue(useCase("engineer").isFailure)
        assertTrue(useCase("admin").isFailure)
        assertEquals(
            listOf("engineer", "operator", "operator"),
            repository.requestedOperationalRoles
        )

        // Operator and inactive accounts cannot enumerate operational users.
        auth.currentUser = user("operator").copy(role = UserRole.OPERATOR)
        auth.grants += "jobs.assign_engineer"
        assertTrue(useCase("operator").isFailure)
        auth.currentUser = user("inactive", active = false).copy(role = UserRole.ADMIN)
        assertTrue(useCase("engineer").isFailure)
        assertEquals(3, repository.requestedOperationalRoles.size)
    }

    @Test
    fun sessionUseCaseReflectsAccountSwitchAndLogout() = runBlocking {
        val auth = FakeAuthRepository()
        val getSessionUser = GetSessionUserUseCase(auth)

        auth.currentUser = user("actor-a")
        assertEquals("actor-a", getSessionUser().getOrThrow()?.id)

        auth.currentUser = user("actor-b")
        assertEquals("actor-b", getSessionUser().getOrThrow()?.id)

        auth.currentUser = null
        assertNull(getSessionUser().getOrThrow())
    }

    private fun user(id: String, active: Boolean = true) = User(
        id = id,
        email = "$id@example.test",
        fullName = id,
        role = UserRole.ENGINEER,
        isActive = active,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    )

    private class FakeAuthRepository : AuthRepository {
        var currentUser: User? = null
        val grants = mutableSetOf<String>()

        override suspend fun signIn(email: String, password: String): Result<User> =
            Result.failure(UnsupportedOperationException())

        override suspend fun signOut(): Result<Unit> {
            currentUser = null
            grants.clear()
            return Result.success(Unit)
        }

        override suspend fun getSessionUser(): Result<User?> = Result.success(currentUser)
        override suspend fun refreshSession(force: Boolean): Result<User?> = Result.success(currentUser)
        override suspend fun revalidateSessionForSync(): Result<User?> = Result.success(currentUser)
        override suspend fun getUserPermissions(userId: String): Result<List<UserPermissionGrant>> =
            Result.success(emptyList())

        override suspend fun getJobActionPermissions(userId: String): Result<List<JobActionGrant>> =
            Result.success(grants.map(::JobActionGrant))

        override fun hasJobActionPermission(actionKey: String): Boolean =
            currentUser?.isActive == true && actionKey in grants

        override fun observeAuthState(): Flow<User?> = emptyFlow()
        override fun observePermissionRevision(): Flow<Long> = emptyFlow()
        override fun hasFeature(feature: FeatureKey, access: FeatureAccess): Boolean = false
    }

    private class FakeReservationRepository : ReservationRepository {
        var incomingCalls = 0
        var createCalls = 0
        val requestedOperationalRoles = mutableListOf<String>()

        override suspend fun listOperationalUsers(role: String): Result<List<OperationalUser>> {
            requestedOperationalRoles += role
            return Result.success(emptyList())
        }

        override suspend fun getWorkAssignmentHistory(
            reservationId: String
        ): Result<List<WorkAssignmentEvent>> = Result.success(emptyList())

        override suspend fun getWorkAccess(
            reservationId: String
        ): Result<com.danielitocode.facturador.features.reservations.domain.entities.ReservationWorkAccess> =
            Result.failure(UnsupportedOperationException())

        override suspend fun assignEngineer(reservationId: String, engineerId: String?): Result<Unit> =
            Result.success(Unit)

        override suspend fun setOperator(
            reservationId: String,
            operatorId: String,
            assigned: Boolean
        ): Result<Unit> = Result.success(Unit)

        override suspend fun getIncoming(): Result<List<Reservation>> {
            incomingCalls++
            return Result.success(emptyList())
        }

        override suspend fun getById(id: String): Result<Reservation> =
            Result.failure(UnsupportedOperationException())

        override suspend fun getByTrackingCode(code: String): Result<Reservation> =
            Result.failure(UnsupportedOperationException())

        override suspend fun create(input: CreateReservationInput): Result<SyncWrite<Reservation>> {
            createCalls++
            val reservation = Reservation(
                id = input.id,
                trackingCode = "SOLUX-TEST",
                customerName = input.customerName,
                customerEmail = input.customerEmail,
                customerPhone = input.customerPhone,
                serviceCategory = input.serviceCategory,
                preferredDate = input.preferredDate,
                preferredTimeSlot = input.preferredTimeSlot,
                address = input.address,
                notes = input.notes,
                status = ReservationStatus.PENDING,
                createdAt = "2026-01-01T00:00:00Z",
                updatedAt = "2026-01-01T00:00:00Z"
            )
            return Result.success(SyncWrite(reservation, queued = false))
        }

        override suspend fun updateStatus(
            id: String,
            status: ReservationStatus
        ): Result<SyncWrite<Reservation>> = Result.failure(UnsupportedOperationException())

        override suspend fun updateCriteria(
            id: String,
            notes: String?,
            preferredDate: String?,
            preferredTimeSlot: String?,
            serviceCategory: String?,
            assignedTo: String?
        ): Result<Reservation> = Result.failure(UnsupportedOperationException())

        override suspend fun setMaterials(
            id: String,
            materials: List<ReservationMaterial>
        ): Result<Reservation> = Result.failure(UnsupportedOperationException())

        override suspend fun cancel(id: String, reason: String?): Result<Reservation> =
            Result.failure(UnsupportedOperationException())
    }
}
