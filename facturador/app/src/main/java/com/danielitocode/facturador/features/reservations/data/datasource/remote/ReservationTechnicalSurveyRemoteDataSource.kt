package com.danielitocode.facturador.features.reservations.data.datasource.remote

import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ReservationTechnicalSurveyRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun fetch(reservationId: String): JsonObject? {
        clientProvider.assertConfigured()
        return client.from("reservation_technical_surveys")
            .select { filter { eq("reservation_id", reservationId) } }
            .decodeList<JsonObject>()
            .firstOrNull()
    }

    suspend fun save(reservationId: String, surveyData: JsonObject): String {
        clientProvider.assertConfigured()
        return client.postgrest.rpc(
            function = "save_reservation_technical_survey",
            parameters = buildJsonObject {
                put("p_reservation_id", reservationId)
                put("p_survey_data", surveyData)
            }
        ).decodeAs<String>()
    }
}