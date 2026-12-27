package com.danielitocode.facturador.features.inventory.domain.repository

import com.danielitocode.facturador.features.inventory.domain.entities.InventoryItem

interface InventoryRepository {
    suspend fun getAll(): Result<List<InventoryItem>>
    suspend fun getById(id: String): Result<InventoryItem>
    suspend fun create(item: InventoryItem): Result<InventoryItem>
    suspend fun update(item: InventoryItem): Result<InventoryItem>
    suspend fun adjustStock(id: String, delta: Double, reason: String?): Result<InventoryItem>
    suspend fun delete(id: String): Result<Unit>
}
