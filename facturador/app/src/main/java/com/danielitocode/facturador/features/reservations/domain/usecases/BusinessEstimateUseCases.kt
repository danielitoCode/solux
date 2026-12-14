package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimate
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateRepository
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateSyncStatus
import kotlinx.coroutines.flow.Flow

class GetBusinessEstimateUseCase(
    private val repository: BusinessEstimateRepository
) {
    suspend operator fun invoke(reservationId: String): Result<BusinessEstimate> =
        runCatching {
            runCatching { repository.refreshFromRemote(reservationId) }
            repository.getByReservation(reservationId)
        }
}

class GetBusinessEstimateSyncStatusUseCase(
    private val repository: BusinessEstimateRepository
) {
    suspend operator fun invoke(reservationId: String): Result<BusinessEstimateSyncStatus> =
        runCatching { repository.getSyncStatus(reservationId) }
}

class ResolveBusinessEstimateConflictUseRemoteUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<Unit> = runCatching {
        requireOperationalMember(getSessionUser)
        repository.resolveConflictUseRemote(reservationId)
    }
}

class ResolveBusinessEstimateConflictKeepLocalUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<Unit> = runCatching {
        requireOperationalMember(getSessionUser)
        repository.resolveConflictKeepLocal(reservationId)
    }
}

class ObserveBusinessEstimateUseCase(
    private val repository: BusinessEstimateRepository
) {
    operator fun invoke(reservationId: String): Flow<BusinessEstimate> =
        repository.observeByReservation(reservationId)
}

class SaveBusinessEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase
) {
    suspend operator fun invoke(
        reservationId: String,
        estimate: BusinessEstimate
    ): Result<Unit> = runCatching {
        requireOperationalMember(getSessionUser)
        repository.saveAll(reservationId, estimate)
    }
}

class SaveLaborEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase
) {
    suspend operator fun invoke(estimate: LaborEstimate): Result<Unit> = runCatching {
        requireEngineer(getSessionUser)
        repository.saveLabor(estimate)
    }
}

class SaveConsumableEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase
) {
    suspend operator fun invoke(estimate: ConsumableEstimate): Result<Unit> = runCatching {
        requireOperationalMember(getSessionUser)
        repository.saveConsumable(estimate)
    }
}

class RemoveConsumableEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase
) {
    suspend operator fun invoke(reservationId: String, estimateId: String): Result<Unit> =
        runCatching {
            requireOperationalMember(getSessionUser)
            repository.removeConsumable(reservationId, estimateId)
        }
}

class SaveCustomerProvidedMaterialUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase
) {
    suspend operator fun invoke(material: CustomerProvidedMaterial): Result<Unit> =
        runCatching {
            val user = requireOperationalMember(getSessionUser)
            require(material.recordedBy == user.id) {
                "El autor del aporte debe coincidir con el usuario activo."
            }
            repository.saveCustomerProvidedMaterial(material)
        }
}

class RemoveCustomerProvidedMaterialUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase
) {
    suspend operator fun invoke(reservationId: String, materialId: String): Result<Unit> =
        runCatching {
            requireOperationalMember(getSessionUser)
            repository.removeCustomerProvidedMaterial(reservationId, materialId)
        }
}

private suspend fun requireOperationalMember(getSessionUser: GetSessionUserUseCase): User {
    val user = getSessionUser().getOrThrow()
        ?: throw IllegalAccessException("Sesión requerida.")
    if (!user.isActive || user.role !in setOf(UserRole.ENGINEER, UserRole.OPERATOR)) {
        throw IllegalAccessException("Solo Ingeniero responsable u operador asignado pueden modificar consumibles.")
    }
    return user
}

private suspend fun requireEngineer(getSessionUser: GetSessionUserUseCase): User {
    val user = getSessionUser().getOrThrow()
        ?: throw IllegalAccessException("Sesión requerida.")
    if (!user.isActive || user.role != UserRole.ENGINEER) {
        throw IllegalAccessException("Solo Ingeniero responsable puede modificar mano de obra.")
    }
    return user
}
