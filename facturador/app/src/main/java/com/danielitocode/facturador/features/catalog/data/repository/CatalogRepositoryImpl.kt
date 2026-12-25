package com.danielitocode.facturador.features.catalog.data.repository

import com.danielitocode.facturador.features.catalog.data.datasource.remote.CatalogRemoteDataSource
import com.danielitocode.facturador.features.catalog.data.mapper.toDomain
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItem
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemDraft
import com.danielitocode.facturador.features.catalog.domain.repository.CatalogRepository

class CatalogRepositoryImpl(
    private val remote: CatalogRemoteDataSource
) : CatalogRepository {

    override suspend fun getAll(): Result<List<CatalogItem>> = runCatching {
        remote.listAll().map { it.toDomain() }
    }

    override suspend fun getById(id: String): Result<CatalogItem> = runCatching {
        remote.getById(id)?.toDomain() ?: error("Ítem no encontrado")
    }

    override suspend fun create(draft: CatalogItemDraft): Result<CatalogItem> = runCatching {
        remote.insert(draft).toDomain()
    }

    override suspend fun update(id: String, draft: CatalogItemDraft): Result<CatalogItem> =
        runCatching { remote.update(id, draft).toDomain() }

    override suspend fun setActive(id: String, active: Boolean): Result<CatalogItem> =
        runCatching { remote.setActive(id, active).toDomain() }

    override suspend fun delete(id: String): Result<Unit> = runCatching {
        remote.delete(id)
    }
}
