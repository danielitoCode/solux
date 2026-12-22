package com.danielitocode.facturador.features.reservations.data.datasource.remote

import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class CustomerQuotationRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun fetch(reservationId: String): JsonObject? {
        clientProvider.assertConfigured()
        return client.from("reservation_quotations")
            .select {
                filter { eq("reservation_id", reservationId) }
            }
            .decodeList<JsonObject>()
            .firstOrNull()
    }

    suspend fun save(
        reservationId: String,
        quotationData: JsonObject,
        includesBreakdown: Boolean,
        recipient: String
    ): String {
        clientProvider.assertConfigured()
        return client.postgrest.rpc(
            function = "save_reservation_quotation",
            parameters = buildJsonObject {
                put("p_reservation_id", reservationId)
                put("p_quotation_data", quotationData)
                put("p_includes_breakdown", includesBreakdown)
                put("p_recipient", recipient)
            }
        ).decodeAs<String>()
    }

    suspend fun recordShare(reservationId: String, channel: String, recipient: String): String {
        clientProvider.assertConfigured()
        return client.postgrest.rpc(
            function = "record_reservation_quotation_share",
            parameters = buildJsonObject {
                put("p_reservation_id", reservationId)
                put("p_channel", channel)
                put("p_recipient", recipient)
            }
        ).decodeAs<String>()
    }
}
