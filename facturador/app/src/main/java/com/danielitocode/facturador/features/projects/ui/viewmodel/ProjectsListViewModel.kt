package com.danielitocode.facturador.features.projects.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.projects.domain.usecases.GetProjectsUseCase
import com.danielitocode.facturador.features.projects.domain.usecases.SetProjectPublishedUseCase
import com.danielitocode.facturador.features.projects.ui.model.ProjectsListUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ProjectsListViewModel(
    private val getProjects: GetProjectsUseCase,
    private val setPublished: SetProjectPublishedUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProjectsListUiState())
    val uiState: StateFlow<ProjectsListUiState> = _uiState.asStateFlow()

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
            getProjects()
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
                            errorMessage = error.message ?: "No se pudieron cargar los proyectos"
                        )
                    }
                }
        }
    }

    fun refresh() = load(isRefresh = true)

    fun togglePublishedOnly() {
        _uiState.update { it.copy(publishedOnly = !it.publishedOnly) }
    }

    fun togglePublished(id: String, published: Boolean) {
        viewModelScope.launch {
            setPublished(id, published)
                .onSuccess { updated ->
                    _uiState.update { state ->
                        state.copy(
                            items = state.items.map { if (it.id == updated.id) updated else it }
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(errorMessage = error.message ?: "No se pudo actualizar publicación")
                    }
                }
        }
    }
}
