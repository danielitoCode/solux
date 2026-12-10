package com.danielitocode.facturador.features.reservations.data.datasource.remote

import com.danielitocode.facturador.features.reservations.data.dto.ReservationDto
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc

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
            val data = client.rpc(
                "get_reservation_by_tracking",
                mapOf("p_code" to code)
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
        return client
            .from("reservations")
            .update({
                set("status", status.toDb())
            }) {
                filter { eq("id", id) }
                select()
            }
            .decodeSingle()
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
