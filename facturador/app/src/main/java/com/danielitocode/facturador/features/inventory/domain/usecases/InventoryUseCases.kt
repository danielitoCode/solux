package com.danielitocode.facturador.features.inventory.domain.usecases

import com.danielitocode.facturador.features.inventory.domain.entities.InventoryItem
import com.danielitocode.facturador.features.inventory.domain.repository.InventoryRepository

class GetInventoryUseCase(
    private val repository: InventoryRepository
) {
    suspend operator fun invoke(): Result<List<InventoryItem>> = repository.getAll()
}

class CreateInventoryItemUseCase(
    private val repository: InventoryRepository
) {
    suspend operator fun invoke(item: InventoryItem): Result<InventoryItem> = repository.create(item)
}

class UpdateInventoryItemUseCase(
    private val repository: InventoryRepository
) {
    suspend operator fun invoke(item: InventoryItem): Result<InventoryItem> = repository.update(item)
}

class AdjustStockUseCase(
    private val repository: InventoryRepository
) {
    suspend operator fun invoke(id: String, delta: Double, reason: String? = null): Result<InventoryItem> =
        repository.adjustStock(id, delta, reason)
}
