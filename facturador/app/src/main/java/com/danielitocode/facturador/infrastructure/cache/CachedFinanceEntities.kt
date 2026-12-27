package com.danielitocode.facturador.infrastructure.cache

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** Cargo a cliente (customer_charge) con totales de cobro ya sumados. */
@Entity(
    tableName = "cached_customer_charges",
    indices = [Index(value = ["occurredAt"])]
)
data class CachedCustomerChargeEntity(
    @PrimaryKey val id: String,
    val operationKey: String,
    val status: String,
    val amount: Double,
    val currency: String,
    val occurredAt: String,
    val reservationId: String?,
    val category: String,
    val description: String,
    val documentReference: String?,
    val createdAt: String,
    val paidAmount: Double,
    val trackingCode: String?,
    val customerName: String?,
    val cachedAtMs: Long = System.currentTimeMillis()
)

/** Pagos (y otras ops) ligados a un cargo. */
@Entity(
    tableName = "cached_financial_operations",
    indices = [Index(value = ["relatedOperationId"]), Index(value = ["operationType"])]
)
data class CachedFinancialOperationEntity(
    @PrimaryKey val id: String,
    val operationKey: String,
    val operationType: String,
    val status: String,
    val amount: Double,
    val currency: String,
    val occurredAt: String,
    val reservationId: String?,
    val category: String,
    val description: String,
    val documentReference: String?,
    val relatedOperationId: String?,
    val createdAt: String,
    val pendingSync: Boolean = false,
    val cachedAtMs: Long = System.currentTimeMillis()
)
