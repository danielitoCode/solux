package com.danielitocode.facturador.features.finance.data.datasource.remote

import com.danielitocode.facturador.features.finance.data.dto.FinancialOperationDto
import com.danielitocode.facturador.features.finance.data.dto.FinancialSummaryDto
import com.danielitocode.facturador.features.finance.data.dto.ReservationBriefDto
import com.danielitocode.facturador.features.finance.domain.entities.RecordPaymentInput
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import java.time.Instant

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
        val result = client.rpc(
            "record_customer_payment",
            mapOf(
                "p_operation_key" to input.operationKey,
                "p_charge_operation_id" to input.chargeOperationId,
                "p_amount" to input.amount,
                "p_description" to input.description,
                "p_document_reference" to input.documentReference
            )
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
        val params = buildMap<String, String> {
            if (from != null) put("p_from", from.toString())
            if (to != null) put("p_to", to.toString())
        }
        val rows = client.rpc("get_financial_summary", params).decodeList<FinancialSummaryDto>()
        return rows.firstOrNull()
            ?: FinancialSummaryDto()
    }
}
