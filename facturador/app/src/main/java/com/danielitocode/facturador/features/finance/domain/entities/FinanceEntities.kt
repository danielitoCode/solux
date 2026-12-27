package com.danielitocode.facturador.features.finance.domain.entities

enum class FinancialOperationType {
    CUSTOMER_CHARGE,
    CUSTOMER_PAYMENT,
    CUSTOMER_REFUND,
    OTHER;

    fun toDb(): String = when (this) {
        CUSTOMER_CHARGE -> "customer_charge"
        CUSTOMER_PAYMENT -> "customer_payment"
        CUSTOMER_REFUND -> "customer_refund"
        OTHER -> "other"
    }

    companion object {
        fun fromDb(raw: String): FinancialOperationType = when (raw.lowercase()) {
            "customer_charge" -> CUSTOMER_CHARGE
            "customer_payment" -> CUSTOMER_PAYMENT
            "customer_refund" -> CUSTOMER_REFUND
            else -> OTHER
        }
    }
}

enum class FinancialOperationStatus {
    DRAFT,
    POSTED,
    REVERSED;

    companion object {
        fun fromDb(raw: String): FinancialOperationStatus = when (raw.lowercase()) {
            "draft" -> DRAFT
            "reversed" -> REVERSED
            else -> POSTED
        }
    }
}

data class FinancialOperation(
    val id: String,
    val operationKey: String,
    val operationType: FinancialOperationType,
    val status: FinancialOperationStatus,
    val amount: Double,
    val currency: String = "USD",
    val occurredAt: String,
    val reservationId: String? = null,
    val category: String = "",
    val description: String,
    val documentReference: String? = null,
    val relatedOperationId: String? = null,
    val createdAt: String = ""
)

/** Cargo a cliente con saldo pendiente (charge − payments). */
data class CustomerCharge(
    val operation: FinancialOperation,
    val paidAmount: Double,
    val trackingCode: String? = null,
    val customerName: String? = null
) {
    val outstanding: Double get() = (operation.amount - paidAmount).coerceAtLeast(0.0)
    val isFullyPaid: Boolean get() = outstanding <= 0.01
    val isPartiallyPaid: Boolean get() = paidAmount > 0.0 && !isFullyPaid
}

data class RecordPaymentInput(
    val chargeOperationId: String,
    val amount: Double,
    val description: String = "Cobro de cliente",
    val documentReference: String? = null,
    val operationKey: String
)
