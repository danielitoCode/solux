package com.danielitocode.facturador.infrastructure.cache

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Tablas exclusivas de previsión. No comparten almacenamiento con
 * cached_reservation_materials, que representa materiales reales registrados.
 * BigDecimal se persiste como TEXT para conservar precisión y escala.
 */
@Entity(
    tableName = "labor_estimates",
    indices = [Index(value = ["reservationId"])]
)
data class LaborEstimateEntity(
    @PrimaryKey val id: String,
    val reservationId: String,
    val panelCount: Int,
    val panelInstallationAmount: String,
    val baseInstallationAmount: String,
    val roofAdjustmentPercent: String,
    val roofAdjustmentAmount: String,
    val backupInstallationPowerKw: String?,
    val backupInstallationAmount: String,
    val groundingAmount: String,
    val calculatedCost: String,
    val originalAmount: String,
    val discountAmount: String,
    val finalAmount: String,
    val policyVersion: String,
    val createdBy: String
)

@Entity(
    tableName = "reservation_consumable_estimates",
    indices = [Index(value = ["reservationId"])]
)
data class ConsumableEstimateEntity(
    @PrimaryKey val id: String,
    val reservationId: String,
    val productId: String?,
    val description: String,
    val quantity: String,
    val unit: String,
    val estimatedUnitCost: String,
    val notes: String
)

@Entity(
    tableName = "customer_provided_materials",
    indices = [
        Index(value = ["reservationId"]),
        Index(value = ["consumableEstimateId"])
    ]
)
data class CustomerProvidedMaterialEntity(
    @PrimaryKey val id: String,
    val reservationId: String,
    val consumableEstimateId: String?,
    val productId: String?,
    val description: String,
    val quantity: String,
    val unit: String,
    val recordedBy: String,
    val notes: String
)
