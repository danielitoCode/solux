package com.danielitocode.facturador.features.catalog.data.mapper

import com.danielitocode.facturador.features.catalog.data.dto.CatalogItemDto
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogCategory
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItem
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemDraft
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemType
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogScope

fun CatalogItemDto.toDomain(): CatalogItem = CatalogItem(
    id = id,
    type = CatalogItemType.fromDb(type),
    category = CatalogCategory.fromDb(category),
    name = name,
    shortDescription = shortDescription,
    description = description,
    price = price,
    currency = currency,
    imageUrl = imageUrl,
    imageUrls = imageUrls.orEmpty(),
    features = features.orEmpty(),
    provider = provider,
    scope = CatalogScope.fromDb(scope),
    isActive = isActive,
    isFeatured = isFeatured,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun CatalogItemDraft.toInsertMap(): Map<String, Any?> = mapOf(
    "type" to type.toDb(),
    "category" to category.db,
    "name" to name.trim(),
    "short_description" to shortDescription.trim(),
    "description" to description.trim(),
    "price" to price,
    "currency" to currency,
    "image_url" to (imageUrl ?: imageUrls.firstOrNull()),
    "image_urls" to imageUrls,
    "provider" to provider?.trim()?.ifBlank { null },
    "scope" to scope.db,
    "is_active" to isActive,
    "is_featured" to isFeatured,
    "sort_order" to sortOrder
)

fun CatalogItem.toDraft(): CatalogItemDraft = CatalogItemDraft(
    id = id,
    type = type,
    category = category,
    name = name,
    shortDescription = shortDescription,
    description = description,
    price = price,
    currency = currency,
    imageUrl = imageUrl,
    imageUrls = imageUrls.ifEmpty { listOfNotNull(imageUrl) },
    provider = provider,
    scope = scope,
    isActive = isActive,
    isFeatured = isFeatured,
    sortOrder = sortOrder
)
