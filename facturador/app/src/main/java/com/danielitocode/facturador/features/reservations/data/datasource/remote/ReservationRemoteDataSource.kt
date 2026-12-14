package com.danielitocode.facturador.features.reservations.data.datasource.remote

import com.danielitocode.facturador.features.reservations.data.dto.ReservationDto
import com.danielitocode.facturador.features.reservations.data.dto.OperationalUserDto
import com.danielitocode.facturador.features.reservations.data.dto.WorkAssignmentEventDto
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ReservationRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun currentUserId(): String? {
        if (!clientProvider.isConfigured) return null
        return client.auth.currentUserOrNull()?.id
    }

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
        // Consulta directa: RLS limita el trabajo al usuario asignado.
        return client
            .from("reservations")
            .select {
                filter { eq("tracking_code", code) }
            }
            .decodeSingleOrNull()
    }


    suspend fun listOperationalUsers(role: String): List<OperationalUserDto> {
        clientProvider.assertConfigured()
        return client.postgrest.rpc(
            function = "list_operational_users",
            parameters = buildJsonObject { put("p_operational_role", role) }
        ).decodeList()
    }

    suspend fun getWorkAssignmentHistory(reservationId: String): List<WorkAssignmentEventDto> {
        clientProvider.assertConfigured()
        return client.postgrest.rpc(
            function = "get_reservation_work_assignments",
            parameters = buildJsonObject { put("p_reservation_id", reservationId) }
        ).decodeList()
    }

    suspend fun assignEngineer(reservationId: String, engineerId: String?) {
        clientProvider.assertConfigured()
        client.postgrest.rpc(
            function = "admin_assign_reservation_engineer",
            parameters = buildJsonObject {
                put("p_reservation_id", reservationId)
                if (engineerId == null) put("p_engineer_id", kotlinx.serialization.json.JsonNull)
                else put("p_engineer_id", engineerId)
            }
        )
    }

    suspend fun setOperator(reservationId: String, operatorId: String, assigned: Boolean) {
        clientProvider.assertConfigured()
        client.postgrest.rpc(
            function = "engineer_set_reservation_operator",
            parameters = buildJsonObject {
                put("p_reservation_id", reservationId)
                put("p_operator_id", operatorId)
                put("p_assigned", assigned)
            }
        )
    }

    suspend fun createReservation(
        id: String,
        customerName: String,
        customerEmail: String,
        customerPhone: String,
        serviceCategory: String,
        preferredDate: String,
        preferredTimeSlot: String,
        address: String,
        notes: String?
    ): ReservationDto {
        clientProvider.assertConfigured()
        return client.postgrest.rpc(
            function = "admin_create_reservation",
            parameters = buildJsonObject {
                put("p_id", id)
                put("p_customer_name", customerName)
                put("p_customer_email", customerEmail)
                put("p_customer_phone", customerPhone)
                put("p_service_category", serviceCategory)
                put("p_preferred_date", preferredDate)
                put("p_preferred_time_slot", preferredTimeSlot)
                put("p_address", address)
                if (notes != null) put("p_notes", notes) else put("p_notes", kotlinx.serialization.json.JsonNull)
            }
        ).decodeAs<ReservationDto>()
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
