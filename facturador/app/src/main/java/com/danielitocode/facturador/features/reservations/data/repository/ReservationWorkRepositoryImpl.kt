package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.reservations.data.datasource.remote.ReservationWorkRemoteDataSource
import com.danielitocode.facturador.features.reservations.data.mapper.toDomain
import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.domain.repository.ReservationWorkRepository

class ReservationWorkRepositoryImpl(
    private val remote: ReservationWorkRemoteDataSource
) : ReservationWorkRepository {

    override suspend fun getMaterialsProducts(): Result<List<ConsumableProduct>> = runCatching {
        remote.getMaterialsProducts().map { it.toDomain() }
    }

    override suspend fun getReservationMaterials(
        reservationId: String
    ): Result<List<ReservationMaterialLine>> = runCatching {
        remote.getReservationMaterials(reservationId).map { it.toDomain() }
    }

    override suspend fun addMaterial(input: AddMaterialInput): Result<Unit> = runCatching {
        remote.addMaterial(input)
    }

    override suspend fun removeMaterial(id: String): Result<Unit> = runCatching {
        remote.removeMaterial(id)
    }
}
