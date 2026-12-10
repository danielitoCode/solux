package com.danielitocode.facturador.features.finance.data.repository

import com.danielitocode.facturador.features.finance.data.datasource.remote.FinanceRemoteDataSource
import com.danielitocode.facturador.features.finance.data.mapper.toDomain
import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.domain.entities.RecordPaymentInput
import com.danielitocode.facturador.features.finance.domain.repository.FinanceRepository

class FinanceRepositoryImpl(
    private val remote: FinanceRemoteDataSource
) : FinanceRepository {

    override suspend fun getCustomerCharges(): Result<List<CustomerCharge>> = runCatching {
        val charges = remote.listCustomerCharges()
        val reservationIds = charges.mapNotNull { it.reservationId }.distinct()
        val briefs = remote.getReservationsBrief(reservationIds).associateBy { it.id }

        charges.map { dto ->
            val paid = remote.listPaymentsForCharge(dto.id).sumOf { it.amount }
            val brief = dto.reservationId?.let { briefs[it] }
            CustomerCharge(
                operation = dto.toDomain(),
                paidAmount = paid,
                trackingCode = brief?.trackingCode,
                customerName = brief?.customerName
            )
        }
    }

    override suspend fun getChargeById(id: String): Result<CustomerCharge> = runCatching {
        val dto = remote.getOperation(id) ?: error("Cargo no encontrado")
        val paid = remote.listPaymentsForCharge(id).sumOf { it.amount }
        val brief = dto.reservationId?.let { rid ->
            remote.getReservationsBrief(listOf(rid)).firstOrNull()
        }
        CustomerCharge(
            operation = dto.toDomain(),
            paidAmount = paid,
            trackingCode = brief?.trackingCode,
            customerName = brief?.customerName
        )
    }

    override suspend fun getPaymentsForCharge(chargeId: String): Result<List<FinancialOperation>> =
        runCatching {
            remote.listPaymentsForCharge(chargeId).map { it.toDomain() }
        }

    override suspend fun recordCustomerPayment(input: RecordPaymentInput): Result<String> =
        runCatching { remote.recordCustomerPayment(input) }
}
