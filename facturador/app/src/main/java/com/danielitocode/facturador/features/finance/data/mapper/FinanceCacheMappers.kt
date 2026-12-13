package com.danielitocode.facturador.features.finance.data.mapper

import com.danielitocode.facturador.features.finance.domain.entities.CustomerCharge
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperationStatus
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperationType
import com.danielitocode.facturador.infrastructure.cache.CachedCustomerChargeEntity
import com.danielitocode.facturador.infrastructure.cache.CachedFinancialOperationEntity

fun CustomerCharge.toCacheEntity(): CachedCustomerChargeEntity = CachedCustomerChargeEntity(
    id = operation.id,
    operationKey = operation.operationKey,
    status = operation.status.name.lowercase(),
    amount = operation.amount,
    currency = operation.currency,
    occurredAt = operation.occurredAt,
    reservationId = operation.reservationId,
    category = operation.category,
    description = operation.description,
    documentReference = operation.documentReference,
    createdAt = operation.createdAt,
    paidAmount = paidAmount,
    trackingCode = trackingCode,
    customerName = customerName
)

fun CachedCustomerChargeEntity.toDomain(): CustomerCharge = CustomerCharge(
    operation = FinancialOperation(
        id = id,
        operationKey = operationKey,
        operationType = FinancialOperationType.CUSTOMER_CHARGE,
        status = FinancialOperationStatus.fromDb(status),
        amount = amount,
        currency = currency,
        occurredAt = occurredAt,
        reservationId = reservationId,
        category = category,
        description = description,
        documentReference = documentReference,
        relatedOperationId = null,
        createdAt = createdAt
    ),
    paidAmount = paidAmount,
    trackingCode = trackingCode,
    customerName = customerName
)

fun FinancialOperation.toCacheEntity(
    pendingSync: Boolean = false
): CachedFinancialOperationEntity = CachedFinancialOperationEntity(
    id = id,
    operationKey = operationKey,
    operationType = operationType.toDb(),
    status = status.name.lowercase(),
    amount = amount,
    currency = currency,
    occurredAt = occurredAt,
    reservationId = reservationId,
    category = category,
    description = description,
    documentReference = documentReference,
    relatedOperationId = relatedOperationId,
    createdAt = createdAt,
    pendingSync = pendingSync
)

fun CachedFinancialOperationEntity.toDomain(): FinancialOperation = FinancialOperation(
    id = id,
    operationKey = operationKey,
    operationType = FinancialOperationType.fromDb(operationType),
    status = FinancialOperationStatus.fromDb(status),
    amount = amount,
    currency = currency,
    occurredAt = occurredAt,
    reservationId = reservationId,
    category = category,
    description = description,
    documentReference = documentReference,
    relatedOperationId = relatedOperationId,
    createdAt = createdAt
)
