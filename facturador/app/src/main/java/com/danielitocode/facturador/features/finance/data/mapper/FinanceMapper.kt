package com.danielitocode.facturador.features.finance.data.mapper

import com.danielitocode.facturador.features.finance.data.dto.FinancialOperationDto
import com.danielitocode.facturador.features.finance.data.dto.FinancialSummaryDto
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperation
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperationStatus
import com.danielitocode.facturador.features.finance.domain.entities.FinancialOperationType
import com.danielitocode.facturador.features.finance.domain.entities.FinancialSummary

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

fun FinancialSummaryDto.toDomain(): FinancialSummary = FinancialSummary(
    salesGross = salesGross,
    managedSalesCommission = managedSalesCommission,
    customerCashIn = customerCashIn,
    customerRefunds = customerRefunds,
    operatingExpenses = operatingExpenses,
    inventoryPurchases = inventoryPurchases,
    laborAccrued = laborAccrued,
    employeeCashOut = employeeCashOut,
    estimatedCashFlow = estimatedCashFlow,
    unpaidCustomerCharges = unpaidCustomerCharges
)
