package com.danielitocode.facturador.features.reservations.data.datasource.remote

import com.danielitocode.facturador.features.reservations.data.dto.ConsumableProductDto
import com.danielitocode.facturador.features.reservations.data.dto.ReservationMaterialDto
import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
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
}
