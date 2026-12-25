package com.danielitocode.facturador.features.catalog.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CatalogItemDto(
    val id: String,
    val type: String = "product",
    val category: String = "solar_panels",
    val name: String,
    @SerialName("short_description") val shortDescription: String = "",
    val description: String = "",
    val price: Double? = null,
    val currency: String = "USD",
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("image_urls") val imageUrls: List<String>? = null,
    val features: List<String>? = null,
    val provider: String? = null,
    val scope: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("is_featured") val isFeatured: Boolean = false,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

/**
 * Payload tipado para insert/update.
 * Evita Map<String, Any?> que dispara "Serializer for class 'Any' is not found".
 */
@Serializable
data class CatalogItemWriteDto(
    val type: String,
    val category: String,
    val name: String,
    @SerialName("short_description") val shortDescription: String = "",
    val description: String = "",
    val price: Double? = null,
    val currency: String = "USD",
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("image_urls") val imageUrls: List<String> = emptyList(),
    val provider: String? = null,
    val scope: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("is_featured") val isFeatured: Boolean = false,
    @SerialName("sort_order") val sortOrder: Int = 0
)
