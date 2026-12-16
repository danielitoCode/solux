package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import com.danielitocode.facturador.features.auth.domain.usecases.GetSessionUserUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.domain.entities.AddMaterialInput
import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.usecases.AddJobMaterialUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetJobMaterialsDataUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.GetReservationWorkAccessUseCase
import com.danielitocode.facturador.features.reservations.domain.usecases.RemoveJobMaterialUseCase
import com.danielitocode.facturador.features.reservations.ui.model.MaterialsUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class JobMaterialsViewModel(
    private val reservationId: String,
    private val getMaterialsData: GetJobMaterialsDataUseCase,
    private val addMaterial: AddJobMaterialUseCase,
    private val removeMaterial: RemoveJobMaterialUseCase,
    private val getSessionUser: GetSessionUserUseCase,
    private val getWorkAccess: GetReservationWorkAccessUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(MaterialsUiState())
    val uiState: StateFlow<MaterialsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    private suspend fun canEditConsumables(): Boolean {
        val user = getSessionUser().getOrNull() ?: return false
        if (!user.isActive || user.role !in setOf(UserRole.ENGINEER, UserRole.OPERATOR)) return false
        val access = getWorkAccess(reservationId).getOrNull() ?: return false
        return access.canEditConsumables(user.id) && hasJobActionPermission("jobs.consumption.write")
    }

    private fun denyMutation() {
        _uiState.update { it.copy(errorMessage = "Permiso denegado: solo Ingeniero responsable u operador asignado pueden modificar consumibles.") }
    }

    fun load() {
        viewModelScope.launch {
            val user = getSessionUser().getOrNull()
            val access = getWorkAccess(reservationId).getOrNull()
            val canEditPrices = user?.let {
                it.isActive && it.role == UserRole.ENGINEER &&
                    access?.canManageLabor(it.id) == true &&
                    hasJobActionPermission("jobs.budget.write")
            } == true
            _uiState.update {
                it.copy(isLoading = true, errorMessage = null, canEditPrices = canEditPrices)
            }
            getMaterialsData(reservationId)
                .onSuccess { data ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            products = data.products,
                            materials = data.materials,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "No se pudieron cargar materiales"
                        )
                    }
                }
        }
    }

    fun onProductSelected(productId: String) {
        val product = _uiState.value.products.find { it.id == productId }
        _uiState.update {
            it.copy(
                selectedProductId = productId,
                unitCost = product?.defaultCost?.toString() ?: it.unitCost,
                adjustmentPercent = product?.defaultMarkupPercent?.toString() ?: it.adjustmentPercent,
                adjustmentType = when {
                    product == null -> it.adjustmentType
                    product.defaultMarkupPercent > 0 -> AdjustmentType.MARKUP
                    else -> AdjustmentType.NONE
                },
                errorMessage = null,
                successMessage = null
            )
        }
    }

    fun onQuantityChange(value: String) = _uiState.update { it.copy(quantity = value) }
    fun onUnitCostChange(value: String) {
        if (_uiState.value.canEditPrices) _uiState.update { it.copy(unitCost = value) }
    }
    fun onAdjustmentTypeChange(value: AdjustmentType) {
        if (_uiState.value.canEditPrices) _uiState.update { it.copy(adjustmentType = value) }
    }
    fun onAdjustmentPercentChange(value: String) {
        if (_uiState.value.canEditPrices) _uiState.update { it.copy(adjustmentPercent = value) }
    }
    fun onNotesChange(value: String) = _uiState.update { it.copy(notes = value) }

    fun submitAdd() {
        val state = _uiState.value
        val qty = state.quantity.toDoubleOrNull()
        val cost = state.unitCost.toDoubleOrNull()
        val percent = state.adjustmentPercent.toDoubleOrNull() ?: 0.0
        if (state.selectedProductId.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Selecciona un consumible") }
            return
        }
        if (qty == null || qty <= 0.0 || cost == null || cost < 0.0) {
            _uiState.update { it.copy(errorMessage = "Revisa cantidad y costo") }
            return
        }

        viewModelScope.launch {
            if (!canEditConsumables()) {
                denyMutation()
                return@launch
            }
            _uiState.update {
                it.copy(isSaving = true, errorMessage = null, successMessage = null)
            }
            addMaterial(
                AddMaterialInput(
                    reservationId = reservationId,
                    productId = state.selectedProductId,
                    quantity = qty,
                    unitCost = cost,
                    adjustmentType = state.adjustmentType,
                    adjustmentPercent = if (state.adjustmentType == AdjustmentType.NONE) 0.0 else percent,
                    notes = state.notes.trim()
                )
            ).onSuccess { write ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        quantity = "1",
                        notes = "",
                        errorMessage = null,
                        successMessage = write.message(
                            synced = "Material agregado",
                            queuedMsg = "Material guardado en el dispositivo. Se sincronizará al tener red."
                        )
                    )
                }
                load()
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = error.message ?: "No se pudo agregar el material"
                    )
                }
            }
        }
    }

    fun remove(materialId: String) {
        viewModelScope.launch {
            if (!canEditConsumables()) {
                denyMutation()
                return@launch
            }
            _uiState.update {
                it.copy(isSaving = true, errorMessage = null, successMessage = null)
            }
            removeMaterial(reservationId, materialId)
                .onSuccess {
                    _uiState.update { it.copy(isSaving = false) }
                    load()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.message ?: "No se pudo eliminar"
                        )
                    }
                }
        }
    }
}
