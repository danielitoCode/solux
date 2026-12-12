package com.danielitocode.facturador.features.consumables.domain.repository

import com.danielitocode.facturador.features.consumables.domain.entities.Consumable

interface ConsumableRepository {
    suspend fun getAll(): Result<List<Consumable>>
    suspend fun getById(id: String): Result<Consumable>
    suspend fun create(item: Consumable): Result<Consumable>
    suspend fun update(item: Consumable): Result<Consumable>
    suspend fun adjustQuantity(id: String, delta: Double, reason: String?): Result<Consumable>
    suspend fun delete(id: String): Result<Unit>
}
