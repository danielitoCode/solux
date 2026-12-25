package com.danielitocode.facturador.features.reservations.domain.usecases

import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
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
    private val repository: ReservationWorkRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) {
    suspend operator fun invoke(reservationId: String): Result<MaterialsData> = runCatching {
        requireWorkReadAccess(getSessionUser, hasJobActionPermission)
        val products = repository.getMaterialsProducts().getOrThrow()
        val materials = repository.getReservationMaterials(reservationId).getOrThrow()
        MaterialsData(products = products, materials = materials)
    }
}

class AddJobMaterialUseCase(
    private val repository: ReservationWorkRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(input: AddMaterialInput): Result<SyncWrite<Unit>> = runCatching {
        requireConsumableEditor(getSessionUser, hasJobActionPermission, getWorkAccess, input.reservationId)
        require(input.quantity > 0.0) { "La cantidad debe ser mayor que 0" }
        require(input.unitCost >= 0.0) { "El costo no puede ser negativo" }
        repository.addMaterial(input).getOrThrow()
    }
}

class RemoveJobMaterialUseCase(
    private val repository: ReservationWorkRepository,
    private val getSessionUser: GetSessionUserUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase
) {
    suspend operator fun invoke(reservationId: String, materialId: String): Result<Unit> = runCatching {
        requireConsumableEditor(getSessionUser, hasJobActionPermission, getWorkAccess, reservationId)
        repository.removeMaterial(materialId).getOrThrow()
    }
}
