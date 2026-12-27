package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationWorkRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.mapper.toCacheEntity
import com.danielitocode.facturador.features.reservations.data.mapper.toDomain
import com.danielitocode.facturador.features.reservations.data.mapper.toMaterialLine
import com.danielitocode.facturador.features.reservations.data.mapper.toCustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CancelJobFinancialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseJobInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationWorkRepository
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateRepository
import com.danielitocode.facturador.infrastructure.cache.MaterialsCacheDao
import com.danielitocode.facturador.infrastructure.cache.UserScopedCacheCleaner
import com.danielitocode.facturador.infrastructure.cache.InvoiceSnapshotDao
import com.danielitocode.facturador.infrastructure.cache.InvoiceSnapshotEntity
import com.danielitocode.facturador.infrastructure.cache.toInvoiceSnapshotJson
import com.danielitocode.facturador.infrastructure.cache.toCloseoutPreview
import com.danielitocode.facturador.infrastructure.cache.toReservation
import com.danielitocode.facturador.infrastructure.network.NetworkMonitor
import com.danielitocode.facturador.infrastructure.sync.MutationTypes
import com.danielitocode.facturador.infrastructure.sync.MutationQueue
import com.danielitocode.facturador.infrastructure.sync.QueueResult
import com.danielitocode.facturador.infrastructure.sync.SyncWrite
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

