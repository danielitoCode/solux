package com.danielitocode.facturador.features.consumables.domain.usecases

import com.danielitocode.facturador.features.consumables.domain.entities.Consumable
import com.danielitocode.facturador.features.consumables.domain.repository.ConsumableRepository

class GetConsumablesUseCase(
    private val repository: ConsumableRepository
) {
    suspend operator fun invoke(): Result<List<Consumable>> = repository.getAll()
}

class CreateConsumableUseCase(
    private val repository: ConsumableRepository
) {
    suspend operator fun invoke(item: Consumable): Result<Consumable> = repository.create(item)
}

class UpdateConsumableUseCase(
    private val repository: ConsumableRepository
) {
    suspend operator fun invoke(item: Consumable): Result<Consumable> = repository.update(item)
}

class AdjustConsumableQuantityUseCase(
    private val repository: ConsumableRepository
) {
    suspend operator fun invoke(id: String, delta: Double, reason: String? = null): Result<Consumable> =
        repository.adjustQuantity(id, delta, reason)
}
