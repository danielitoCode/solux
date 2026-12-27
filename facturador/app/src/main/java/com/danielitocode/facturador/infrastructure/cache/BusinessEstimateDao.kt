package com.danielitocode.facturador.infrastructure.cache

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Persistencia local de presupuestos y aportes del cliente.
 * No escribe ni consulta la tabla de consumos reales.
 */
@Dao
interface BusinessEstimateDao {
    @Transaction
    suspend fun clearAll() {
        clearLaborEstimates()
        clearConsumableEstimates()
        clearCustomerProvidedMaterials()
        clearSyncStates()
    }

    @Query("DELETE FROM labor_estimates")
    suspend fun clearLaborEstimates()

    @Query("DELETE FROM reservation_consumable_estimates")
    suspend fun clearConsumableEstimates()

    @Query("DELETE FROM customer_provided_materials")
    suspend fun clearCustomerProvidedMaterials()

    @Query("DELETE FROM business_estimate_sync_state")
    suspend fun clearSyncStates()
    @Query("SELECT * FROM labor_estimates WHERE reservationId = :reservationId ORDER BY id DESC")
    suspend fun getLaborEstimates(reservationId: String): List<LaborEstimateEntity>

    @Query("SELECT * FROM labor_estimates WHERE id = :id LIMIT 1")
    suspend fun getLaborEstimate(id: String): LaborEstimateEntity?

    @Query("SELECT * FROM labor_estimates WHERE reservationId = :reservationId ORDER BY id DESC")
    fun observeLaborEstimates(reservationId: String): Flow<List<LaborEstimateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLaborEstimate(entity: LaborEstimateEntity)

    @Query("DELETE FROM labor_estimates WHERE id = :id")
    suspend fun deleteLaborEstimate(id: String)

    @Query("DELETE FROM labor_estimates WHERE reservationId = :reservationId")
    suspend fun deleteLaborEstimates(reservationId: String)

    @Query("SELECT * FROM reservation_consumable_estimates WHERE reservationId = :reservationId ORDER BY id ASC")
    suspend fun getConsumableEstimates(reservationId: String): List<ConsumableEstimateEntity>

    @Query("SELECT * FROM reservation_consumable_estimates WHERE id = :id LIMIT 1")
    suspend fun getConsumableEstimate(id: String): ConsumableEstimateEntity?

