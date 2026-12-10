package com.danielitocode.facturador.features.finance.domain.repository

import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.domain.entities.FinancialSummary
import com.danielitocode.facturador.features.finance.domain.entities.RecordPaymentInput
import java.time.Instant

interface FinanceRepository {
    suspend fun getCustomerCharges(): Result<List<CustomerCharge>>
    suspend fun getChargeById(id: String): Result<CustomerCharge>
    suspend fun getPaymentsForCharge(chargeId: String): Result<List<FinancialOperation>>
    suspend fun recordCustomerPayment(input: RecordPaymentInput): Result<String>

    /**
     * Solo admin. Si el rol no es admin, el RPC lanza forbidden → Result.failure.
     */
    suspend fun getFinancialSummary(
        from: Instant? = null,
        to: Instant? = null
    ): Result<FinancialSummary>
}
