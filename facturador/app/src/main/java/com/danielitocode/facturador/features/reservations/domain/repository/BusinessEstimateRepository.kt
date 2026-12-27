package com.danielitocode.facturador.features.reservations.domain.repository

import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import kotlinx.coroutines.flow.Flow

data class BusinessEstimateSyncStatus(
    val remoteVersion: Long,
    val hasLocalChanges: Boolean,
    val hasConflict: Boolean,
    val conflictRemoteVersion: Long?
)

data class BusinessEstimate(
    val labor: LaborEstimate? = null,
    val consumables: List<ConsumableEstimate> = emptyList(),
    val customerProvidedMaterials: List<CustomerProvidedMaterial> = emptyList()
)

interface BusinessEstimateRepository {
    suspend fun getByReservation(reservationId: String): BusinessEstimate
    suspend fun refreshFromRemote(reservationId: String): BusinessEstimateSyncStatus
    suspend fun enqueuePendingLocalChanges()
    suspend fun getSyncStatus(reservationId: String): BusinessEstimateSyncStatus
    suspend fun resolveConflictUseRemote(reservationId: String)
    suspend fun resolveConflictKeepLocal(reservationId: String)
    fun observeByReservation(reservationId: String): Flow<BusinessEstimate>
    suspend fun saveLabor(estimate: LaborEstimate)
    suspend fun saveConsumable(estimate: ConsumableEstimate)
    suspend fun replaceGeneratedForecast(
        reservationId: String,
        replacement: List<ConsumableEstimate>,
        obsoleteIds: List<String>
    )
    suspend fun removeConsumable(reservationId: String, estimateId: String)
    suspend fun saveCustomerProvidedMaterial(material: CustomerProvidedMaterial)
    suspend fun removeCustomerProvidedMaterial(reservationId: String, materialId: String)
    suspend fun saveAll(reservationId: String, estimate: BusinessEstimate)
}