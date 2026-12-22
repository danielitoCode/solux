package com.danielitocode.facturador.features.reservations.data.repository

import com.danielitocode.facturador.features.reservations.data.datasource.remote.CustomerQuotationRemoteDataSource
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerQuotation
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerQuotationLine
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal

class CustomerQuotationRepository(
    private val remote: CustomerQuotationRemoteDataSource
) {
    suspend fun get(reservationId: String): CustomerQuotation? {
        val row = remote.fetch(reservationId) ?: return null
        val data = row["quotation_data"]?.jsonObject ?: return null
        val lines = data["lines"]?.jsonArray.orEmpty().map { element ->
            val item = element.jsonObject
            CustomerQuotationLine(
                productId = item["product_id"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content,
                description = item.getValue("description").jsonPrimitive.content,
                quantity = item.getValue("quantity").jsonPrimitive.content.toBigDecimal(),
                unit = item.getValue("unit").jsonPrimitive.content,
                unitPrice = item.getValue("unit_price").jsonPrimitive.content.toBigDecimal(),
                notes = item["notes"]?.jsonPrimitive?.content.orEmpty(),
                currency = item["currency"]?.jsonPrimitive?.content ?: "USD"
            )
        }
        return CustomerQuotation(
            reservationId = reservationId,
            recipient = row["recipient"]?.let { if (it is JsonNull) "" else it.jsonPrimitive.content }.orEmpty(),
            includesBreakdown = row["includes_breakdown"]?.jsonPrimitive?.content?.toBoolean() ?: false,
            laborAmount = data["labor_amount"]?.jsonPrimitive?.content?.toBigDecimal() ?: BigDecimal.ZERO,
            lines = lines,
            exchangeRate = data["exchange_rate"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content?.toBigDecimal(),
            exchangeRateAt = data["exchange_rate_at"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content,
            exchangeRateSource = data["exchange_rate_source"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content,
            updatedAt = row["updated_at"]?.jsonPrimitive?.content,
            sharedAt = row["shared_at"]?.let { if (it is JsonNull) null else it.jsonPrimitive.content },
            sharedVia = row["last_shared_via"]?.let { if (it is JsonNull) null else it.jsonPrimitive.content }
        )
    }

    suspend fun save(quotation: CustomerQuotation): String =
        remote.save(
            reservationId = quotation.reservationId,
            quotationData = quotation.toJson(),
            includesBreakdown = quotation.includesBreakdown,
            recipient = quotation.recipient
        )

    suspend fun recordShare(reservationId: String, channel: String, recipient: String): String =
        remote.recordShare(reservationId, channel, recipient)
}
