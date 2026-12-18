package com.danielitocode.facturador.features.catalog.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.catalog.domain.usecases.GetCatalogItemsUseCase
import com.danielitocode.facturador.features.catalog.domain.usecases.SetCatalogItemActiveUseCase
import com.danielitocode.facturador.features.catalog.ui.model.CatalogListUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CatalogListViewModel(
    private val getItems: GetCatalogItemsUseCase,
    private val setActive: SetCatalogItemActiveUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(CatalogListUiState())
    val uiState: StateFlow<CatalogListUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.items.isEmpty(),
                    isRefreshing = isRefresh,
                    errorMessage = null
                )
            }
            getItems()
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            items = list,
                            errorMessage = null
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = error.message ?: "No se pudo cargar el catálogo"
                        )
                    }
                }
        }
    }

    fun refresh() = load(isRefresh = true)

    fun toggleActiveOnly() {
        _uiState.update { it.copy(activeOnly = !it.activeOnly) }
    }

    fun toggleItemActive(id: String, active: Boolean) {
        viewModelScope.launch {
            setActive(id, active)
                .onSuccess { updated ->
                    _uiState.update { state ->
                        state.copy(
                            items = state.items.map { if (it.id == updated.id) updated else it }
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(errorMessage = error.message ?: "No se pudo actualizar")
                    }
                }
        }
    }
}
