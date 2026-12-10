package com.danielitocode.facturador.features.finance.data.mapper

import com.danielitocode.facturador.features.finance.data.dto.FinancialOperationDto
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperationStatus
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperationType

fun FinancialOperationDto.toDomain(): FinancialOperation = FinancialOperation(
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
