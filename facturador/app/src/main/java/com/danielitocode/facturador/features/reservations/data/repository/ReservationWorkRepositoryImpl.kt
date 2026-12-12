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

    override suspend fun closeJob(input: CloseJobInput): Result<Unit> = runCatching {
        remote.closeJob(input)
    }

    override suspend fun cancelJobFinancial(input: CancelJobFinancialInput): Result<String> =
        runCatching { remote.cancelJobFinancial(input) }
}
