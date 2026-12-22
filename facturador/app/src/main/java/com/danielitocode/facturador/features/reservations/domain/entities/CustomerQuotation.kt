package com.danielitocode.facturador.features.reservations.domain.entities

import java.math.BigDecimal

data class CustomerQuotationLine(
    val productId: String?,
    val description: String,
    val quantity: BigDecimal,
    val unit: String,
    val unitPrice: BigDecimal,
    val notes: String = ""
) {
    val total: BigDecimal get() = quantity.multiply(unitPrice)
}

data class CustomerQuotation(
    val reservationId: String,
    val recipient: String,
    val includesBreakdown: Boolean,
    val laborAmount: BigDecimal,
    val lines: List<CustomerQuotationLine>,
    val updatedAt: String? = null,
    val sharedAt: String? = null,
    val sharedVia: String? = null
) {
    val materialsTotal: BigDecimal
        get() = lines.fold(BigDecimal.ZERO) { total, line -> total.add(line.total) }

    val total: BigDecimal get() = laborAmount.add(materialsTotal)

    fun toJson(): kotlinx.serialization.json.JsonObject =
        kotlinx.serialization.json.buildJsonObject {
            put("schema_version", kotlinx.serialization.json.JsonPrimitive(1))
            put("reservation_id", kotlinx.serialization.json.JsonPrimitive(reservationId))
            put("labor_amount", kotlinx.serialization.json.JsonPrimitive(laborAmount.toPlainString()))
            put("lines", kotlinx.serialization.json.buildJsonArray {
                lines.forEach { line ->
                    add(kotlinx.serialization.json.buildJsonObject {
                        put("product_id", line.productId?.let { kotlinx.serialization.json.JsonPrimitive(it) }
                            ?: kotlinx.serialization.json.JsonNull)
                        put("description", kotlinx.serialization.json.JsonPrimitive(line.description))
                        put("quantity", kotlinx.serialization.json.JsonPrimitive(line.quantity.toPlainString()))
                        put("unit", kotlinx.serialization.json.JsonPrimitive(line.unit))
                        put("unit_price", kotlinx.serialization.json.JsonPrimitive(line.unitPrice.toPlainString()))
                        put("notes", kotlinx.serialization.json.JsonPrimitive(line.notes))
                    })
                }
            })
        }
}
