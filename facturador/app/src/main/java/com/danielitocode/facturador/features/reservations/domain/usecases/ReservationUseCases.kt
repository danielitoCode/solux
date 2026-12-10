package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationRepository

class GetIncomingJobsUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(): Result<List<Reservation>> = repository.getIncoming()
}

class GetReservationByIdUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(id: String): Result<Reservation> = repository.getById(id)
}

class UpdateReservationStatusUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(id: String, status: ReservationStatus): Result<Reservation> =
        repository.updateStatus(id, status)
}

class UpdateJobCriteriaUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(
        id: String,
        notes: String? = null,
        scheduledAt: String? = null,
        serviceType: String? = null,
        assignedTo: String? = null
    ): Result<Reservation> = repository.updateCriteria(id, notes, scheduledAt, serviceType, assignedTo)
}

class SetJobMaterialsUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(id: String, materials: List<ReservationMaterial>): Result<Reservation> =
        repository.setMaterials(id, materials)
}

class CancelJobUseCase(
    private val repository: ReservationRepository
) {
    suspend operator fun invoke(id: String, reason: String? = null): Result<Reservation> =
        repository.cancel(id, reason)
}
