package com.danielitocode.facturador.features.reservations.data.mapper

import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import com.danielitocode.facturador.infrastructure.cache.CachedConsumableProductEntity
import com.danielitocode.facturador.infrastructure.cache.CachedReservationEntity
import com.danielitocode.facturador.infrastructure.cache.CachedReservationMaterialEntity

fun Reservation.toCacheEntity(): CachedReservationEntity = CachedReservationEntity(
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
    status = status.toDb(),
    assignedTo = assignedTo,
    source = source,
    intent = intent,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun CachedReservationEntity.toDomain(): Reservation = Reservation(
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
    source = source,
    intent = intent,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ConsumableProduct.toCacheEntity(): CachedConsumableProductEntity =
    CachedConsumableProductEntity(
        id = id,
        name = name,
        sku = sku,
        category = category,
        unit = unit,
        defaultCost = defaultCost,
        defaultMarkupPercent = defaultMarkupPercent,
        isActive = isActive,
        isSupportMaterial = isSupportMaterial
    )

fun CachedConsumableProductEntity.toDomain(): ConsumableProduct = ConsumableProduct(
    id = id,
    name = name,
    sku = sku,
    category = category,
    unit = unit,
    defaultCost = defaultCost,
    defaultMarkupPercent = defaultMarkupPercent,
    isActive = isActive,
    isSupportMaterial = isSupportMaterial
)

fun ReservationMaterialLine.toCacheEntity(
    reservationId: String,
    pendingSync: Boolean = false
): CachedReservationMaterialEntity = CachedReservationMaterialEntity(
    id = id,
    reservationId = reservationId,
    productId = productId,
    productName = productName,
    unit = unit,
    quantity = quantity,
    unitCost = unitCost,
    adjustmentType = adjustmentType.toDb(),
    adjustmentPercent = adjustmentPercent,
    notes = notes,
    pendingSync = pendingSync
)

fun CachedReservationMaterialEntity.toDomain(): ReservationMaterialLine =
    ReservationMaterialLine(
        id = id,
        productId = productId,
        productName = productName,
        unit = unit,
        quantity = quantity,
        unitCost = unitCost,
        adjustmentType = AdjustmentType.fromDb(adjustmentType),
        adjustmentPercent = adjustmentPercent,
        notes = notes
    )
