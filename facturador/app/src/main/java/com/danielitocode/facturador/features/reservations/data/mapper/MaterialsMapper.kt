package com.danielitocode.facturador.features.reservations.data.mapper

import com.danielitocode.facturador.features.reservations.data.dto.ConsumableProductDto
import com.danielitocode.facturador.features.reservations.data.dto.ReservationMaterialDto
import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine

fun ConsumableProductDto.toDomain(): ConsumableProduct = ConsumableProduct(
    id = id,
    name = name,
    sku = sku,
    category = category,
    unit = unit,
    defaultCost = defaultCost,
    maxReportedPrice = maxReportedPrice,
    defaultMarkupPercent = defaultMarkupPercent,
    isActive = isActive,
    isSupportMaterial = isSupportMaterial
)

fun ReservationMaterialDto.toDomain(): ReservationMaterialLine = ReservationMaterialLine(
    id = id,
    productId = productId,
    productName = productName,
    unit = unit,
    quantity = quantity,
    unitCost = unitCost,
    adjustmentType = AdjustmentType.fromDb(adjustmentType),
    adjustmentPercent = adjustmentPercent,
    notes = notes.orEmpty()
)
