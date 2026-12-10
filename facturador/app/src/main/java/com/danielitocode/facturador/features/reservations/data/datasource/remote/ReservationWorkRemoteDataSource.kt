package com.danielitocode.facturador.features.reservations.data.datasource.remote

import com.danielitocode.facturador.features.reservations.data.dto.CloseoutMaterialLineDto
import com.danielitocode.facturador.features.reservations.data.dto.ConsumableProductDto
import com.danielitocode.facturador.features.reservations.data.dto.JobCloseoutDto
import com.danielitocode.facturador.features.reservations.data.dto.JobLaborDto
import com.danielitocode.facturador.features.reservations.data.dto.ReservationMaterialDto
import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CancelJobFinancialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseJobInput
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc

class ReservationWorkRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun getMaterialsProducts(): List<ConsumableProductDto> {
        clientProvider.assertConfigured()
        return client
            .from("consumable_products")
            .select {
                filter { eq("is_active", true) }
                order("name", Order.ASCENDING)
            }
            .decodeList()
    }

    suspend fun getReservationMaterials(reservationId: String): List<ReservationMaterialDto> {
        clientProvider.assertConfigured()
        return client
            .from("reservation_materials")
            .select {
                filter { eq("reservation_id", reservationId) }
                order("created_at", Order.ASCENDING)
            }
            .decodeList()
    }

    suspend fun addMaterial(input: AddMaterialInput) {
        clientProvider.assertConfigured()
        client.rpc(
            "add_reservation_material",
            mapOf(
                "p_reservation_id" to input.reservationId,
                "p_product_id" to input.productId,
                "p_quantity" to input.quantity,
                "p_unit_cost" to input.unitCost,
                "p_adjustment_type" to input.adjustmentType.toDb(),
                "p_adjustment_percent" to input.adjustmentPercent,
                "p_notes" to input.notes
            )
        )
    }

    suspend fun removeMaterial(id: String) {
        clientProvider.assertConfigured()
        client.from("reservation_materials").delete {
            filter { eq("id", id) }
        }
    }

    suspend fun getCloseoutMaterials(reservationId: String): List<CloseoutMaterialLineDto> {
        clientProvider.assertConfigured()
        return client
            .from("reservation_materials")
            .select {
                filter { eq("reservation_id", reservationId) }
            }
            .decodeList()
    }

    suspend fun getJobLabor(reservationId: String): List<JobLaborDto> {
        clientProvider.assertConfigured()
        return client
            .from("job_labor")
            .select {
                filter { eq("reservation_id", reservationId) }
            }
            .decodeList()
    }

    suspend fun getJobCloseout(reservationId: String): JobCloseoutDto? {
        clientProvider.assertConfigured()
        return client
            .from("job_closeouts")
            .select {
                filter { eq("reservation_id", reservationId) }
            }
            .decodeSingleOrNull()
    }

    suspend fun closeJob(input: CloseJobInput) {
        clientProvider.assertConfigured()
        client.rpc(
            "close_reservation_job",
            mapOf(
                "p_operation_key" to input.operationKey,
                "p_reservation_id" to input.reservationId,
                "p_labor_charge" to input.laborCharge,
                "p_other_charge" to input.otherCharge,
                "p_notes" to input.notes
            )
        )
    }

    suspend fun cancelJobFinancial(input: CancelJobFinancialInput): String {
        clientProvider.assertConfigured()
        val result = client.rpc(
            "cancel_reservation_job",
            mapOf(
                "p_operation_key" to input.operationKey,
                "p_reservation_id" to input.reservationId,
                "p_customer_charge" to input.customerCharge,
                "p_reason" to input.reason,
                "p_notes" to input.notes
            )
        )
        // RPC puede devolver uuid / text / null según versión SQL
        return try {
            result.decodeAs<String>()
        } catch (_: Exception) {
            try {
                result.decodeAs<java.util.UUID>().toString()
            } catch (_: Exception) {
                input.operationKey
            }
        }
    }
}
