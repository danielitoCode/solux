package com.danielitocode.facturador.features.catalog.domain.repository

import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItem
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemDraft

interface CatalogRepository {
    suspend fun getAll(): Result<List<CatalogItem>>
    suspend fun getById(id: String): Result<CatalogItem>
    suspend fun create(draft: CatalogItemDraft): Result<CatalogItem>
    suspend fun update(id: String, draft: CatalogItemDraft): Result<CatalogItem>
    suspend fun setActive(id: String, active: Boolean): Result<CatalogItem>
    suspend fun delete(id: String): Result<Unit>
}
