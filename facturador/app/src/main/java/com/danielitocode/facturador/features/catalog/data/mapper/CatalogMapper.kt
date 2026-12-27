package com.danielitocode.facturador.features.catalog.data.mapper

import com.danielitocode.facturador.features.catalog.data.dto.CatalogItemDto
import com.danielitocode.facturador.features.catalog.data.dto.CatalogItemWriteDto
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

fun CatalogItemDraft.toWriteDto(): CatalogItemWriteDto = CatalogItemWriteDto(
    type = type.toDb(),
    category = category.db,
    name = name.trim(),
    shortDescription = shortDescription.trim(),
    description = description.trim(),
    price = price,
    currency = currency,
    imageUrl = imageUrl ?: imageUrls.firstOrNull(),
    imageUrls = imageUrls,
    provider = provider?.trim()?.ifBlank { null },
    scope = scope.db,
    isActive = isActive,
    isFeatured = isFeatured,
    sortOrder = sortOrder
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
