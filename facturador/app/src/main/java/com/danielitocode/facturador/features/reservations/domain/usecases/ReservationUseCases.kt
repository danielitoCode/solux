package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.repository.CreateReservationInput
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository
import com.danielitocode.facturador.infrastructure.sync.SyncWrite

class GetIncomingJobsUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(): Result<List<Reservation>> = runCatching {
        requireWorkReadAccess(getSessionUser, hasJobActionPermission)
        repository.getIncoming().getOrThrow()
    }
}

class GetReservationByIdUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(id: String): Result<Reservation> = runCatching {
        requireWorkReadAccess(getSessionUser, hasJobActionPermission)
        repository.getById(id).getOrThrow()
    }
}

class CreateReservationUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(input: CreateReservationInput): Result<SyncWrite<Reservation>> {
        val user = getSessionUser().getOrNull()
        val allowedRole = user?.isActive == true &&
            user.role in setOf(UserRole.ADMIN, UserRole.ENGINEER)
        if (!allowedRole || !hasJobActionPermission("jobs.create")) {
            return Result.failure(IllegalAccessException("Permiso jobs.create requerido para crear trabajos."))
        }
        return repository.create(input)
    }
}

class UpdateReservationStatusUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(
        id: String,
        status: ReservationStatus
    ): Result<SyncWrite<Reservation>> = runCatching {
        requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, id, "jobs.status.write")
        repository.updateStatus(id, status).getOrThrow()
    }
}

class UpdateJobCriteriaUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(
        id: String,
        notes: String? = null,
        preferredDate: String? = null,
        preferredTimeSlot: String? = null,
        serviceCategory: String? = null,
        assignedTo: String? = null
    ): Result<Reservation> = runCatching {
        requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, id, "jobs.status.write")
        require(assignedTo == null) { "La asignación de Ingeniero debe realizarse mediante AssignEngineerUseCase." }
        repository.updateCriteria(
            id = id,
            notes = notes,
            preferredDate = preferredDate,
            preferredTimeSlot = preferredTimeSlot,
            serviceCategory = serviceCategory,
            assignedTo = assignedTo
        ).getOrThrow()
    }
}

class SetJobMaterialsUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(id: String, materials: List<ReservationMaterial>): Result<Reservation> =
        runCatching {
            requireConsumableEditor(getSessionUser, hasJobActionPermission, getWorkAccess, id)
            repository.setMaterials(id, materials).getOrThrow()
        }
}

class CancelJobUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(id: String, reason: String? = null): Result<Reservation> = runCatching {
        requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, id, "jobs.cancel")
        repository.cancel(id, reason).getOrThrow()
    }
}
