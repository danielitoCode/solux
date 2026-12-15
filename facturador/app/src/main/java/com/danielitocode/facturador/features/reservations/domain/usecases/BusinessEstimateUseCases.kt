package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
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
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<BusinessEstimate> =
        runCatching {
            requireWorkReadAccess(getSessionUser, getWorkAccess, reservationId)
            runCatching { repository.refreshFromRemote(reservationId) }
            repository.getByReservation(reservationId)
        }
}

class GetBusinessEstimateSyncStatusUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<BusinessEstimateSyncStatus> =
        runCatching {
            requireWorkReadAccess(getSessionUser, getWorkAccess, reservationId)
            repository.getSyncStatus(reservationId)
        }
}

class ResolveBusinessEstimateConflictUseRemoteUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<Unit> = runCatching {
        requireOperationalMember(getSessionUser, getWorkAccess, reservationId)
        repository.resolveConflictUseRemote(reservationId)
    }
}

class ResolveBusinessEstimateConflictKeepLocalUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<Unit> = runCatching {
        requireOperationalMember(getSessionUser, getWorkAccess, reservationId)
        repository.resolveConflictKeepLocal(reservationId)
    }
}

class ObserveBusinessEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    operator fun invoke(reservationId: String): Flow<BusinessEstimate> = flow {
        requireWorkReadAccess(getSessionUser, getWorkAccess, reservationId)
        emitAll(repository.observeByReservation(reservationId))
    }
}

class SaveBusinessEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val getReservation: GetReservationByIdUseCase
) {
    suspend operator fun invoke(
        reservationId: String,
        estimate: BusinessEstimate
    ): Result<Unit> = runCatching {
        requireForecastEngineer(getSessionUser, getWorkAccess, getReservation, reservationId)
        require(estimate.consumables.all { !it.productId.isNullOrBlank() }) { "Cada material previsto debe vincularse a un producto del catálogo." }
        repository.saveAll(reservationId, estimate)
    }
}

class SaveLaborEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(estimate: LaborEstimate): Result<Unit> = runCatching {
        requireEngineer(getSessionUser, getWorkAccess, estimate.reservationId)
        repository.saveLabor(estimate)
    }
}

class SaveConsumableEstimateUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val getReservation: GetReservationByIdUseCase
) {
    suspend operator fun invoke(estimate: ConsumableEstimate): Result<Unit> = runCatching {
        requireForecastEngineer(getSessionUser, getWorkAccess, getReservation, estimate.reservationId)
        require(!estimate.productId.isNullOrBlank()) { "Cada material previsto debe vincularse a un producto del catálogo." }
        repository.saveConsumable(estimate)
    }
}

class ReplaceGeneratedForecastUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val getReservation: GetReservationByIdUseCase
) {
    suspend operator fun invoke(
        reservationId: String,
        replacement: List<ConsumableEstimate>,
        obsoleteIds: List<String>
    ): Result<Unit> = runCatching {
        requireForecastEngineer(getSessionUser, getWorkAccess, getReservation, reservationId)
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
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val getReservation: GetReservationByIdUseCase
) {
    suspend operator fun invoke(reservationId: String, estimateId: String): Result<Unit> =
        runCatching {
            requireForecastEngineer(getSessionUser, getWorkAccess, getReservation, reservationId)
            repository.removeConsumable(reservationId, estimateId)
        }
}

class SaveCustomerProvidedMaterialUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(material: CustomerProvidedMaterial): Result<Unit> =
        runCatching {
            val user = requireOperationalMember(getSessionUser, getWorkAccess, material.reservationId)
            require(material.recordedBy == user.id) {
                "El autor del aporte debe coincidir con el usuario activo."
            }
            repository.saveCustomerProvidedMaterial(material)
        }
}

class RemoveCustomerProvidedMaterialUseCase(
    private val repository: BusinessEstimateRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String, materialId: String): Result<Unit> =
        runCatching {
            requireOperationalMember(getSessionUser, getWorkAccess, reservationId)
            repository.removeCustomerProvidedMaterial(reservationId, materialId)
        }
}

private suspend fun requireForecastEngineer(
    getSessionUser: GetSessionUserUseCase,
    getWorkAccess: GetReservationWorkAccessUseCase,
    getReservation: GetReservationByIdUseCase,
    reservationId: String
): User {
    val user = getSessionUser().getOrThrow()
        ?: throw IllegalAccessException("Sesión requerida.")
    if (!user.isActive || user.role != UserRole.ENGINEER) {
        throw IllegalAccessException("Solo Ingeniero responsable puede modificar la previsión inicial.")
    }
    val access = getWorkAccess(reservationId).getOrThrow()
    if (!access.canManageLabor(user.id)) {
        throw IllegalAccessException("Solo Ingeniero responsable asignado puede modificar la previsión inicial.")
    }
    val reservation = getReservation(reservationId).getOrThrow()
    if (reservation.status !in setOf(ReservationStatus.PENDING, ReservationStatus.CONFIRMED)) {
        throw IllegalAccessException("La previsión inicial solo puede modificarse en trabajos pending o confirmed.")
    }
    return user
}

private suspend fun requireWorkReadAccess(
    getSessionUser: GetSessionUserUseCase,
    getWorkAccess: GetReservationWorkAccessUseCase,
    reservationId: String
): User {
    val user = getSessionUser().getOrThrow()
        ?: throw IllegalAccessException("Sesión requerida.")
    if (!user.isActive) throw IllegalAccessException("Usuario inactivo.")
    val access = getWorkAccess(reservationId).getOrThrow()
    if (user.role != UserRole.ADMIN && !access.canEditConsumables(user.id)) {
        throw IllegalAccessException("Trabajo no asignado al usuario activo.")
    }
    return user
}

private suspend fun requireOperationalMember(
    getSessionUser: GetSessionUserUseCase,
    getWorkAccess: GetReservationWorkAccessUseCase,
    reservationId: String
): User {
    val user = getSessionUser().getOrThrow()
        ?: throw IllegalAccessException("Sesión requerida.")
    if (!user.isActive || user.role !in setOf(UserRole.ENGINEER, UserRole.OPERATOR)) {
        throw IllegalAccessException("Solo Ingeniero responsable u operador asignado pueden modificar consumibles.")
    }
    val access = getWorkAccess(reservationId).getOrThrow()
    if (!access.canEditConsumables(user.id)) {
        throw IllegalAccessException("Trabajo no asignado al usuario activo.")
    }
    return user
}

private suspend fun requireEngineer(
    getSessionUser: GetSessionUserUseCase,
    getWorkAccess: GetReservationWorkAccessUseCase,
    reservationId: String
): User {
    val user = getSessionUser().getOrThrow()
        ?: throw IllegalAccessException("Sesión requerida.")
    if (!user.isActive || user.role != UserRole.ENGINEER) {
        throw IllegalAccessException("Solo Ingeniero responsable puede modificar mano de obra.")
    }
    val access = getWorkAccess(reservationId).getOrThrow()
    if (!access.canManageLabor(user.id)) {
        throw IllegalAccessException("Solo Ingeniero responsable asignado puede modificar mano de obra.")
    }
    return user
}
