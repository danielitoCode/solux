package com.danielitocode.facturador.features.finance.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.finance.domain.usecases.GetCustomerChargesUseCase
import com.danielitocode.facturador.features.finance.domain.usecases.GetFinancialSummaryUseCase
import com.danielitocode.facturador.features.finance.ui.model.FinanceListUiState
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class FinanceListViewModel(
    private val getCustomerCharges: GetCustomerChargesUseCase,
    private val getFinancialSummary: GetFinancialSummaryUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(FinanceListUiState())
    val uiState: StateFlow<FinanceListUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.charges.isEmpty(),
                    isRefreshing = isRefresh,
                    errorMessage = null
                )
            }

            coroutineScope {
                val chargesDeferred = async { getCustomerCharges() }
                val summaryDeferred = async { getFinancialSummary() }

                val chargesResult = chargesDeferred.await()
                val summaryResult = summaryDeferred.await()

                val summary = summaryResult.getOrNull()
                val summaryError = summaryResult.exceptionOrNull()

                chargesResult
                    .onSuccess { list ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                charges = list,
                                summary = summary,
                                summaryUnavailable = summary == null && summaryError == null,
                                errorMessage = null
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                summary = summary,
                                summaryUnavailable = summary == null && summaryError == null,
                                errorMessage = error.message ?: "No se pudieron cargar los cargos"
                            )
                        }
                    }

                // Error de summary no admin-forbidden: no bloquea lista
                if (summaryError != null) {
                    _uiState.update {
                        it.copy(
                            errorMessage = it.errorMessage
                                ?: summaryError.message
                                ?: "No se pudo cargar el resumen"
                        )
                    }
                }
            }
        }
    }

    fun refresh() = load(isRefresh = true)

    fun toggleOutstandingFilter() {
        _uiState.update { it.copy(filterOutstandingOnly = !it.filterOutstandingOnly) }
    }
}
