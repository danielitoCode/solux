package com.danielitocode.facturador.features.catalog.domain.usecases

import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItem
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemDraft
import com.danielitocode.facturador.features.catalog.domain.repository.CatalogRepository

class GetCatalogItemsUseCase(
    private val repository: CatalogRepository
) {
    suspend operator fun invoke(): Result<List<CatalogItem>> = repository.getAll()
}

class GetCatalogItemUseCase(
    private val repository: CatalogRepository
) {
    suspend operator fun invoke(id: String): Result<CatalogItem> = repository.getById(id)
}

class CreateCatalogItemUseCase(
    private val repository: CatalogRepository
) {
    suspend operator fun invoke(draft: CatalogItemDraft): Result<CatalogItem> {
        if (draft.name.isBlank()) {
            return Result.failure(IllegalArgumentException("El nombre es obligatorio"))
        }
        return repository.create(draft)
    }
}

class UpdateCatalogItemUseCase(
    private val repository: CatalogRepository
) {
    suspend operator fun invoke(id: String, draft: CatalogItemDraft): Result<CatalogItem> {
        if (draft.name.isBlank()) {
            return Result.failure(IllegalArgumentException("El nombre es obligatorio"))
        }
        return repository.update(id, draft)
    }
}

class SetCatalogItemActiveUseCase(
    private val repository: CatalogRepository
) {
    suspend operator fun invoke(id: String, active: Boolean): Result<CatalogItem> =
        repository.setActive(id, active)
}

class DeleteCatalogItemUseCase(
    private val repository: CatalogRepository
) {
    suspend operator fun invoke(id: String): Result<Unit> = repository.delete(id)
}
