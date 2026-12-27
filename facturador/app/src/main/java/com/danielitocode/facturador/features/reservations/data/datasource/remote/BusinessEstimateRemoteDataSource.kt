package com.danielitocode.facturador.features.reservations.data.datasource.remote

import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class BusinessEstimateRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun fetch(reservationId: String): JsonObject {
        clientProvider.assertConfigured()
        return client.postgrest.rpc(
            function = "admin_get_business_estimate",
            parameters = buildJsonObject { put("p_reservation_id", reservationId) }
        ).decodeAs<JsonObject>()
    }

    suspend fun save(
        reservationId: String,
        labor: JsonElement?,
        consumables: kotlinx.serialization.json.JsonArray,
        customerMaterials: kotlinx.serialization.json.JsonArray,
        operationKey: String,
        expectedVersion: Long
    ): Long {
        clientProvider.assertConfigured()
        return client.postgrest.rpc(
            function = "admin_save_business_estimate_v2",
            parameters = buildJsonObject {
                put("p_reservation_id", reservationId)
                put("p_labor", labor ?: JsonNull)
                put("p_consumables", consumables)
                put("p_customer_materials", customerMaterials)
                put("p_operation_key", operationKey)
                put("p_expected_version", expectedVersion)
            }
        ).decodeAs<Long>()
    }
}
