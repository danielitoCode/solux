package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.CancelJobFinancialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseJobInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationWorkRepository
import com.danielitocode.facturador.infrastructure.sync.SyncWrite
import java.util.UUID

class GetJobCloseoutDataUseCase(
    private val repository: ReservationWorkRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<CloseoutPreview> = runCatching {
        requireWorkReadAccess(getSessionUser, hasJobActionPermission)
        repository.getCloseoutData(reservationId).getOrThrow()
    }
}

class CloseJobUseCase(
    private val repository: ReservationWorkRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(
        reservationId: String,
        laborCharge: Double,
        otherCharge: Double,
        notes: String,
        materialsConfirmed: Boolean,
        exchangeRate: Double,
        exchangeRateAt: String,
        exchangeRateSource: String
    ): Result<SyncWrite<Unit>> = runCatching {
        requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, reservationId, "jobs.close")
        require(materialsConfirmed) { "Debes confirmar consumo real de materiales antes del cierre." }
        require(exchangeRate.isFinite() && exchangeRate > 0.0 && exchangeRateAt.isNotBlank() && exchangeRateSource == "DIRECTORIO_CUBANO") {
            "Tasa USD/CUP de cierre inválida. Actualiza la tasa antes de cerrar."
        }
        require(laborCharge >= 0.0 && otherCharge >= 0.0) {
            "Importes de mano de obra facturada y cargos adicionales deben ser cero o positivos."
        }
        require(laborCharge.isFinite() && otherCharge.isFinite()) { "Importes inválidos" }
        repository.closeJob(
            CloseJobInput(
                reservationId = reservationId,
                laborCharge = laborCharge,
                otherCharge = otherCharge,
                notes = notes.trim(),
                operationKey = UUID.randomUUID().toString(),
                materialsConfirmed = materialsConfirmed,
                exchangeRate = exchangeRate,
                exchangeRateAt = exchangeRateAt,
                exchangeRateSource = exchangeRateSource
            )
        ).getOrThrow()
    }
}

class CancelJobFinancialUseCase(
    private val repository: ReservationWorkRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(
        reservationId: String,
        customerCharge: Double,
        reason: String,
        notes: String
    ): Result<SyncWrite<String>> = runCatching {
        requireAssignedEngineer(getSessionUser, hasJobActionPermission, getWorkAccess, reservationId, "jobs.cancel")
        val trimmedReason = reason.trim()
        require(trimmedReason.isNotEmpty()) { "Indica el motivo de cancelación" }
        require(customerCharge >= 0.0 && customerCharge.isFinite()) {
            "El cargo al cliente debe ser cero o positivo"
        }
        repository.cancelJobFinancial(
            CancelJobFinancialInput(
                reservationId = reservationId,
                customerCharge = customerCharge,
                reason = trimmedReason,
                notes = notes.trim(),
                operationKey = UUID.randomUUID().toString()
            )
        ).getOrThrow()
    }
}
