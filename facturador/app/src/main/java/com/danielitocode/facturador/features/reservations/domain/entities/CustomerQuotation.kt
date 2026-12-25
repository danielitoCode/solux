package com.danielitocode.facturador.features.reservations.domain.entities

import java.math.BigDecimal

data class CustomerQuotationLine(
    val productId: String?,
    val description: String,
    val quantity: BigDecimal,
    val unit: String,
    val unitPrice: BigDecimal,
    val notes: String = "",
    val currency: String = "CUP"
) {
    val total: BigDecimal get() = quantity.multiply(unitPrice)
}

data class CustomerQuotation(
    val reservationId: String,
    val recipient: String,
    val includesBreakdown: Boolean,
    val laborAmount: BigDecimal,
    val lines: List<CustomerQuotationLine>,
    val exchangeRate: BigDecimal? = null,
    val exchangeRateAt: String? = null,
    val exchangeRateSource: String? = null,
    val updatedAt: String? = null,
    val sharedAt: String? = null,
    val sharedVia: String? = null
) {
    val materialsTotalCup: BigDecimal
        get() = lines.filter { it.currency == "CUP" }.fold(BigDecimal.ZERO) { total, line -> total.add(line.total) }

    val materialsTotalUsd: BigDecimal
        get() {
            val usdLines = lines.filter { it.currency == "USD" }
                .fold(BigDecimal.ZERO) { total, line -> total.add(line.total) }
            val cupInUsd = exchangeRate?.takeIf { it > BigDecimal.ZERO }?.let {
                materialsTotalCup.divide(it, 2, java.math.RoundingMode.HALF_UP)
            } ?: BigDecimal.ZERO
            return usdLines.add(cupInUsd)
        }

    val materialsTotal: BigDecimal
        get() = materialsTotalCup

    val total: BigDecimal get() = laborAmount.add(materialsTotalUsd)

    fun toJson(): kotlinx.serialization.json.JsonObject =
        kotlinx.serialization.json.buildJsonObject {
            put("schema_version", kotlinx.serialization.json.JsonPrimitive(1))
            put("reservation_id", kotlinx.serialization.json.JsonPrimitive(reservationId))
            put("labor_amount", kotlinx.serialization.json.JsonPrimitive(laborAmount.toPlainString()))
            put("labor_currency", kotlinx.serialization.json.JsonPrimitive("USD"))
            put("exchange_rate", exchangeRate?.let { kotlinx.serialization.json.JsonPrimitive(it.toPlainString()) } ?: kotlinx.serialization.json.JsonNull)
            put("exchange_rate_at", exchangeRateAt?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull)
            put("exchange_rate_source", exchangeRateSource?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull)
            put("lines", kotlinx.serialization.json.buildJsonArray {
                lines.forEach { line ->
                    add(kotlinx.serialization.json.buildJsonObject {
                        put("product_id", line.productId?.let { kotlinx.serialization.json.JsonPrimitive(it) }
                            ?: kotlinx.serialization.json.JsonNull)
                        put("description", kotlinx.serialization.json.JsonPrimitive(line.description))
                        put("quantity", kotlinx.serialization.json.JsonPrimitive(line.quantity.toPlainString()))
                        put("unit", kotlinx.serialization.json.JsonPrimitive(line.unit))
                        put("unit_price", kotlinx.serialization.json.JsonPrimitive(line.unitPrice.toPlainString()))
                        put("currency", kotlinx.serialization.json.JsonPrimitive(line.currency))
                        put("notes", kotlinx.serialization.json.JsonPrimitive(line.notes))
                    })
                }
            })
        }
}
