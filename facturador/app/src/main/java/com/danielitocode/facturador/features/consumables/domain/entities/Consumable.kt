package com.danielitocode.facturador.features.consumables.domain.entities

data class Consumable(
    val id: String,
    val name: String,
    val description: String? = null,
    val sku: String? = null,
    val quantity: Double,
    val unit: String,
    val minStock: Double? = null,
    val unitCost: Double? = null,
    val provider: String? = null,
    val isActive: Boolean = true,
    val createdAt: String,
    val updatedAt: String
)
