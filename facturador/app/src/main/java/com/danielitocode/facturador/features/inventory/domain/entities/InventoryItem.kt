package com.danielitocode.facturador.features.inventory.domain.entities

data class InventoryItem(
    val id: String,
    val name: String,
    val description: String? = null,
    val sku: String? = null,
    val quantity: Double,
    val unit: String,
    val minStock: Double? = null,
    val location: String? = null,
    val provider: String? = null,
    val unitCost: Double? = null,
    val catalogItemId: String? = null,
    val isTool: Boolean = false,       // útil / herramienta
    val isActive: Boolean = true,
    val createdAt: String,
    val updatedAt: String
)
