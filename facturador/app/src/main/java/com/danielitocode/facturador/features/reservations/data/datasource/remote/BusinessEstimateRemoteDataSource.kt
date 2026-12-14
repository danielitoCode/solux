package com.danielitocode.facturador.features.reservations.data.datasource.remote

import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class BusinessEstimateRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun save(
        reservationId: String,
        labor: kotlinx.serialization.json.JsonElement?,
        consumables: kotlinx.serialization.json.JsonArray,
        customerMaterials: kotlinx.serialization.json.JsonArray
    ) {
        clientProvider.assertConfigured()
        client.postgrest.rpc(
            function = "admin_save_business_estimate",
            parameters = buildJsonObject {
                put("p_reservation_id", reservationId)
                put("p_labor", labor ?: JsonNull)
                put("p_consumables", consumables)
                put("p_customer_materials", customerMaterials)
            }
        )
    }
}
