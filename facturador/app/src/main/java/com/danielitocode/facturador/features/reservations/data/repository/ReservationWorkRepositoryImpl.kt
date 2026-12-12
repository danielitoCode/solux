package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationWorkRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.mapper.toDomain
import com.danielitocode.facturador.features.reservations.data.mapper.toMaterialLine
import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CancelJobFinancialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseJobInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationWorkRepository
import com.danielitocode.facturador.infrastructure.sync.MutationTypes
import com.danielitocode.facturador.infrastructure.sync.MutationQueue
import com.danielitocode.facturador.infrastructure.sync.QueueResult
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

class ReservationWorkRepositoryImpl(
    private val remote: ReservationWorkRemoteDataSource,
    private val mutationQueue: MutationQueue
) : ReservationWorkRepository {

    override suspend fun getMaterialsProducts(): Result<List<ConsumableProduct>> = runCatching {
        remote.getMaterialsProducts().map { it.toDomain() }
    }

    override suspend fun getReservationMaterials(
        reservationId: String
    ): Result<List<ReservationMaterialLine>> = runCatching {
        remote.getReservationMaterials(reservationId).map { it.toDomain() }
    }

    override suspend fun addMaterial(input: AddMaterialInput): Result<Unit> {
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
        ).map { }
    }

    override suspend fun removeMaterial(id: String): Result<Unit> = runCatching {
        remote.removeMaterial(id)
    }

    override suspend fun getCloseoutData(reservationId: String): Result<CloseoutPreview> = runCatching {
        val materials = remote.getCloseoutMaterials(reservationId).map { it.toMaterialLine() }
        val labor = remote.getJobLabor(reservationId).map { it.toDomain() }
        val closeout = remote.getJobCloseout(reservationId)?.toDomain()
        CloseoutPreview(
            materials = materials,
            labor = labor,
            closeout = closeout
        )
    }

    override suspend fun closeJob(input: CloseJobInput): Result<Unit> {
        val payload = buildJsonObject {
            put("operationKey", input.operationKey)
            put("reservationId", input.reservationId)
            put("laborCharge", input.laborCharge)
            put("otherCharge", input.otherCharge)
            put("notes", input.notes)
        }
        return mutationQueue.enqueueOrExecute(
            type = MutationTypes.CLOSE_RESERVATION_JOB,
            payload = payload,
            idempotencyKey = input.operationKey
        ).map { }
    }

    override suspend fun cancelJobFinancial(input: CancelJobFinancialInput): Result<String> {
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
            when (result) {
                is QueueResult.Executed -> input.operationKey
                is QueueResult.Queued -> input.operationKey
            }
        }
    }
}
