package com.danielitocode.facturador.features.catalog.domain.repository

import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItem

interface CatalogRepository {
    suspend fun getAll(): Result<List<CatalogItem>>
    suspend fun getById(id: String): Result<CatalogItem>
    suspend fun create(item: CatalogItem): Result<CatalogItem>
    suspend fun update(item: CatalogItem): Result<CatalogItem>
    suspend fun delete(id: String): Result<Unit>
}
