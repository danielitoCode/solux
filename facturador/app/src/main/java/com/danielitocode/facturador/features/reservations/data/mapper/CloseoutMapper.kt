package com.danielitocode.facturador.features.reservations.data.mapper

import com.danielitocode.facturador.features.reservations.data.dto.CloseoutMaterialLineDto
import com.danielitocode.facturador.features.reservations.data.dto.CustomerProvidedMaterialDto
import com.danielitocode.facturador.features.reservations.data.dto.JobCloseoutDto
import com.danielitocode.facturador.features.reservations.data.dto.JobLaborDto
import com.danielitocode.facturador.features.reservations.data.dto.InvoiceReservationSnapshotDto
import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import java.math.BigDecimal
import com.danielitocode.facturador.features.reservations.domain.entities.JobCloseout
import com.danielitocode.facturador.features.reservations.domain.entities.JobLaborLine
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus

fun JobLaborDto.toDomain(): JobLaborLine = JobLaborLine(
    roleDescription = roleDescription,
    hours = hours,
    agreedAmount = agreedAmount,
    status = status
)

fun JobCloseoutDto.toDomain(): JobCloseout = JobCloseout(
    id = id,
    materialCost = materialCost,
    materialsCharge = materialsCharge,
    laborCost = laborCost,
    laborCharge = laborCharge,
    otherCharge = otherCharge,
    totalCharge = totalCharge,
    estimatedMargin = estimatedMargin,
    notes = notes.orEmpty(),
    closedAt = closedAt,
    materialsConfirmedBy = materialsConfirmedBy,
    materialsConfirmedAt = materialsConfirmedAt,
    materialCostUsd = materialCostUsd,
    materialsChargeUsd = materialsChargeUsd,
    exchangeRate = exchangeRate,
    exchangeRateAt = exchangeRateAt,
    exchangeRateSource = exchangeRateSource
)

fun CloseoutMaterialLineDto.toMaterialLine(): ReservationMaterialLine = ReservationMaterialLine(
    id = id.ifBlank { "${productName}_${unit}_${quantity}" },
    productId = productId,
    productName = productName,
    unit = unit,
    quantity = quantity,
    unitCost = unitCost,
    adjustmentType = AdjustmentType.fromDb(adjustmentType),
    adjustmentPercent = adjustmentPercent,
    notes = notes.orEmpty()
)

fun CustomerProvidedMaterialDto.toCustomerProvidedMaterial(): CustomerProvidedMaterial = CustomerProvidedMaterial(
    id = id,
    reservationId = reservationId,
    consumableEstimateId = consumableEstimateId,
    productId = productId,
    description = description,
    quantity = BigDecimal.valueOf(quantity),
    unit = unit,
    recordedBy = recordedBy,
    notes = notes.orEmpty()
)

fun InvoiceReservationSnapshotDto.toDomain(): Reservation = Reservation(
    id = id,
    trackingCode = trackingCode,
    customerName = customerName,
    customerEmail = customerEmail,
    customerPhone = customerPhone,
    serviceCategory = serviceCategory,
    preferredDate = preferredDate,
    preferredTimeSlot = preferredTimeSlot,
    address = address,
    notes = notes,
    status = ReservationStatus.fromDb(status),
    assignedTo = assignedTo,
    createdAt = createdAt,
    updatedAt = updatedAt
)
