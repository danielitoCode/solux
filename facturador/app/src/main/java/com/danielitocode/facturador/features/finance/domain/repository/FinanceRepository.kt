package com.danielitocode.facturador.features.finance.domain.repository

import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.domain.entities.RecordPaymentInput

interface FinanceRepository {
    suspend fun getCustomerCharges(): Result<List<CustomerCharge>>
    suspend fun getChargeById(id: String): Result<CustomerCharge>
    suspend fun getPaymentsForCharge(chargeId: String): Result<List<FinancialOperation>>
    suspend fun recordCustomerPayment(input: RecordPaymentInput): Result<String>
}
