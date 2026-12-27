package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationWorkAccessUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimate
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateRepository
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateSyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

class GetBusinessEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<BusinessEstimate> =
        runCatching {
            requireWorkReadAccess(getSessionUser, hasJobActionPermission)
            runCatching { repository.refreshFromRemote(reservationId) }
            repository.getByReservation(reservationId)
        }
}

class GetBusinessEstimateSyncStatusUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<BusinessEstimateSyncStatus> =
        runCatching {
            requireWorkReadAccess(getSessionUser, hasJobActionPermission)
            repository.getSyncStatus(reservationId)
        }
}

class ResolveBusinessEstimateConflictUseRemoteUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<Unit> = runCatching {
        requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, reservationId, "jobs.forecast.write")
        if (!hasJobActionPermission("jobs.budget.write")) throw IllegalAccessException("Permiso jobs.budget.write requerido.")
        repository.resolveConflictUseRemote(reservationId)
    }
}

class ResolveBusinessEstimateConflictKeepLocalUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<Unit> = runCatching {
        requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, reservationId, "jobs.forecast.write")
        if (!hasJobActionPermission("jobs.budget.write")) throw IllegalAccessException("Permiso jobs.budget.write requerido.")
        repository.resolveConflictKeepLocal(reservationId)
    }
}

class ObserveBusinessEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    operator fun invoke(reservationId: String): Flow<BusinessEstimate> = flow {
        requireWorkReadAccess(getSessionUser, hasJobActionPermission)
        emitAll(repository.observeByReservation(reservationId))
    }
}

class SaveBusinessEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val getReservation: GetReservationByIdUseCase
) {
    suspend operator fun invoke(
        reservationId: String,
        estimate: BusinessEstimate
    ): Result<Unit> = runCatching {
        requireForecastEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, getReservation, reservationId)
        require(estimate.consumables.all { !it.productId.isNullOrBlank() }) { "Cada material previsto debe vincularse a un producto del catálogo." }
        repository.saveAll(reservationId, estimate)
    }
}

class SaveLaborEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(estimate: LaborEstimate): Result<Unit> = runCatching {
        requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, estimate.reservationId, "jobs.labor.write")
        if (!hasJobActionPermission("jobs.budget.write")) throw IllegalAccessException("Permiso jobs.budget.write requerido.")
        repository.saveLabor(estimate)
    }
}

class SaveConsumableEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val getReservation: GetReservationByIdUseCase
) {
    suspend operator fun invoke(estimate: ConsumableEstimate): Result<Unit> = runCatching {
        requireForecastEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, getReservation, estimate.reservationId)
        require(!estimate.productId.isNullOrBlank()) { "Cada material previsto debe vincularse a un producto del catálogo." }
        repository.saveConsumable(estimate)
    }
}

class ReplaceGeneratedForecastUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val getReservation: GetReservationByIdUseCase
) {
    suspend operator fun invoke(
        reservationId: String,
        replacement: List<ConsumableEstimate>,
        obsoleteIds: List<String>
    ): Result<Unit> = runCatching {
        requireForecastEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, getReservation, reservationId)
        require(replacement.isNotEmpty()) { "Calcula una previsión antes de guardar." }
        require(replacement.all { it.reservationId == reservationId && !it.productId.isNullOrBlank() }) {
            "Cada material previsto debe pertenecer al trabajo y vincularse al catálogo."
        }
        repository.replaceGeneratedForecast(reservationId, replacement, obsoleteIds)
    }
}

class RemoveConsumableEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val getReservation: GetReservationByIdUseCase
) {
    suspend operator fun invoke(reservationId: String, estimateId: String): Result<Unit> =
        runCatching {
            requireForecastEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, getReservation, reservationId)
            repository.removeConsumable(reservationId, estimateId)
        }
}

class SaveCustomerProvidedMaterialUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(material: CustomerProvidedMaterial): Result<Unit> =
        runCatching {
            val user = requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, material.reservationId, "jobs.forecast.write")
            if (!hasJobActionPermission("jobs.budget.write")) throw IllegalAccessException("Permiso jobs.budget.write requerido.")
            require(material.recordedBy == user.id) {
                "El autor del aporte debe coincidir con el usuario activo."
            }
            repository.saveCustomerProvidedMaterial(material)
        }
}

class RemoveCustomerProvidedMaterialUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String, materialId: String): Result<Unit> =
        runCatching {
            requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, reservationId, "jobs.forecast.write")
            if (!hasJobActionPermission("jobs.budget.write")) throw IllegalAccessException("Permiso jobs.budget.write requerido.")
            repository.removeCustomerProvidedMaterial(reservationId, materialId)
        }
}

private suspend fun requireForecastEngineer(
    getSessionUser: GetSessionUserUseCase,
    hasJobActionPermission: HasJobActionPermissionUseCase,
    getWorkAccess: GetReservationWorkAccessUseCase,
    getReservation: GetReservationByIdUseCase,
    reservationId: String
) {
    requireAssignedEngineer(
        getSessionUser,
        hasJobActionPermission,
        getWorkAccess,
        reservationId,
        "jobs.forecast.write"
    )
    if (!hasJobActionPermission("jobs.budget.write")) {
        throw IllegalAccessException("Permiso jobs.budget.write requerido.")
    }
    val reservation = getReservation(reservationId).getOrThrow()
    if (reservation.status !in setOf(ReservationStatus.PENDING, ReservationStatus.CONFIRMED)) {
        throw IllegalAccessException("La previsión inicial solo puede modificarse en trabajos pending o confirmed.")
    }
}
