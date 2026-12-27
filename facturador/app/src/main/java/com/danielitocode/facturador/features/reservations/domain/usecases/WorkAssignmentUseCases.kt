package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.OperationalUser
import com.danielitocode.facturador.features.reservations.domain.entities.WorkAssignmentEvent
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository

class ListOperationalUsersUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(role: String): Result<List<OperationalUser>> = runCatching {
        val user = requireActiveUser(getSessionUser)
        val requestedRole = role.trim().lowercase()
        val allowed = when (user.role) {
            UserRole.ADMIN -> requestedRole in setOf("engineer", "operator") &&
                hasJobActionPermission("jobs.assign_engineer")
            UserRole.ENGINEER -> requestedRole == "operator" &&
                hasJobActionPermission("jobs.assign_operators")
            else -> false
        }
        if (!allowed) throw IllegalAccessException("Rol solicitado no permitido para el usuario activo.")
        repository.listOperationalUsers(requestedRole).getOrThrow()
    }
}

class GetWorkAssignmentHistoryUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<List<WorkAssignmentEvent>> = runCatching {
        requireWorkReadAccess(getSessionUser, hasJobActionPermission)
        repository.getWorkAssignmentHistory(reservationId).getOrThrow()
    }
}

class AssignEngineerUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(reservationId: String, engineerId: String?): Result<Unit> = runCatching {
        requireAdminAction(getSessionUser, hasJobActionPermission, "jobs.assign_engineer")
        repository.assignEngineer(reservationId, engineerId).getOrThrow()
    }
}

class SetWorkOperatorUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(
        reservationId: String,
        operatorId: String,
        assigned: Boolean
    ): Result<Unit> = runCatching {
        requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, reservationId, "jobs.assign_operators")
        repository.setOperator(reservationId, operatorId, assigned).getOrThrow()
    }
}


class GetReservationWorkAccessUseCase(
    private val repository: ReservationRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(reservationId: String) = runCatching {
        requireWorkReadAccess(getSessionUser, hasJobActionPermission)
        repository.getWorkAccess(reservationId).getOrThrow()
    }
}
