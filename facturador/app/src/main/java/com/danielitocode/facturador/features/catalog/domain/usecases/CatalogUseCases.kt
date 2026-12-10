package com.danielitocode.facturador.features.catalog.domain.usecases

import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItem
import com.danielitocode.facturador.features.catalog.domain.repository.CatalogRepository

class GetCatalogItemsUseCase(
    private val repository: CatalogRepository
) {
    suspend operator fun invoke(): Result<List<CatalogItem>> = repository.getAll()
}

class CreateCatalogItemUseCase(
    private val repository: CatalogRepository
) {
    suspend operator fun invoke(item: CatalogItem): Result<CatalogItem> = repository.create(item)
}

class UpdateCatalogItemUseCase(
    private val repository: CatalogRepository
) {
    suspend operator fun invoke(item: CatalogItem): Result<CatalogItem> = repository.update(item)
}

class DeleteCatalogItemUseCase(
    private val repository: CatalogRepository
) {
    suspend operator fun invoke(id: String): Result<Unit> = repository.delete(id)
}
