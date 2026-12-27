package com.danielitocode.facturador.features.finance.data.datasource.remote

import com.danielitocode.facturador.features.finance.data.dto.FinancialOperationDto
import com.danielitocode.facturador.features.finance.data.dto.FinancialSummaryDto
import com.danielitocode.facturador.features.finance.data.dto.ReservationBriefDto
import com.danielitocode.facturador.features.finance.domain.entities.RecordPaymentInput
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import java.time.Instant
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class FinanceRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun listCustomerCharges(): List<FinancialOperationDto> {
        clientProvider.assertConfigured()
        return client
            .from("financial_operations")
            .select {
                filter {
                    eq("operation_type", "customer_charge")
                    eq("status", "posted")
                }
                order("occurred_at", Order.DESCENDING)
            }
            .decodeList()
    }

    suspend fun getOperation(id: String): FinancialOperationDto? {
        clientProvider.assertConfigured()
        return client
            .from("financial_operations")
            .select {
                filter { eq("id", id) }
            }
            .decodeSingleOrNull()
    }

    suspend fun listPaymentsForCharge(chargeId: String): List<FinancialOperationDto> {
        clientProvider.assertConfigured()
        return client
            .from("financial_operations")
            .select {
                filter {
                    eq("related_operation_id", chargeId)
                    eq("operation_type", "customer_payment")
                    eq("status", "posted")
                }
                order("occurred_at", Order.DESCENDING)
            }
            .decodeList()
    }

    suspend fun getReservationsBrief(ids: List<String>): List<ReservationBriefDto> {
        if (ids.isEmpty()) return emptyList()
        clientProvider.assertConfigured()
        return client
            .from("reservations")
            .select {
                filter { isIn("id", ids) }
            }
            .decodeList()
    }

    suspend fun recordCustomerPayment(input: RecordPaymentInput): String {
        clientProvider.assertConfigured()
        val params = buildJsonObject {
            put("p_operation_key", input.operationKey)
            put("p_charge_operation_id", input.chargeOperationId)
            put("p_amount", input.amount)
            put("p_description", input.description)
            put("p_document_reference", input.documentReference)
        }
        val result = client.postgrest.rpc(
            function = "record_customer_payment",
            parameters = params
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

    /**
     * Defaults del RPC: inicio de mes → now. Si from/to son null, no se envían params
     * y Postgres usa los defaults de la función.
     */
    suspend fun getFinancialSummary(from: Instant?, to: Instant?): FinancialSummaryDto {
        clientProvider.assertConfigured()
        val params = buildJsonObject {
            if (from != null) put("p_from", from.toString())
            if (to != null) put("p_to", to.toString())
        }
        val rows = client.postgrest.rpc(
            function = "get_financial_summary",
            parameters = params
        ).decodeList<FinancialSummaryDto>()
        return rows.firstOrNull() ?: FinancialSummaryDto()
    }
}
