package com.danielitocode.facturador.features.catalog.domain.entities

enum class CatalogScope {
    PUBLIC,
    INTERNAL,
    BOTH
}

data class CatalogItem(
    val id: String,
    val name: String,
    val description: String?,
    val category: String?,
    val sku: String?,
    val price: Double?,
    val provider: String?,
    val scope: CatalogScope = CatalogScope.PUBLIC,
    val imageUrl: String? = null,
    val isActive: Boolean = true,
    val commissionRate: Double? = null,
    val createdAt: String,
    val updatedAt: String
)
