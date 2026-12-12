package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.reservations.domain.entities.CancelJobFinancialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseJobInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationWorkRepository
import com.danielitocode.facturador.infrastructure.sync.SyncWrite
import java.util.UUID

class GetJobCloseoutDataUseCase(
    private val repository: ReservationWorkRepository
) {
    suspend operator fun invoke(reservationId: String): Result<CloseoutPreview> =
        repository.getCloseoutData(reservationId)
}

class CloseJobUseCase(
    private val repository: ReservationWorkRepository
) {
    suspend operator fun invoke(
        reservationId: String,
        laborCharge: Double,
        otherCharge: Double,
        notes: String
    ): Result<SyncWrite<Unit>> {
        if (laborCharge < 0.0 || otherCharge < 0.0) {
            return Result.failure(
                IllegalArgumentException(
                    "Importes de mano de obra facturada y cargos adicionales deben ser cero o positivos."
                )
            )
        }
        if (!laborCharge.isFinite() || !otherCharge.isFinite()) {
            return Result.failure(IllegalArgumentException("Importes inválidos"))
        }
        return repository.closeJob(
            CloseJobInput(
                reservationId = reservationId,
                laborCharge = laborCharge,
                otherCharge = otherCharge,
                notes = notes.trim(),
                operationKey = UUID.randomUUID().toString()
            )
        )
    }
}

class CancelJobFinancialUseCase(
    private val repository: ReservationWorkRepository
) {
    suspend operator fun invoke(
        reservationId: String,
        customerCharge: Double,
        reason: String,
        notes: String
    ): Result<SyncWrite<String>> {
        val trimmedReason = reason.trim()
        if (trimmedReason.isEmpty()) {
            return Result.failure(IllegalArgumentException("Indica el motivo de cancelación"))
        }
        if (customerCharge < 0.0 || !customerCharge.isFinite()) {
            return Result.failure(
                IllegalArgumentException("El cargo al cliente debe ser cero o positivo")
            )
        }
        return repository.cancelJobFinancial(
            CancelJobFinancialInput(
                reservationId = reservationId,
                customerCharge = customerCharge,
                reason = trimmedReason,
                notes = notes.trim(),
                operationKey = UUID.randomUUID().toString()
            )
        )
    }
}
