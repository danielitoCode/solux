package com.danielitocode.facturador.features.reservations.data.datasource.remote

import com.danielitocode.facturador.features.reservations.data.dto.ReservationDto
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ReservationRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun listAll(): List<ReservationDto> {
        clientProvider.assertConfigured()
        return client
            .from("reservations")
            .select {
                order("created_at", Order.DESCENDING)
            }
            .decodeList()
    }

    suspend fun getById(id: String): ReservationDto? {
        clientProvider.assertConfigured()
        return client
            .from("reservations")
            .select {
                filter { eq("id", id) }
            }
            .decodeSingleOrNull()
    }

    suspend fun getByTrackingCode(code: String): ReservationDto? {
        clientProvider.assertConfigured()
        return try {
            val data = client.postgrest.rpc(
                function = "get_reservation_by_tracking",
                parameters = buildJsonObject { put("p_code", code) }
            ).decodeList<ReservationDto>()
            data.firstOrNull()
        } catch (_: Exception) {
            client
                .from("reservations")
                .select {
                    filter { eq("tracking_code", code) }
                }
                .decodeSingleOrNull()
        }
    }

    suspend fun updateStatus(id: String, status: ReservationStatus): ReservationDto {
        clientProvider.assertConfigured()
        return client.postgrest.rpc(
            function = "admin_update_reservation_status",
            parameters = buildJsonObject {
                put("p_reservation_id", id)
                put("p_status", status.toDb())
            }
        ).decodeAs<ReservationDto>()
    }

    suspend fun updateFields(
        id: String,
        fields: Map<String, Any?>
    ): ReservationDto {
        clientProvider.assertConfigured()
        return client
            .from("reservations")
            .update({
                fields.forEach { (key, value) ->
                    if (value != null) set(key, value)
                }
            }) {
                filter { eq("id", id) }
                select()
            }
            .decodeSingle()
    }
}
