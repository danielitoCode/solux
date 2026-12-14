package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.reservations.data.mapper.toDomain
import com.danielitocode.facturador.features.reservations.data.mapper.toRoomEntity
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimate
import com.danielitocode.facturador.features.reservations.domain.repository.BusinessEstimateRepository
import com.danielitocode.facturador.infrastructure.cache.BusinessEstimateDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class BusinessEstimateRepositoryImpl(
    private val dao: BusinessEstimateDao
) : BusinessEstimateRepository {

    override suspend fun getByReservation(reservationId: String): BusinessEstimate {
        require(reservationId.isNotBlank()) { "reservationId es obligatorio." }
        return BusinessEstimate(
            labor = dao.getLaborEstimates(reservationId).firstOrNull()?.toDomain(),
            consumables = dao.getConsumableEstimates(reservationId).map { it.toDomain() },
            customerProvidedMaterials = dao.getCustomerProvidedMaterials(reservationId)
                .map { it.toDomain() }
        )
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
        }
    }

    override suspend fun saveLabor(estimate: LaborEstimate) {
        dao.replaceLaborEstimate(estimate.reservationId, estimate.toRoomEntity())
    }

    override suspend fun saveConsumable(estimate: ConsumableEstimate) {
        dao.upsertConsumableEstimate(estimate.toRoomEntity())
    }

    override suspend fun removeConsumable(reservationId: String, estimateId: String) {
        dao.getConsumableEstimate(estimateId)?.let {
            require(it.reservationId == reservationId) { "El consumible no pertenece al trabajo." }
            dao.deleteConsumableEstimate(estimateId)
        }
    }

    override suspend fun saveCustomerProvidedMaterial(material: CustomerProvidedMaterial) {
        material.consumableEstimateId?.let { estimateId ->
            val estimate = dao.getConsumableEstimate(estimateId)
            require(estimate != null && estimate.reservationId == material.reservationId) {
                "La previsión vinculada no existe o pertenece a otro trabajo."
            }
        }
        dao.upsertCustomerProvidedMaterial(material.toRoomEntity())
    }

    override suspend fun removeCustomerProvidedMaterial(reservationId: String, materialId: String) {
        dao.getCustomerProvidedMaterial(materialId)?.let {
            require(it.reservationId == reservationId) { "El material no pertenece al trabajo." }
            dao.deleteCustomerProvidedMaterial(materialId)
        }
    }

    override suspend fun saveAll(reservationId: String, estimate: BusinessEstimate) {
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

        dao.replaceBusinessEstimate(
            reservationId = reservationId,
            labor = estimate.labor?.toRoomEntity(),
            consumables = estimate.consumables.map { it.toRoomEntity() },
            customerMaterials = estimate.customerProvidedMaterials.map { it.toRoomEntity() }
        )
    }
}
