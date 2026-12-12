package com.danielitocode.facturador.features.finance.data.repository

import com.danielitocode.facturador.features.finance.data.datasource.remote.FinanceRemoteDataSource
import com.danielitocode.facturador.features.finance.data.mapper.toDomain
import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.domain.entities.FinancialSummary
import com.danielitocode.facturador.features.finance.domain.entities.RecordPaymentInput
import com.danielitocode.facturador.features.finance.domain.repository.FinanceRepository
import com.danielitocode.facturador.infrastructure.sync.MutationTypes
import com.danielitocode.facturador.infrastructure.sync.MutationQueue
import com.danielitocode.facturador.infrastructure.sync.QueueResult
import com.danielitocode.facturador.infrastructure.sync.SyncWrite
import java.time.Instant
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class FinanceRepositoryImpl(
    private val remote: FinanceRemoteDataSource,
    private val mutationQueue: MutationQueue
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

    override suspend fun recordCustomerPayment(
        input: RecordPaymentInput
    ): Result<SyncWrite<String>> {
        val payload = buildJsonObject {
            put("operationKey", input.operationKey)
            put("chargeOperationId", input.chargeOperationId)
            put("amount", input.amount)
            put("description", input.description)
            put("documentReference", input.documentReference.orEmpty())
        }
        return mutationQueue.enqueueOrExecute(
            type = MutationTypes.RECORD_CUSTOMER_PAYMENT,
            payload = payload,
            idempotencyKey = input.operationKey
        ).map { result ->
            SyncWrite(input.operationKey, queued = result is QueueResult.Queued)
        }
    }

    override suspend fun getFinancialSummary(
        from: Instant?,
        to: Instant?
    ): Result<FinancialSummary> = runCatching {
        remote.getFinancialSummary(from, to).toDomain()
    }
}
