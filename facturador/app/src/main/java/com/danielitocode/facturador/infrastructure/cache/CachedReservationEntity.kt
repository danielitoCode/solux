package com.danielitocode.facturador.infrastructure.cache

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "cached_reservations",
    indices = [Index(value = ["status"]), Index(value = ["updatedAt"])]
)
data class CachedReservationEntity(
    @PrimaryKey val id: String,
    val trackingCode: String,
    val customerName: String,
    val customerEmail: String,
    val customerPhone: String,
    val serviceCategory: String,
    val preferredDate: String,
    val preferredTimeSlot: String,
    val address: String,
    val notes: String?,
    val status: String,
    val assignedTo: String?,
    val accessUserId: String? = null,
    val source: String,
    val intent: String,
    val createdAt: String,
    val updatedAt: String,
    val cachedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_consumable_products")
data class CachedConsumableProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sku: String?,
    val category: String,
    val unit: String,
    val defaultCost: Double,
    val defaultMarkupPercent: Double,
    val isActive: Boolean,
    val isSupportMaterial: Boolean = false,
    val cachedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cached_reservation_materials",
    indices = [Index(value = ["reservationId"])]
)
data class CachedReservationMaterialEntity(
    @PrimaryKey val id: String,
    val reservationId: String,
    val productId: String?,
    val productName: String,
    val unit: String,
    val quantity: Double,
    val unitCost: Double,
    val adjustmentType: String,
    val adjustmentPercent: Double,
    val notes: String,
    /** true = línea local aún no confirmada en servidor */
    val pendingSync: Boolean = false,
    val accessUserId: String? = null,
    val cachedAtMs: Long = System.currentTimeMillis()
)


@Entity(
    tableName = "cached_reservation_work_access",
    primaryKeys = ["reservationId", "accessUserId"]
)
data class CachedReservationWorkAccessEntity(
    val reservationId: String,
    val accessUserId: String,
    val engineerId: String?,
    /** UUIDs separados por coma; IDs UUID no contienen comas. */
    val activeOperatorIds: String,
    val cachedAtMs: Long = System.currentTimeMillis()
)
