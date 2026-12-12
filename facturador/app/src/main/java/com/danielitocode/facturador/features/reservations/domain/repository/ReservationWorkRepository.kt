package com.danielitocode.facturador.features.reservations.domain.repository

import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CancelJobFinancialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseJobInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine

interface ReservationWorkRepository {
    suspend fun getMaterialsProducts(): Result<List<ConsumableProduct>>
    suspend fun getReservationMaterials(reservationId: String): Result<List<ReservationMaterialLine>>
    suspend fun addMaterial(input: AddMaterialInput): Result<Unit>
    suspend fun removeMaterial(id: String): Result<Unit>

    suspend fun getCloseoutData(reservationId: String): Result<CloseoutPreview>
    suspend fun closeJob(input: CloseJobInput): Result<Unit>

    /** @return id de liquidación/cancelación si el RPC lo devuelve */
    suspend fun cancelJobFinancial(input: CancelJobFinancialInput): Result<String>
}
