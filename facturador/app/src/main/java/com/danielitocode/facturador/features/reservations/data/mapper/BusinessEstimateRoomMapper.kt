package com.danielitocode.facturador.features.reservations.data.mapper

import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableEstimate
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.LaborEstimate
import com.danielitocode.facturador.infrastructure.cache.ConsumableEstimateEntity
import com.danielitocode.facturador.infrastructure.cache.CustomerProvidedMaterialEntity
import com.danielitocode.facturador.infrastructure.cache.LaborEstimateEntity
import java.math.BigDecimal

fun LaborEstimate.toRoomEntity() = LaborEstimateEntity(
    id = id,
    reservationId = reservationId,
    panelCount = panelCount,
    panelInstallationAmount = panelInstallationAmount.toString(),
    baseInstallationAmount = baseInstallationAmount.toString(),
    roofAdjustmentPercent = roofAdjustmentPercent.toString(),
    roofAdjustmentAmount = roofAdjustmentAmount.toString(),
    backupInstallationPowerKw = backupInstallationPowerKw?.toString(),
    backupInstallationAmount = backupInstallationAmount.toString(),
    groundingAmount = groundingAmount.toString(),
    calculatedCost = calculatedCost.toString(),
    originalAmount = originalAmount.toString(),
    discountAmount = discountAmount.toString(),
    finalAmount = finalAmount.toString(),
    policyVersion = policyVersion,
    createdBy = createdBy
)

fun LaborEstimateEntity.toDomain() = LaborEstimate(
    id = id,
    reservationId = reservationId,
    panelCount = panelCount,
    panelInstallationAmount = BigDecimal(panelInstallationAmount),
    baseInstallationAmount = BigDecimal(baseInstallationAmount),
    roofAdjustmentPercent = BigDecimal(roofAdjustmentPercent),
    roofAdjustmentAmount = BigDecimal(roofAdjustmentAmount),
    backupInstallationPowerKw = backupInstallationPowerKw?.let(::BigDecimal),
    backupInstallationAmount = BigDecimal(backupInstallationAmount),
    groundingAmount = BigDecimal(groundingAmount),
    calculatedCost = BigDecimal(calculatedCost),
    originalAmount = BigDecimal(originalAmount),
    discountAmount = BigDecimal(discountAmount),
    finalAmount = BigDecimal(finalAmount),
    policyVersion = policyVersion,
    createdBy = createdBy
)

fun ConsumableEstimate.toRoomEntity() = ConsumableEstimateEntity(
    id = id,
    reservationId = reservationId,
    productId = productId,
    description = description,
    quantity = quantity.toString(),
    unit = unit,
    estimatedUnitCost = estimatedUnitCost.toString(),
    notes = notes
)

fun ConsumableEstimateEntity.toDomain() = ConsumableEstimate(
    id = id,
    reservationId = reservationId,
    productId = productId,
    description = description,
    quantity = BigDecimal(quantity),
    unit = unit,
    estimatedUnitCost = BigDecimal(estimatedUnitCost),
    notes = notes
)

fun CustomerProvidedMaterial.toRoomEntity() = CustomerProvidedMaterialEntity(
    id = id,
    reservationId = reservationId,
    consumableEstimateId = consumableEstimateId,
    productId = productId,
    description = description,
    quantity = quantity.toString(),
    unit = unit,
    recordedBy = recordedBy,
    notes = notes
)

fun CustomerProvidedMaterialEntity.toDomain() = CustomerProvidedMaterial(
    id = id,
    reservationId = reservationId,
    consumableEstimateId = consumableEstimateId,
    productId = productId,
    description = description,
    quantity = BigDecimal(quantity),
    unit = unit,
    recordedBy = recordedBy,
    notes = notes
)