    @Query("SELECT * FROM reservation_consumable_estimates WHERE reservationId = :reservationId ORDER BY id ASC")
    fun observeConsumableEstimates(reservationId: String): Flow<List<ConsumableEstimateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConsumableEstimate(entity: ConsumableEstimateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConsumableEstimates(entities: List<ConsumableEstimateEntity>)

    @Query("DELETE FROM reservation_consumable_estimates WHERE id = :id")
    suspend fun deleteConsumableEstimate(id: String)

    @Query("DELETE FROM reservation_consumable_estimates WHERE reservationId = :reservationId")
    suspend fun deleteConsumableEstimates(reservationId: String)

    @Query("SELECT * FROM customer_provided_materials WHERE reservationId = :reservationId ORDER BY id ASC")
    suspend fun getCustomerProvidedMaterials(reservationId: String): List<CustomerProvidedMaterialEntity>

    @Query("SELECT * FROM customer_provided_materials WHERE id = :id LIMIT 1")
    suspend fun getCustomerProvidedMaterial(id: String): CustomerProvidedMaterialEntity?

    @Query("SELECT * FROM customer_provided_materials WHERE reservationId = :reservationId ORDER BY id ASC")
    fun observeCustomerProvidedMaterials(reservationId: String): Flow<List<CustomerProvidedMaterialEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomerProvidedMaterial(entity: CustomerProvidedMaterialEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomerProvidedMaterials(entities: List<CustomerProvidedMaterialEntity>)

    @Query("UPDATE customer_provided_materials SET consumableEstimateId = NULL WHERE consumableEstimateId = :estimateId")
    suspend fun unlinkCustomerMaterialsFromEstimate(estimateId: String)

    @Query("UPDATE customer_provided_materials SET consumableEstimateId = NULL WHERE consumableEstimateId = :estimateId AND reservationId = :reservationId")
    suspend fun unlinkCustomerMaterialsFromEstimate(estimateId: String, reservationId: String)

    @Query("DELETE FROM reservation_consumable_estimates WHERE id = :id AND reservationId = :reservationId")
    suspend fun deleteConsumableEstimate(id: String, reservationId: String)

    @Query("DELETE FROM customer_provided_materials WHERE id = :id")
    suspend fun deleteCustomerProvidedMaterial(id: String)

    @Query("DELETE FROM customer_provided_materials WHERE reservationId = :reservationId")
    suspend fun deleteCustomerProvidedMaterials(reservationId: String)

    @Query("SELECT * FROM business_estimate_sync_state WHERE reservationId = :reservationId LIMIT 1")
    suspend fun getSyncState(reservationId: String): BusinessEstimateSyncStateEntity?

    @Query("SELECT * FROM business_estimate_sync_state WHERE hasLocalChanges = 1 AND hasConflict = 0 ORDER BY reservationId ASC")
    suspend fun getUnsyncedEstimateStates(): List<BusinessEstimateSyncStateEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSyncStateIfAbsent(state: BusinessEstimateSyncStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncState(state: BusinessEstimateSyncStateEntity)

    @Query("UPDATE business_estimate_sync_state SET hasLocalChanges = 1, localRevision = localRevision + 1 WHERE reservationId = :reservationId")
    suspend fun markLocalChanges(reservationId: String)

    @Query("""
        UPDATE business_estimate_sync_state
        SET hasConflict = 1, conflictRemoteVersion = :remoteVersion
        WHERE reservationId = :reservationId
    """)
    suspend fun markConflict(reservationId: String, remoteVersion: Long)

    @Query("""
        UPDATE business_estimate_sync_state
        SET remoteVersion = :version,
            hasLocalChanges = CASE WHEN localRevision = :savedRevision THEN 0 ELSE 1 END,
            hasConflict = 0, conflictRemoteVersion = NULL, lastSyncedAtMs = :syncedAt
        WHERE reservationId = :reservationId
    """)
    suspend fun markSyncedIfRevisionMatches(
        reservationId: String,
        version: Long,
        savedRevision: Long,
        syncedAt: Long = System.currentTimeMillis()
    )

    @Transaction
    suspend fun replaceFromRemote(
        reservationId: String,
        labor: LaborEstimateEntity?,
        consumables: List<ConsumableEstimateEntity>,
        customerMaterials: List<CustomerProvidedMaterialEntity>,
        version: Long
    ) {
        replaceBusinessEstimate(reservationId, labor, consumables, customerMaterials)
        upsertSyncState(
            BusinessEstimateSyncStateEntity(
                reservationId = reservationId,
                remoteVersion = version,
                hasLocalChanges = false,
                hasConflict = false,
                conflictRemoteVersion = null,
                lastSyncedAtMs = System.currentTimeMillis()
            )
        )
    }

    @Transaction
    suspend fun replaceLaborEstimateAndMarkLocal(
        reservationId: String,
        entity: LaborEstimateEntity
    ) {
        insertSyncStateIfAbsent(BusinessEstimateSyncStateEntity(reservationId = reservationId))
        replaceLaborEstimate(reservationId, entity)
        markLocalChanges(reservationId)
    }

    @Transaction
    suspend fun upsertConsumableAndMarkLocal(entity: ConsumableEstimateEntity) {
        insertSyncStateIfAbsent(BusinessEstimateSyncStateEntity(reservationId = entity.reservationId))
        upsertConsumableEstimate(entity)
        markLocalChanges(entity.reservationId)
    }

    @Transaction
    suspend fun replaceGeneratedForecastAndMarkLocal(
        reservationId: String,
        replacement: List<ConsumableEstimateEntity>,
        obsoleteIds: List<String>
    ) {
        insertSyncStateIfAbsent(BusinessEstimateSyncStateEntity(reservationId = reservationId))
        obsoleteIds.forEach { estimateId ->
            unlinkCustomerMaterialsFromEstimate(estimateId, reservationId)
            deleteConsumableEstimate(estimateId, reservationId)
        }
        if (replacement.isNotEmpty()) upsertConsumableEstimates(replacement)
        markLocalChanges(reservationId)
    }

    @Transaction
    suspend fun removeConsumableAndMarkLocal(reservationId: String, estimateId: String) {
        insertSyncStateIfAbsent(BusinessEstimateSyncStateEntity(reservationId = reservationId))
        unlinkCustomerMaterialsFromEstimate(estimateId)
        deleteConsumableEstimate(estimateId)
        markLocalChanges(reservationId)
    }

    @Transaction
    suspend fun upsertCustomerMaterialAndMarkLocal(entity: CustomerProvidedMaterialEntity) {
        insertSyncStateIfAbsent(BusinessEstimateSyncStateEntity(reservationId = entity.reservationId))
        upsertCustomerProvidedMaterial(entity)
        markLocalChanges(entity.reservationId)
    }

    @Transaction
    suspend fun removeCustomerMaterialAndMarkLocal(reservationId: String, materialId: String) {
        insertSyncStateIfAbsent(BusinessEstimateSyncStateEntity(reservationId = reservationId))
        deleteCustomerProvidedMaterial(materialId)
        markLocalChanges(reservationId)
    }

    @Transaction
    suspend fun replaceBusinessEstimateAndMarkLocal(
        reservationId: String,
        labor: LaborEstimateEntity?,
        consumables: List<ConsumableEstimateEntity>,
        customerMaterials: List<CustomerProvidedMaterialEntity>
    ) {
        insertSyncStateIfAbsent(BusinessEstimateSyncStateEntity(reservationId = reservationId))
        replaceBusinessEstimate(reservationId, labor, consumables, customerMaterials)
        markLocalChanges(reservationId)
    }

    @Transaction
    suspend fun applyRemoteIfNoLocalChanges(
        reservationId: String,
        labor: LaborEstimateEntity?,
        consumables: List<ConsumableEstimateEntity>,
        customerMaterials: List<CustomerProvidedMaterialEntity>,
        version: Long
    ): Boolean {
        val state = getSyncState(reservationId)
        if (state?.hasLocalChanges == true) return false
        replaceBusinessEstimate(reservationId, labor, consumables, customerMaterials)
        upsertSyncState(
            BusinessEstimateSyncStateEntity(
                reservationId = reservationId,
                remoteVersion = version,
                localRevision = state?.localRevision ?: 0,
                hasLocalChanges = false,
                hasConflict = false,
                conflictRemoteVersion = null,
                lastSyncedAtMs = System.currentTimeMillis()
            )
        )
        return true
    }

    @Transaction
    suspend fun replaceLaborEstimate(reservationId: String, entity: LaborEstimateEntity) {
        deleteLaborEstimates(reservationId)
        upsertLaborEstimate(entity)
    }

    @Transaction
    suspend fun replaceBusinessEstimate(
        reservationId: String,
        labor: LaborEstimateEntity?,
        consumables: List<ConsumableEstimateEntity>,
        customerMaterials: List<CustomerProvidedMaterialEntity>
    ) {
        deleteLaborEstimates(reservationId)
        labor?.let { upsertLaborEstimate(it) }
        replaceConsumableEstimates(reservationId, consumables)
        replaceCustomerProvidedMaterials(reservationId, customerMaterials)
    }

    @Transaction
    suspend fun replaceConsumableEstimates(
        reservationId: String,
        entities: List<ConsumableEstimateEntity>
    ) {
        deleteConsumableEstimates(reservationId)
        if (entities.isNotEmpty()) upsertConsumableEstimates(entities)
    }

    @Transaction
    suspend fun replaceCustomerProvidedMaterials(
        reservationId: String,
        entities: List<CustomerProvidedMaterialEntity>
    ) {
        deleteCustomerProvidedMaterials(reservationId)
        if (entities.isNotEmpty()) upsertCustomerProvidedMaterials(entities)
    }
}
