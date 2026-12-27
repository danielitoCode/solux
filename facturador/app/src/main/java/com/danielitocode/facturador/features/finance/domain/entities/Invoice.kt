package com.danielitocode.facturador.features.finance.domain.entities

enum class InvoiceStatus {
    DRAFT,
    ISSUED,
    PARTIALLY_PAID,
    PAID,
    CANCELLED
}

data class InvoiceLine(
    val id: String,
    val description: String,
    val quantity: Double,
    val unitPrice: Double,
    val catalogItemId: String? = null
) {
    val lineTotal: Double get() = quantity * unitPrice
}

data class Invoice(
    val id: String,
    val reservationId: String?,
    val trackingCode: String?,
    val clientName: String,
    val status: InvoiceStatus,
    val lines: List<InvoiceLine>,
    val subtotal: Double,
    val tax: Double,
    val total: Double,
    val notes: String? = null,
    val issuedAt: String? = null,
    val paidAt: String? = null,
    val createdAt: String,
    val updatedAt: String
)

/** Financial closeout of a job — only path to COMPLETED in reservations. */
data class JobCloseout(
    val reservationId: String,
    val materialsCost: Double,
    val laborCost: Double,
    val otherCosts: Double,
    val totalCharged: Double,
    val paymentMethod: String?,
    val notes: String? = null
)
