package com.danielitocode.facturador.features.reservations.data.datasource.remote

import com.danielitocode.facturador.features.reservations.data.dto.CloseoutMaterialLineDto
import com.danielitocode.facturador.features.reservations.data.dto.CustomerProvidedMaterialDto
import com.danielitocode.facturador.features.reservations.data.dto.ConsumableProductDto
import com.danielitocode.facturador.features.reservations.data.dto.JobCloseoutDto
import com.danielitocode.facturador.features.reservations.data.dto.JobLaborDto
import com.danielitocode.facturador.features.reservations.data.dto.ReservationMaterialDto
import com.danielitocode.facturador.features.reservations.data.dto.ReservationDto
import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CancelJobFinancialInput
import com.danielitocode.facturador.features.reservations.domain.entities.CloseJobInput
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ReservationWorkRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun currentUserId(): String? {
        if (!clientProvider.isConfigured) return null
        return client.auth.currentUserOrNull()?.id
    }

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
        client.postgrest.rpc(
            function = "add_reservation_material",
            parameters = buildJsonObject {
                put("p_reservation_id", input.reservationId)
                put("p_product_id", input.productId)
                put("p_quantity", input.quantity)
                put("p_unit_cost", input.unitCost)
                put("p_adjustment_type", input.adjustmentType.toDb())
                put("p_adjustment_percent", input.adjustmentPercent)
                if (input.notes != null) put("p_notes", input.notes) else put("p_notes", JsonNull)
            }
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

    suspend fun getCustomerProvidedMaterials(reservationId: String): List<CustomerProvidedMaterialDto> {
        clientProvider.assertConfigured()
        return client
            .from("customer_provided_materials")
            .select {
                filter { eq("reservation_id", reservationId) }
                order("created_at", Order.ASCENDING)
            }
            .decodeList()
    }

    suspend fun getInvoiceReservation(reservationId: String): ReservationDto? {
        clientProvider.assertConfigured()
        return client.from("reservations").select {
            filter { eq("id", reservationId) }
        }.decodeSingleOrNull()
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

    suspend fun listConfirmedJobCloseouts(): List<JobCloseoutDto> {
        clientProvider.assertConfigured()
        return client.from("job_closeouts").select {
            order("closed_at", Order.DESCENDING)
        }.decodeList()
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
        client.postgrest.rpc(
            function = "close_reservation_job",
            parameters = buildJsonObject {
                put("p_operation_key", input.operationKey)
                put("p_reservation_id", input.reservationId)
                put("p_labor_charge", input.laborCharge)
                put("p_other_charge", input.otherCharge)
                if (input.notes != null) put("p_notes", input.notes) else put("p_notes", JsonNull)
                put("p_confirm_materials", input.materialsConfirmed)
                put("p_exchange_rate", input.exchangeRate)
                put("p_exchange_rate_at", input.exchangeRateAt)
                put("p_exchange_rate_source", input.exchangeRateSource)
            }
        )
    }

    suspend fun cancelJobFinancial(input: CancelJobFinancialInput): String {
        clientProvider.assertConfigured()
        val result = client.postgrest.rpc(
            function = "cancel_reservation_job",
            parameters = buildJsonObject {
                put("p_operation_key", input.operationKey)
                put("p_reservation_id", input.reservationId)
                put("p_customer_charge", input.customerCharge)
                put("p_reason", input.reason)
                if (input.notes != null) put("p_notes", input.notes) else put("p_notes", JsonNull)
            }
        )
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
