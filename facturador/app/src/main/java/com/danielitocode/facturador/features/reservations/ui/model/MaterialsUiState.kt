package com.danielitocode.facturador.features.reservations.ui.model

import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.entities.ConsumableProduct
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine

data class MaterialsUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val canEditPrices: Boolean = false,
    val products: List<ConsumableProduct> = emptyList(),
    val materials: List<ReservationMaterialLine> = emptyList(),
    val selectedProductId: String = "",
    val quantity: String = "1",
    val unitCost: String = "0",
    val adjustmentType: AdjustmentType = AdjustmentType.MARKUP,
    val adjustmentPercent: String = "0",
    val notes: String = "",
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val total: Double get() = materials.sumOf { it.lineTotal }
    val canAdd: Boolean
        get() = selectedProductId.isNotBlank() && !isSaving && !isLoading
}