class ReservationWorkRepositoryImpl(
    private val remote: ReservationWorkRemoteDataSource,
    private val mutationQueue: MutationQueue,
    private val materialsCache: MaterialsCacheDao,
    private val networkMonitor: NetworkMonitor,
    private val businessEstimateRepository: BusinessEstimateRepository,
    private val invoiceSnapshotDao: InvoiceSnapshotDao,
    private val cacheCleaner: UserScopedCacheCleaner
) : ReservationWorkRepository {

    override suspend fun getMaterialsProducts(): Result<List<ConsumableProduct>> = runCatching {
        if (networkMonitor.isOnline()) {
            try {
                val list = remote.getMaterialsProducts().map { it.toDomain() }
                materialsCache.replaceProducts(list.map { it.toCacheEntity() })
                list
            } catch (_: Exception) {
                materialsCache.listActiveProducts().map { it.toDomain() }
                    .ifEmpty { throw IllegalStateException("Sin catálogo de consumibles en caché") }
            }
        } else {
            materialsCache.listActiveProducts().map { it.toDomain() }
                .ifEmpty { error("Sin conexión y sin catálogo en caché") }
        }
    }

    override suspend fun getReservationMaterials(
        reservationId: String
    ): Result<List<ReservationMaterialLine>> = runCatching {
        val userId = currentUserId()
        if (networkMonitor.isOnline()) {
            try {
                val list = remote.getReservationMaterials(reservationId).map { it.toDomain() }
                materialsCache.replaceMaterials(
                    reservationId,
                    list.map { it.toCacheEntity(reservationId).copy(accessUserId = userId) },
                    userId
                )
                list
            } catch (_: Exception) {
                materialsCache.listMaterials(reservationId, userId).map { it.toDomain() }
            }
        } else {
            materialsCache.listMaterials(reservationId, userId).map { it.toDomain() }
        }
    }

    override suspend fun addMaterial(input: AddMaterialInput): Result<SyncWrite<Unit>> {
        val userId = remote.currentUserId()
            ?: return Result.failure(IllegalStateException("Sesión no disponible"))
        val key = "add_mat_${input.reservationId}_${input.productId}_${UUID.randomUUID()}"
        val payload = buildJsonObject {
            put("reservationId", input.reservationId)
            put("productId", input.productId)
            put("quantity", input.quantity)
            put("unitCost", input.unitCost)
            put("adjustmentType", input.adjustmentType.toDb())
            put("adjustmentPercent", input.adjustmentPercent)
            put("notes", input.notes)
        }
        return mutationQueue.enqueueOrExecute(
            type = MutationTypes.ADD_RESERVATION_MATERIAL,
            payload = payload,
            idempotencyKey = key
        ).map { result ->
            when (result) {
                is QueueResult.Executed -> {
                    if (networkMonitor.isOnline()) {
                        runCatching {
                            val list = remote.getReservationMaterials(input.reservationId)
                                .map { it.toDomain() }
                            materialsCache.replaceMaterials(
                                input.reservationId,
                                list.map { it.toCacheEntity(input.reservationId).copy(accessUserId = userId) },
                                userId
                            )
                        }
                    }
                    SyncWrite(Unit, queued = false)
                }
                is QueueResult.Queued -> {
                    val product = materialsCache.listActiveProducts()
                        .find { it.id == input.productId }
                    val optimistic = ReservationMaterialLine(
                        id = "local_${UUID.randomUUID()}",
                        productId = input.productId,
                        productName = product?.name ?: "Material pendiente",
                        unit = product?.unit ?: "u",
                        quantity = input.quantity,
                        unitCost = input.unitCost,
                        adjustmentType = input.adjustmentType,
                        adjustmentPercent = input.adjustmentPercent,
                        notes = input.notes
                    )
                    materialsCache.upsertMaterial(
                        optimistic.toCacheEntity(
                            reservationId = input.reservationId,
                            pendingSync = true
                        ).copy(accessUserId = userId)
                    )
                    SyncWrite(Unit, queued = true)
                }
            }
        }
    }

    override suspend fun removeMaterial(id: String): Result<Unit> = runCatching {
        val userId = currentUserId()
        remote.removeMaterial(id)
        materialsCache.deleteMaterial(id, userId)
    }

    override suspend fun getCloseoutData(reservationId: String): Result<CloseoutPreview> = runCatching {
        val userId = currentUserId()
        if (networkMonitor.isOnline()) {
            try {
                val closeoutDto = remote.getJobCloseout(reservationId)
                val materials = if (closeoutDto != null) {
                    closeoutDto.materialConsumptionSnapshot.map { it.toMaterialLine() }
                } else {
                    remote.getCloseoutMaterials(reservationId).map { it.toMaterialLine() }
                }
                if (closeoutDto == null) {
                    materialsCache.replaceMaterials(
                        reservationId,
                        materials.map { it.toCacheEntity(reservationId).copy(accessUserId = userId) },
                        userId
                    )
                }
                val labor = (closeoutDto?.laborSnapshot ?: remote.getJobLabor(reservationId)).map { it.toDomain() }
                val customerMaterials = if (closeoutDto != null) {
                    closeoutDto.customerMaterialsSnapshot.map { it.toCustomerProvidedMaterial() }
                } else {
                    remote.getCustomerProvidedMaterials(reservationId)
                        .map { it.toCustomerProvidedMaterial() }
                }
                val preview = CloseoutPreview(
                    materials = materials,
                    labor = labor,
                    closeout = closeoutDto?.toDomain(),
                    customerMaterials = customerMaterials
                )
                if (closeoutDto != null) {
                    invoiceSnapshotDao.upsert(
                        InvoiceSnapshotEntity(
                            reservationId = reservationId,
                            accessUserId = userId,
                            snapshotJson = preview.toInvoiceSnapshotJson(
                                closeoutDto.reservationSnapshot?.toDomain()
                                    ?: invoiceSnapshotDao.get(reservationId, userId)?.toReservation()
                            )
                        )
                    )
                }
                preview
            } catch (error: Exception) {
                if (error.isAuthorizationFailure()) throw error
                invoiceSnapshotDao.get(reservationId, userId)?.toCloseoutPreview()
                    ?: run {
                        val materials = materialsCache.listMaterials(reservationId, userId).map { it.toDomain() }
                        val customerMaterials = businessEstimateRepository.getByReservation(reservationId)
                            .customerProvidedMaterials
                        CloseoutPreview(
                            materials = materials,
                            labor = emptyList(),
                            closeout = null,
                            customerMaterials = customerMaterials
                        )
                    }
            }
        } else {
            invoiceSnapshotDao.get(reservationId, userId)?.toCloseoutPreview()
                ?: run {
                    val materials = materialsCache.listMaterials(reservationId, userId).map { it.toDomain() }
                    val customerMaterials = businessEstimateRepository.getByReservation(reservationId)
                        .customerProvidedMaterials
                    CloseoutPreview(
                        materials = materials,
                        labor = emptyList(),
                        closeout = null,
                        customerMaterials = customerMaterials
                    )
                }
        }
    }

    override suspend fun closeJob(input: CloseJobInput): Result<SyncWrite<Unit>> {
        val payload = buildJsonObject {
            put("operationKey", input.operationKey)
            put("reservationId", input.reservationId)
            put("laborCharge", input.laborCharge)
            put("otherCharge", input.otherCharge)
            put("notes", input.notes)
            put("materialsConfirmed", input.materialsConfirmed)
            put("exchangeRate", input.exchangeRate)
            put("exchangeRateAt", input.exchangeRateAt)
            put("exchangeRateSource", input.exchangeRateSource)
        }
        return mutationQueue.enqueueOrExecute(
            type = MutationTypes.CLOSE_RESERVATION_JOB,
            payload = payload,
            idempotencyKey = input.operationKey
        ).map { result ->
            SyncWrite(Unit, queued = result is QueueResult.Queued)
        }
    }

    override suspend fun cancelJobFinancial(
        input: CancelJobFinancialInput
    ): Result<SyncWrite<String>> {
        val payload = buildJsonObject {
            put("operationKey", input.operationKey)
            put("reservationId", input.reservationId)
            put("customerCharge", input.customerCharge)
            put("reason", input.reason)
            put("notes", input.notes)
        }
        return mutationQueue.enqueueOrExecute(
            type = MutationTypes.CANCEL_RESERVATION_JOB,
            payload = payload,
            idempotencyKey = input.operationKey
        ).map { result ->
            SyncWrite(input.operationKey, queued = result is QueueResult.Queued)
        }
    }
    private suspend fun currentUserId(): String {
        val userId = remote.currentUserId() ?: error("Sesión no disponible")
        cacheCleaner.ensureOwner(userId)
        return userId
    }
}

private fun Throwable.isAuthorizationFailure(): Boolean {
    val message = generateSequence(this) { it.cause }
        .mapNotNull { it.message }
        .joinToString(" ")
        .lowercase()
    return listOf(
        "forbidden", "unauthorized", "not authorized", "not assigned",
        "permission denied", "row-level security", "42501", "http 401", "http 403"
    ).any(message::contains)
}
