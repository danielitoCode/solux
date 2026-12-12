package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationWorkRepository
import com.danielitocode.facturador.infrastructure.sync.SyncWrite

data class MaterialsData(
    val products: List<ConsumableProduct>,
    val materials: List<ReservationMaterialLine>
)

class GetJobMaterialsDataUseCase(
    private val repository: ReservationWorkRepository
) {
    suspend operator fun invoke(reservationId: String): Result<MaterialsData> = runCatching {
        val products = repository.getMaterialsProducts().getOrThrow()
        val materials = repository.getReservationMaterials(reservationId).getOrThrow()
        MaterialsData(products = products, materials = materials)
    }
}

class AddJobMaterialUseCase(
    private val repository: ReservationWorkRepository
) {
    suspend operator fun invoke(input: AddMaterialInput): Result<SyncWrite<Unit>> {
        if (input.quantity <= 0.0) {
            return Result.failure(IllegalArgumentException("La cantidad debe ser mayor que 0"))
        }
        if (input.unitCost < 0.0) {
            return Result.failure(IllegalArgumentException("El costo no puede ser negativo"))
        }
        return repository.addMaterial(input)
    }
}

class RemoveJobMaterialUseCase(
    private val repository: ReservationWorkRepository
) {
    suspend operator fun invoke(materialId: String): Result<Unit> =
        repository.removeMaterial(materialId)
}
