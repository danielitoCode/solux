package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.auth.domain.repository.AuthRepository
import com.danielitocode.facturador.infrastructure.cache.UserScopedCacheCleaner
import com.danielitocode.facturador.features.reservations.data.mapper.toDomain
import com.danielitocode.facturador.features.reservations.data.mapper.toRoomEntity
import com.danielitocode.facturador.features.reservations.data.mapper.toBusinessEstimateSnapshot
import com.danielitocode.facturador.features.reservations.data.datasource.remote.BusinessEstimateRemoteDataSource
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimate
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateRepository
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateSyncStatus
import com.danielitocode.facturador.infrastructure.cache.BusinessEstimateSyncStateEntity
import com.danielitocode.facturador.infrastructure.cache.BusinessEstimateDao
import com.danielitocode.facturador.infrastructure.sync.MutationQueue
import com.danielitocode.facturador.infrastructure.sync.MutationTypes
import com.danielitocode.facturador.infrastructure.sync.SyncDeviceIdentity
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart

class BusinessEstimateRepositoryImpl(
    private val dao: BusinessEstimateDao,
    private val mutationQueue: MutationQueue,
    private val remote: BusinessEstimateRemoteDataSource,
    private val deviceIdentity: SyncDeviceIdentity,
    private val authRepository: AuthRepository,
    private val cacheCleaner: UserScopedCacheCleaner
) : BusinessEstimateRepository {

    override suspend fun getByReservation(reservationId: String): BusinessEstimate {
        require(reservationId.isNotBlank()) { "reservationId es obligatorio." }
        requireCacheOwner()
        return BusinessEstimate(
            labor = dao.getLaborEstimates(reservationId).firstOrNull()?.toDomain(),
            consumables = dao.getConsumableEstimates(reservationId).map { it.toDomain() },
            customerProvidedMaterials = dao.getCustomerProvidedMaterials(reservationId)
                .map { it.toDomain() }
        )
    }

    override suspend fun refreshFromRemote(reservationId: String): BusinessEstimateSyncStatus {
        require(reservationId.isNotBlank()) { "reservationId es obligatorio." }
        requireCacheOwner()
        val snapshot = remote.fetch(reservationId).toBusinessEstimateSnapshot()
        val state = dao.getSyncState(reservationId)
            ?: BusinessEstimateSyncStateEntity(reservationId = reservationId)
        val applied = dao.applyRemoteIfNoLocalChanges(
            reservationId = reservationId,
            labor = snapshot.labor,
            consumables = snapshot.consumables,
            customerMaterials = snapshot.customerMaterials,
            version = snapshot.version
        )
        if (!applied) {
            val currentState = dao.getSyncState(reservationId)
                ?: BusinessEstimateSyncStateEntity(reservationId = reservationId)
            if (snapshot.version != currentState.remoteVersion) {
                dao.markConflict(reservationId, snapshot.version)
            } else if (!currentState.hasConflict) {
                enqueueSnapshot(reservationId)
            }
        }
        return getSyncStatus(reservationId)
    }

    override suspend fun enqueuePendingLocalChanges() {
        requireCacheOwner()
        val rejectedKeys = mutationQueue.listRejected(limit = 1_000)
            .mapTo(mutableSetOf()) { it.idempotencyKey }
        dao.getUnsyncedEstimateStates().forEach { state ->
            val key = "business_estimate_" + state.reservationId + "_" +
                deviceIdentity.get() + "_r" + state.localRevision
            // Un rechazo permanente no debe bloquear la recuperación de otras reservas.
            if (key !in rejectedKeys) enqueueSnapshot(state.reservationId)
        }
    }

    override suspend fun getSyncStatus(reservationId: String): BusinessEstimateSyncStatus {
        requireCacheOwner()
        val state = dao.getSyncState(reservationId)
            ?: BusinessEstimateSyncStateEntity(reservationId = reservationId)
        return BusinessEstimateSyncStatus(
            remoteVersion = state.remoteVersion,
            hasLocalChanges = state.hasLocalChanges,
            hasConflict = state.hasConflict,
            conflictRemoteVersion = state.conflictRemoteVersion
        )
    }

    override suspend fun resolveConflictUseRemote(reservationId: String) {
        requireCacheOwner()
        val snapshot = remote.fetch(reservationId).toBusinessEstimateSnapshot()
        dao.replaceFromRemote(
            reservationId = reservationId,
            labor = snapshot.labor,
            consumables = snapshot.consumables,
            customerMaterials = snapshot.customerMaterials,
            version = snapshot.version
        )
        check(mutationQueue.resolveConflictForReservation(
            reservationId,
            com.danielitocode.facturador.infrastructure.sync.ConflictResolution.USE_REMOTE
        )) { "No existe mutación en conflicto para la reserva." }
    }

    override suspend fun resolveConflictKeepLocal(reservationId: String) {
        requireCacheOwner()
        val snapshot = remote.fetch(reservationId).toBusinessEstimateSnapshot()
        val currentState = dao.getSyncState(reservationId)
        dao.upsertSyncState(
            BusinessEstimateSyncStateEntity(
                reservationId = reservationId,
                remoteVersion = snapshot.version,
                localRevision = (currentState?.localRevision ?: 0L) + 1L,
                hasLocalChanges = true,
                hasConflict = false,
                conflictRemoteVersion = null
            )
        )
        enqueueSnapshot(reservationId)
        check(mutationQueue.resolveConflictForReservation(
            reservationId,
            com.danielitocode.facturador.infrastructure.sync.ConflictResolution.KEEP_LOCAL
        )) { "No existe mutación en conflicto para la reserva." }
    }

    override fun observeByReservation(reservationId: String): Flow<BusinessEstimate> {
        require(reservationId.isNotBlank()) { "reservationId es obligatorio." }
        return combine(
            dao.observeLaborEstimates(reservationId),
            dao.observeConsumableEstimates(reservationId),
            dao.observeCustomerProvidedMaterials(reservationId)
        ) { labor, consumables, customerMaterials ->
            BusinessEstimate(
                labor = labor.firstOrNull()?.toDomain(),
                consumables = consumables.map { it.toDomain() },
                customerProvidedMaterials = customerMaterials.map { it.toDomain() }
            )
        }.onStart {
            requireCacheOwner()
            runCatching { refreshFromRemote(reservationId) }
        }
    }

    override suspend fun saveLabor(estimate: LaborEstimate) {
        requireCacheOwner()
        dao.replaceLaborEstimateAndMarkLocal(estimate.reservationId, estimate.toRoomEntity())
        enqueueSnapshot(estimate.reservationId)
    }

    override suspend fun saveConsumable(estimate: ConsumableEstimate) {
        requireCacheOwner()
        dao.upsertConsumableAndMarkLocal(estimate.toRoomEntity())
        enqueueSnapshot(estimate.reservationId)
    }

    override suspend fun replaceGeneratedForecast(
        reservationId: String,
        replacement: List<ConsumableEstimate>,
        obsoleteIds: List<String>
    ) {
        requireCacheOwner()
        require(reservationId.isNotBlank()) { "reservationId es obligatorio." }
        require(replacement.all { it.reservationId == reservationId }) {
            "Hay líneas previstas de otro trabajo."
        }
        require(replacement.all { !it.productId.isNullOrBlank() }) {
            "Cada material previsto debe vincularse a un producto del catálogo."
        }
        require(replacement.map { it.id }.distinct().size == replacement.size) {
            "La previsión contiene identificadores duplicados."
        }
        require(obsoleteIds.distinct().size == obsoleteIds.size) {
            "La lista de líneas obsoletas contiene identificadores duplicados."
        }
        require(replacement.none { it.id in obsoleteIds }) {
            "Una línea nueva no puede eliminarse en la misma operación."
        }
        dao.replaceGeneratedForecastAndMarkLocal(
            reservationId = reservationId,
            replacement = replacement.map { it.toRoomEntity() },
            obsoleteIds = obsoleteIds
        )
        enqueueSnapshot(reservationId)
    }

    override suspend fun removeConsumable(reservationId: String, estimateId: String) {
        requireCacheOwner()
        dao.getConsumableEstimate(estimateId)?.let {
            require(it.reservationId == reservationId) { "El consumible no pertenece al trabajo." }
            dao.removeConsumableAndMarkLocal(reservationId, estimateId)
            enqueueSnapshot(reservationId)
        }
    }

    override suspend fun saveCustomerProvidedMaterial(material: CustomerProvidedMaterial) {
        requireCacheOwner()
        material.consumableEstimateId?.let { estimateId ->
            val estimate = dao.getConsumableEstimate(estimateId)
            require(estimate != null && estimate.reservationId == material.reservationId) {
                "La previsión vinculada no existe o pertenece a otro trabajo."
            }
        }
        dao.upsertCustomerMaterialAndMarkLocal(material.toRoomEntity())
        enqueueSnapshot(material.reservationId)
    }

    override suspend fun removeCustomerProvidedMaterial(reservationId: String, materialId: String) {
        requireCacheOwner()
        dao.getCustomerProvidedMaterial(materialId)?.let {
            require(it.reservationId == reservationId) { "El material no pertenece al trabajo." }
            dao.removeCustomerMaterialAndMarkLocal(reservationId, materialId)
            enqueueSnapshot(reservationId)
        }
    }

    override suspend fun saveAll(reservationId: String, estimate: BusinessEstimate) {
        requireCacheOwner()
        require(reservationId.isNotBlank()) { "reservationId es obligatorio." }
        require(estimate.labor == null || estimate.labor.reservationId == reservationId) {
            "La mano de obra pertenece a otro trabajo."
        }
        require(estimate.consumables.all { it.reservationId == reservationId }) {
            "Hay consumibles de otro trabajo."
        }
        require(estimate.customerProvidedMaterials.all { it.reservationId == reservationId }) {
            "Hay materiales de otro trabajo."
        }
        val estimateIds = estimate.consumables.map { it.id }.toSet()
        require(estimate.customerProvidedMaterials.all {
            it.consumableEstimateId == null || it.consumableEstimateId in estimateIds
        }) { "Material cliente vinculado a previsión inexistente." }

        dao.replaceBusinessEstimateAndMarkLocal(
            reservationId = reservationId,
            labor = estimate.labor?.toRoomEntity(),
            consumables = estimate.consumables.map { it.toRoomEntity() },
            customerMaterials = estimate.customerProvidedMaterials.map { it.toRoomEntity() }
        )
        enqueueSnapshot(reservationId)
    }

    private suspend fun requireCacheOwner() {
        val user = authRepository.getSessionUser().getOrThrow() ?: error("Sesión no disponible")
        cacheCleaner.assertOwner(user.id)
    }

    private suspend fun enqueueSnapshot(reservationId: String) {
        val syncState = dao.getSyncState(reservationId)
            ?: error("No existe estado local de sincronización.")
        if (syncState.hasConflict) return
        val localRevision = syncState.localRevision
        val estimate = getByReservation(reservationId)
        val labor = estimate.labor?.let { item ->
            buildJsonObject {
                put("id", item.id)
                put("panel_count", item.panelCount)
                put("panel_installation_amount", item.panelInstallationAmount.toPlainString())
                put("base_installation_amount", item.baseInstallationAmount.toPlainString())
                put("roof_adjustment_percent", item.roofAdjustmentPercent.toPlainString())
                put("roof_adjustment_amount", item.roofAdjustmentAmount.toPlainString())
                if (item.backupInstallationPowerKw == null) put("backup_installation_power_kw", JsonNull)
                else put("backup_installation_power_kw", item.backupInstallationPowerKw.toPlainString())
                put("backup_installation_amount", item.backupInstallationAmount.toPlainString())
                put("grounding_amount", item.groundingAmount.toPlainString())
                put("calculated_cost", item.calculatedCost.toPlainString())
                put("original_amount", item.originalAmount.toPlainString())
                put("discount_amount", item.discountAmount.toPlainString())
                put("final_amount", item.finalAmount.toPlainString())
                put("policy_version", item.policyVersion)
                put("created_by", item.createdBy)
            }
        } ?: JsonNull

        val consumables = buildJsonArray {
            estimate.consumables.forEach { item ->
                add(buildJsonObject {
                    put("id", item.id)
                    if (item.productId == null) put("product_id", JsonNull) else put("product_id", item.productId)
                    put("description", item.description)
                    put("quantity", item.quantity.toPlainString())
                    put("unit", item.unit)
                    put("estimated_unit_cost", item.estimatedUnitCost.toPlainString())
                    put("notes", item.notes)
                })
            }
        }
        val customerMaterials = buildJsonArray {
            estimate.customerProvidedMaterials.forEach { item ->
                add(buildJsonObject {
                    put("id", item.id)
                    if (item.consumableEstimateId == null) put("consumable_estimate_id", JsonNull)
                    else put("consumable_estimate_id", item.consumableEstimateId)
                    if (item.productId == null) put("product_id", JsonNull) else put("product_id", item.productId)
                    put("description", item.description)
                    put("quantity", item.quantity.toPlainString())
                    put("unit", item.unit)
                    put("recorded_by", item.recordedBy)
                    put("notes", item.notes)
                })
            }
        }
        val operationKey = "business_estimate_" + reservationId + "_" + deviceIdentity.get() + "_r" + localRevision
        val payload = buildJsonObject {
            put("reservationId", reservationId)
            put("operationKey", operationKey)
            put("localRevision", localRevision)
            put("labor", labor)
            put("consumables", consumables)
            put("customerMaterials", customerMaterials)
        }
        mutationQueue.enqueuePending(
            type = MutationTypes.SAVE_BUSINESS_ESTIMATE,
            payload = payload,
            idempotencyKey = operationKey
        ).getOrThrow()
    }
}
