package com.danielitocode.facturador.features.finance.data.datasource.remote

import com.danielitocode.facturador.features.finance.data.dto.FinancialOperationDto
import com.danielitocode.facturador.features.finance.data.dto.ReservationBriefDto
import com.danielitocode.facturador.features.finance.domain.entities.RecordPaymentInput
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc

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
}
