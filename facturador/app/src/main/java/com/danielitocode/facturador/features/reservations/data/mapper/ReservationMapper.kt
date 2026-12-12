package com.danielitocode.facturador.features.reservations.data.mapper

import com.danielitocode.facturador.features.reservations.data.dto.ReservationDto
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus

fun ReservationDto.toDomain(): Reservation = Reservation(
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
    source = source?.trim()?.ifBlank { null } ?: "direct",
    intent = intent?.trim()?.ifBlank { null } ?: "install",
    createdAt = createdAt,
    updatedAt = updatedAt
)
