package com.danielitocode.facturador.features.reservations.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.reservations.domain.usecases.GetIncomingJobsUseCase
import com.danielitocode.facturador.features.auth.domain.usecases.HasJobActionPermissionUseCase
import com.danielitocode.facturador.features.reservations.ui.model.JobsListUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class JobsListViewModel(
    private val getIncomingJobs: GetIncomingJobsUseCase,
    private val hasJobActionPermission: HasJobActionPermissionUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(JobsListUiState())
    val uiState: StateFlow<JobsListUiState> = _uiState.asStateFlow()

    init {
        _uiState.update { it.copy(canCreateReservation = hasJobActionPermission("jobs.create")) }
        load()
    }

    fun load(isRefresh: Boolean = false) {
        viewModelScope.launch {
            if (!hasJobActionPermission("jobs.read_team")) {
                _uiState.update { it.copy(isLoading = false, isRefreshing = false, errorMessage = "Permiso jobs.read_team requerido.") }
                return@launch
            }
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.items.isEmpty(),
                    isRefreshing = isRefresh,
                    errorMessage = null
                )
            }
            getIncomingJobs()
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
                            errorMessage = error.message ?: "No se pudieron cargar los trabajos"
                        )
                    }
                }
        }
    }

    fun refresh() = load(isRefresh = true)
}
