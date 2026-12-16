package com.danielitocode.facturador.features.finance.data.repository

import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository
import com.danielitocode.facturador.infrastructure.cache.UserScopedCacheCleaner
import com.danielitocode.facturador.features.finance.data.datasource.remote.FinanceRemoteDataSource
import com.danielitocode.facturador.features.finance.data.mapper.toCacheEntity
import com.danielitocode.facturador.features.finance.data.mapper.toDomain
import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperationStatus
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperationType
import com.danielitocode.facturador.features.finance.domain.entities.FinancialSummary
import com.danielitocode.facturador.features.finance.domain.entities.RecordPaymentInput
import com.danielitocode.facturador.features.finance.domain.repository.FinanceRepository
import com.danielitocode.facturador.infrastructure.cache.FinanceCacheDao
import com.danielitocode.facturador.infrastructure.network.NetworkMonitor
import com.danielitocode.facturador.infrastructure.sync.MutationTypes
import com.danielitocode.facturador.infrastructure.sync.MutationQueue
import com.danielitocode.facturador.infrastructure.sync.QueueResult
import com.danielitocode.facturador.infrastructure.sync.SyncWrite
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class FinanceRepositoryImpl(
    private val remote: FinanceRemoteDataSource,
    private val mutationQueue: MutationQueue,
    private val cache: FinanceCacheDao,
    private val networkMonitor: NetworkMonitor,
    private val authRepository: AuthRepository,
    private val cacheCleaner: UserScopedCacheCleaner
) : FinanceRepository {

    override suspend fun getCustomerCharges(): Result<List<CustomerCharge>> = runCatching {
        requireCacheOwner()
        if (networkMonitor.isOnline()) {
            try {
                val list = fetchChargesFromRemote()
                cache.replaceCharges(list.map { it.toCacheEntity() })
                list
            } catch (_: Exception) {
                cache.listCharges().map { it.toDomain() }
                    .ifEmpty { throw IllegalStateException("Sin cargos en caché") }
            }
        } else {
            cache.listCharges().map { it.toDomain() }
                .ifEmpty { error("Sin conexión y sin cargos en caché") }
        }
    }

    override suspend fun getChargeById(id: String): Result<CustomerCharge> = runCatching {
        requireCacheOwner()
        if (networkMonitor.isOnline()) {
            try {
                val charge = fetchChargeFromRemote(id)
                cache.upsertCharge(charge.toCacheEntity())
                charge
            } catch (e: Exception) {
                cache.getCharge(id)?.toDomain() ?: throw e
            }
        } else {
            cache.getCharge(id)?.toDomain()
                ?: error("Sin conexión y el cargo no está en caché")
        }
    }

    override suspend fun getPaymentsForCharge(chargeId: String): Result<List<FinancialOperation>> =
        runCatching {
            requireCacheOwner()
            if (networkMonitor.isOnline()) {
                try {
                    val payments = remote.listPaymentsForCharge(chargeId).map { it.toDomain() }
                    cache.replacePayments(chargeId, payments.map { it.toCacheEntity() })
                    // Incluye pendientes locales
                    cache.listPayments(chargeId).map { it.toDomain() }
                } catch (_: Exception) {
                    cache.listPayments(chargeId).map { it.toDomain() }
                }
            } else {
                cache.listPayments(chargeId).map { it.toDomain() }
            }
        }

    override suspend fun recordCustomerPayment(
        input: RecordPaymentInput
    ): Result<SyncWrite<String>> {
        try { requireCacheOwner() } catch (error: Throwable) { return Result.failure(error) }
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
            when (result) {
                is QueueResult.Executed -> {
                    if (networkMonitor.isOnline()) {
                        runCatching {
                            val charge = fetchChargeFromRemote(input.chargeOperationId)
                            cache.upsertCharge(charge.toCacheEntity())
                            val payments = remote.listPaymentsForCharge(input.chargeOperationId)
                                .map { it.toDomain() }
                            cache.replacePayments(
                                input.chargeOperationId,
                                payments.map { it.toCacheEntity() }
                            )
                        }
                    }
                    SyncWrite(input.operationKey, queued = false)
                }
                is QueueResult.Queued -> {
                    // Optimista: suma al paidAmount y añade línea local de pago
                    val existing = cache.getCharge(input.chargeOperationId)
                    if (existing != null) {
                        cache.upsertCharge(
                            existing.copy(paidAmount = existing.paidAmount + input.amount)
                        )
                    }
                    val localPayment = FinancialOperation(
                        id = "local_pay_${UUID.randomUUID()}",
                        operationKey = input.operationKey,
                        operationType = FinancialOperationType.CUSTOMER_PAYMENT,
                        status = FinancialOperationStatus.POSTED,
                        amount = input.amount,
                        currency = existing?.currency ?: "USD",
                        occurredAt = Instant.now().toString(),
                        reservationId = existing?.reservationId,
                        category = "",
                        description = input.description,
                        documentReference = input.documentReference,
                        relatedOperationId = input.chargeOperationId,
                        createdAt = Instant.now().toString()
                    )
                    cache.upsertOperation(localPayment.toCacheEntity(pendingSync = true))
                    SyncWrite(input.operationKey, queued = true)
                }
            }
        }
    }

    override suspend fun getFinancialSummary(
        from: Instant?,
        to: Instant?
    ): Result<FinancialSummary> = runCatching {
        remote.getFinancialSummary(from, to).toDomain()
    }

    private suspend fun requireCacheOwner() {\n        val user = authRepository.getSessionUser().getOrThrow() ?: error("Sesión no disponible")\n        cacheCleaner.assertOwner(user.id)\n    }\n\n    private suspend fun fetchChargesFromRemote(): List<CustomerCharge> {
        val charges = remote.listCustomerCharges()
        val reservationIds = charges.mapNotNull { it.reservationId }.distinct()
        val briefs = remote.getReservationsBrief(reservationIds).associateBy { it.id }

        return charges.map { dto ->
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

    private suspend fun fetchChargeFromRemote(id: String): CustomerCharge {
        val dto = remote.getOperation(id) ?: error("Cargo no encontrado")
        val paid = remote.listPaymentsForCharge(id).sumOf { it.amount }
        val brief = dto.reservationId?.let { rid ->
            remote.getReservationsBrief(listOf(rid)).firstOrNull()
        }
        return CustomerCharge(
            operation = dto.toDomain(),
            paidAmount = paid,
            trackingCode = brief?.trackingCode,
            customerName = brief?.customerName
        )
    }
}
