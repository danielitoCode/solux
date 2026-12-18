package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.FeatureAccess
import com.danielitocode.facturador.features.auth.domain.entities.FeatureKey
import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserPermissionGrant
import com.danielitocode.facturador.features.auth.domain.entities.JobActionGrant
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct
import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CancelJobFinancialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseJobInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationWorkAccess
import com.danielitocode.facturador.features.reservations.domain.entities.OperationalUser
import com.danielitocode.facturador.features.reservations.domain.entities.WorkAssignmentEvent
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimate
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateRepository
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateSyncStatus
import com.danielitocode.facturador.features.reservations.domain.repository.CreateReservationInput
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationWorkRepository
import com.danielitocode.facturador.infrastructure.sync.SyncWrite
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
    fun saveBusinessEstimate_allowsAssignedEngineerBeforeWorkStarts() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val access = ReservationWorkAccess(engineerId = "staff-1", activeOperatorIds = emptySet())
        val reservationRepository = FakeReservationRepository(access)
        val useCase = SaveBusinessEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            GetReservationWorkAccessUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            ),
            GetReservationByIdUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            )
        )
        val result = useCase("job-1", BusinessEstimate())
        assertTrue(result.isSuccess)
        assertEquals("job-1", repository.savedReservationId)
    }

    @Test
    fun saveBusinessEstimate_rejectsAssignedOperator() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val access = ReservationWorkAccess(engineerId = "engineer-1", activeOperatorIds = setOf("staff-1"))
        val reservationRepository = FakeReservationRepository(access)
        val useCase = SaveBusinessEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            GetReservationWorkAccessUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            ),
            GetReservationByIdUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            )
        )
        assertTrue(useCase("job-1", BusinessEstimate()).isFailure)
        assertFalse(repository.saveAllCalled)
    }

    @Test
    fun saveBusinessEstimate_rejectsAdminAndUnassignedOperator() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val adminAccess = FakeReservationRepository(
            ReservationWorkAccess(engineerId = "engineer-1", activeOperatorIds = emptySet())
        )
        val operatorAccess = FakeReservationRepository(
            ReservationWorkAccess(engineerId = "engineer-1", activeOperatorIds = emptySet())
        )
        val adminUseCase = SaveBusinessEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ADMIN))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ADMIN))),
            GetReservationWorkAccessUseCase(
                adminAccess,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ADMIN))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ADMIN)))
            ),
            GetReservationByIdUseCase(
                adminAccess,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ADMIN))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ADMIN)))
            )
        )
        val operatorUseCase = SaveBusinessEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            GetReservationWorkAccessUseCase(
                operatorAccess,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            ),
            GetReservationByIdUseCase(
                operatorAccess,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            )
        )
        assertTrue(adminUseCase("job-1", BusinessEstimate()).isFailure)
        assertTrue(operatorUseCase("job-1", BusinessEstimate()).isFailure)
        assertFalse(repository.saveAllCalled)
    }

    @Test
    fun saveConsumableEstimate_rejectsOperatorEvenWhenAssigned() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val access = ReservationWorkAccess(engineerId = "engineer-1", activeOperatorIds = setOf("staff-1"))
        val useCase = SaveConsumableEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            GetReservationWorkAccessUseCase(
                FakeReservationRepository(access),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            ),
            GetReservationByIdUseCase(
                FakeReservationRepository(access),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            )
        )
        assertTrue(useCase(consumableEstimate()).isFailure)
        assertEquals(null, repository.savedConsumable)
    }

    @Test
    fun saveConsumableEstimate_allowsAssignedEngineerBeforeWorkStarts() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val access = ReservationWorkAccess(engineerId = "staff-1", activeOperatorIds = emptySet())
        val useCase = SaveConsumableEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            GetReservationWorkAccessUseCase(
                FakeReservationRepository(access),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            ),
            GetReservationByIdUseCase(
                FakeReservationRepository(access),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            )
        )
        assertTrue(useCase(consumableEstimate()).isSuccess)
        assertEquals("c-1", repository.savedConsumable?.id)
    }

    @Test
    fun observeEstimate_allowsAssignedOperatorToReadInProgressForecast() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val reservationRepository = FakeReservationRepository(
            ReservationWorkAccess(engineerId = "engineer-1", activeOperatorIds = setOf("staff-1")),
            ReservationStatus.IN_PROGRESS
        )
        val useCase = ObserveBusinessEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            GetReservationWorkAccessUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            )
        )
        useCase("job-1").collect { }
    }

    @Test
    fun replaceGeneratedForecast_rejectsAssignedOperator() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val access = ReservationWorkAccess(engineerId = "engineer-1", activeOperatorIds = setOf("staff-1"))
        val useCase = ReplaceGeneratedForecastUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            GetReservationWorkAccessUseCase(
                FakeReservationRepository(access),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            ),
            GetReservationByIdUseCase(
                FakeReservationRepository(access),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            )
        )
        assertTrue(useCase("job-1", listOf(consumableEstimate()), emptyList()).isFailure)
        assertEquals(null, repository.savedConsumable)
    }

    @Test
    fun replaceGeneratedForecast_allowsAssignedEngineerOnConfirmedWork() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val reservationRepository = FakeReservationRepository(
            ReservationWorkAccess(engineerId = "staff-1", activeOperatorIds = emptySet()),
            ReservationStatus.CONFIRMED
        )
        val useCase = ReplaceGeneratedForecastUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            GetReservationWorkAccessUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            ),
            GetReservationByIdUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            )
        )
        assertTrue(useCase("job-1", listOf(consumableEstimate()), emptyList()).isSuccess)
    }

    @Test
    fun replaceGeneratedForecast_rejectsInProgressWork() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val reservationRepository = FakeReservationRepository(
            ReservationWorkAccess(engineerId = "staff-1", activeOperatorIds = emptySet()),
            ReservationStatus.IN_PROGRESS
        )
        val useCase = ReplaceGeneratedForecastUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            GetReservationWorkAccessUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            ),
            GetReservationByIdUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            )
        )
        assertTrue(useCase("job-1", listOf(consumableEstimate()), emptyList()).isFailure)
        assertEquals(null, repository.savedConsumable)
    }

    @Test
    fun replaceGeneratedForecast_rejectsAdminEvenWhenWorkAssigned() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val access = FakeReservationRepository(
            ReservationWorkAccess(engineerId = "engineer-1", activeOperatorIds = emptySet())
        )
        val useCase = ReplaceGeneratedForecastUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ADMIN))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ADMIN))),
            GetReservationWorkAccessUseCase(
                access,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ADMIN))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ADMIN)))
            ),
            GetReservationByIdUseCase(
                access,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ADMIN))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ADMIN)))
            )
        )
        assertTrue(useCase("job-1", listOf(consumableEstimate()), emptyList()).isFailure)
        assertEquals(null, repository.savedConsumable)
    }

    @Test
    fun replaceGeneratedForecast_allowsAssignedEngineer() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val access = ReservationWorkAccess(engineerId = "staff-1", activeOperatorIds = emptySet())
        val useCase = ReplaceGeneratedForecastUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            GetReservationWorkAccessUseCase(
                FakeReservationRepository(access),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            ),
            GetReservationByIdUseCase(
                FakeReservationRepository(access),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            )
        )
        assertTrue(useCase("job-1", listOf(consumableEstimate()), emptyList()).isSuccess)
        assertEquals("c-1", repository.savedConsumable?.id)
    }

    @Test
    fun saveConsumableEstimate_rejectsEngineerAfterWorkStarts() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val access = ReservationWorkAccess(engineerId = "staff-1", activeOperatorIds = emptySet())
        val reservationRepository = FakeReservationRepository(access, ReservationStatus.IN_PROGRESS)
        val useCase = SaveConsumableEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            GetReservationWorkAccessUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            ),
            GetReservationByIdUseCase(
                reservationRepository,
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            )
        )
        assertTrue(useCase(consumableEstimate()).isFailure)
        assertEquals(null, repository.savedConsumable)
    }

    @Test
    fun saveLaborEstimate_requiresAssignedEngineer() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val engineerUseCase = SaveLaborEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            GetReservationWorkAccessUseCase(
                FakeReservationRepository(
                ReservationWorkAccess(engineerId = "staff-1", activeOperatorIds = emptySet())
            ),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            )
        )
        val operatorUseCase = SaveLaborEstimateUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            GetReservationWorkAccessUseCase(
                FakeReservationRepository(
                ReservationWorkAccess(engineerId = "engineer-1", activeOperatorIds = setOf("staff-1"))
            ),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            )
        )

        val estimate = laborEstimate()
        assertTrue(engineerUseCase(estimate).isSuccess)
        assertTrue(operatorUseCase(estimate).isFailure)
    }

    @Test
    fun resolveConflictUseRemote_allowsAssignedEngineer() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val useCase = ResolveBusinessEstimateConflictUseRemoteUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
            GetReservationWorkAccessUseCase(
                FakeReservationRepository(
                ReservationWorkAccess(engineerId = "staff-1", activeOperatorIds = emptySet())
            ),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.ENGINEER))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.ENGINEER)))
            )
        )

        val result = useCase("job-1")

        assertTrue(result.isSuccess)
        assertTrue(repository.resolveRemoteCalled)
    }

    @Test
    fun resolveConflictKeepLocal_rejectsUnassignedOperator() = runBlocking {
        val repository = FakeBusinessEstimateRepository()
        val useCase = ResolveBusinessEstimateConflictKeepLocalUseCase(
            repository,
            GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
            GetReservationWorkAccessUseCase(
                FakeReservationRepository(
                ReservationWorkAccess(engineerId = "engineer-1", activeOperatorIds = emptySet())
            ),
                GetSessionUserUseCase(FakeAuthRepository(user(UserRole.OPERATOR))),
                HasJobActionPermissionUseCase(FakeAuthRepository(user(UserRole.OPERATOR)))
            )
        )

        val result = useCase("job-1")

        assertTrue(result.isFailure)
        assertFalse(repository.keepLocalCalled)
    }


    private fun consumableEstimate() = ConsumableEstimate(
        id = "c-1",
        reservationId = "job-1",
        productId = "product-1",
        description = "Cable",
        quantity = BigDecimal.ONE,
        unit = "m",
        estimatedUnitCost = BigDecimal("2.50")
    )

    private fun laborEstimate() = LaborEstimate(
        id = "labor-1",
        reservationId = "job-1",
        panelCount = 0,
        panelInstallationAmount = BigDecimal.ZERO,
        baseInstallationAmount = BigDecimal.ZERO,
        roofAdjustmentPercent = BigDecimal.ZERO,
        roofAdjustmentAmount = BigDecimal.ZERO,
        backupInstallationPowerKw = null,
        backupInstallationAmount = BigDecimal.ZERO,
        groundingAmount = BigDecimal.ZERO,
        calculatedCost = BigDecimal.ZERO,
        originalAmount = BigDecimal.ZERO,
        discountAmount = BigDecimal.ZERO,
        finalAmount = BigDecimal.ZERO,
        policyVersion = "v1",
        createdBy = "staff-1"
    )

    private fun user(role: UserRole, active: Boolean = true) = User(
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
        override suspend fun revalidateSessionForSync(): Result<User?> = Result.success(currentUser)
        override suspend fun getUserPermissions(userId: String) = Result.success(emptyList<UserPermissionGrant>())
        override suspend fun getJobActionPermissions(userId: String) = Result.success(emptyList<JobActionGrant>())
        override fun hasJobActionPermission(actionKey: String) = true
        override fun observeAuthState(): Flow<User?> = emptyFlow()
        override fun observePermissionRevision(): Flow<Long> = emptyFlow()
        override fun hasFeature(feature: FeatureKey, access: FeatureAccess) = false
    }

    private class FakeReservationRepository(
        private val workAccess: ReservationWorkAccess,
        private val reservationStatus: ReservationStatus = ReservationStatus.PENDING
    ) : ReservationRepository {
        override suspend fun getWorkAccess(reservationId: String) = Result.success(workAccess)
        override suspend fun listOperationalUsers(role: String) = Result.success(emptyList<OperationalUser>())
        override suspend fun getWorkAssignmentHistory(reservationId: String) = Result.success(emptyList<WorkAssignmentEvent>())
        override suspend fun assignEngineer(reservationId: String, engineerId: String?) = Result.success(Unit)
        override suspend fun setOperator(reservationId: String, operatorId: String, assigned: Boolean) = Result.success(Unit)
        override suspend fun getIncoming(): Result<List<Reservation>> = error("unused")
        override suspend fun getById(id: String): Result<Reservation> = Result.success(
            Reservation(
                id = id,
                trackingCode = "",
                customerName = "",
                customerEmail = "",
                customerPhone = "",
                serviceCategory = "",
                preferredDate = "",
                preferredTimeSlot = "",
                address = "",
                status = reservationStatus,
                createdAt = "",
                updatedAt = ""
            )
        )
        override suspend fun getByTrackingCode(code: String): Result<Reservation> = error("unused")
        override suspend fun create(input: CreateReservationInput): Result<SyncWrite<Reservation>> = error("unused")
        override suspend fun updateStatus(id: String, status: ReservationStatus): Result<SyncWrite<Reservation>> = error("unused")
        override suspend fun updateCriteria(
            id: String,
            notes: String?,
            preferredDate: String?,
            preferredTimeSlot: String?,
            serviceCategory: String?,
            assignedTo: String?
        ): Result<Reservation> = error("unused")
        override suspend fun setMaterials(id: String, materials: List<ReservationMaterial>): Result<Reservation> = error("unused")
        override suspend fun cancel(id: String, reason: String?): Result<Reservation> = error("unused")
    }

    private class FakeReservationWorkRepository : ReservationWorkRepository {
        override suspend fun getMaterialsProducts() = Result.success(
            listOf(ConsumableProduct(
                id = "product-1",
                name = "Cable",
                unit = "m",
                defaultCost = 2.5
            ))
        )
        override suspend fun getReservationMaterials(reservationId: String) =
            Result.success(emptyList<ReservationMaterialLine>())
        override suspend fun addMaterial(input: AddMaterialInput) =
            Result.failure<SyncWrite<Unit>>(UnsupportedOperationException())
        override suspend fun removeMaterial(id: String) = Result.failure<Unit>(UnsupportedOperationException())
        override suspend fun getCloseoutData(reservationId: String) =
            Result.failure<CloseoutPreview>(UnsupportedOperationException())
        override suspend fun closeJob(input: CloseJobInput) =
            Result.failure<SyncWrite<Unit>>(UnsupportedOperationException())
        override suspend fun cancelJobFinancial(input: CancelJobFinancialInput) =
            Result.failure<SyncWrite<String>>(UnsupportedOperationException())
    }

    private class FakeBusinessEstimateRepository : BusinessEstimateRepository {
        var saveAllCalled = false
        var savedReservationId: String? = null
        var resolveRemoteCalled = false
        var keepLocalCalled = false
        var estimate = BusinessEstimate()
        var savedConsumable: ConsumableEstimate? = null

        override suspend fun getByReservation(reservationId: String) = estimate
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
        override suspend fun saveConsumable(estimate: ConsumableEstimate) { savedConsumable = estimate }
        override suspend fun replaceGeneratedForecast(
            reservationId: String,
            replacement: List<ConsumableEstimate>,
            obsoleteIds: List<String>
        ) { savedConsumable = replacement.firstOrNull() }
        override suspend fun removeConsumable(reservationId: String, estimateId: String) = Unit
        override suspend fun saveCustomerProvidedMaterial(material: CustomerProvidedMaterial) = Unit
        override suspend fun removeCustomerProvidedMaterial(reservationId: String, materialId: String) = Unit
        override suspend fun saveAll(reservationId: String, estimate: BusinessEstimate) {
            saveAllCalled = true
            savedReservationId = reservationId
        }
    }
}
