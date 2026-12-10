package com.danielitocode.facturador.features.finance.domain.usecases

import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.domain.entities.FinancialSummary
import com.danielitocode.facturador.features.finance.domain.entities.RecordPaymentInput
import com.danielitocode.facturador.features.finance.domain.repository.FinanceRepository
import java.util.UUID

class GetCustomerChargesUseCase(
    private val repository: FinanceRepository
) {
    suspend operator fun invoke(): Result<List<CustomerCharge>> = repository.getCustomerCharges()
}

class GetCustomerChargeUseCase(
    private val repository: FinanceRepository
) {
    suspend operator fun invoke(id: String): Result<CustomerCharge> = repository.getChargeById(id)
}

class GetChargePaymentsUseCase(
    private val repository: FinanceRepository
) {
    suspend operator fun invoke(chargeId: String): Result<List<FinancialOperation>> =
        repository.getPaymentsForCharge(chargeId)
}

class RecordCustomerPaymentUseCase(
    private val repository: FinanceRepository
) {
    suspend operator fun invoke(
        chargeOperationId: String,
        amount: Double,
        description: String = "Cobro de cliente",
        documentReference: String? = null
    ): Result<String> {
        if (amount <= 0.0 || !amount.isFinite()) {
            return Result.failure(IllegalArgumentException("El monto del cobro debe ser mayor que 0"))
        }
        return repository.recordCustomerPayment(
            RecordPaymentInput(
                chargeOperationId = chargeOperationId,
                amount = amount,
                description = description.trim().ifBlank { "Cobro de cliente" },
                documentReference = documentReference?.trim()?.ifBlank { null },
                operationKey = UUID.randomUUID().toString()
            )
        )
    }
}

/**
 * Resumen del período (default: mes en curso).
 * Si no es admin, devuelve Result.success(null) para no romper la UI de sales/support.
 */
class GetFinancialSummaryUseCase(
    private val repository: FinanceRepository
) {
    suspend operator fun invoke(): Result<FinancialSummary?> {
        return repository.getFinancialSummary().fold(
            onSuccess = { Result.success(it) },
            onFailure = { error ->
                val msg = error.message.orEmpty().lowercase()
                if (msg.contains("forbidden") || msg.contains("42501")) {
                    Result.success(null)
                } else {
                    Result.failure(error)
                }
            }
        )
    }
}
