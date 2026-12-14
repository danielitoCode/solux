package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.reservations.domain.entities.OperationalUser
import com.danielitocode.facturador.features.reservations.domain.entities.WorkAssignmentEvent
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository

class ListOperationalUsersUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(role: String): Result<List<OperationalUser>> =
        repository.listOperationalUsers(role)
}

class GetWorkAssignmentHistoryUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(reservationId: String): Result<List<WorkAssignmentEvent>> =
        repository.getWorkAssignmentHistory(reservationId)
}

class AssignEngineerUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(reservationId: String, engineerId: String?): Result<Unit> =
        repository.assignEngineer(reservationId, engineerId)
}

class SetWorkOperatorUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(
        reservationId: String,
        operatorId: String,
        assigned: Boolean
    ): Result<Unit> = repository.setOperator(reservationId, operatorId, assigned)
}


class GetReservationWorkAccessUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(reservationId: String) = repository.getWorkAccess(reservationId)
}
