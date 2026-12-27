package com.danielitocode.facturador.features.projects.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.projects.data.mapper.toDraft
import com.danielitocode.facturador.features.projects.domain.entities.ProjectDraft
import com.danielitocode.facturador.features.projects.domain.entities.ProjectLayout
import com.danielitocode.facturador.features.projects.domain.entities.ProjectSpec
import com.danielitocode.facturador.features.projects.domain.usecases.CreateProjectUseCase
import com.danielitocode.facturador.features.projects.domain.usecases.DeleteProjectUseCase
import com.danielitocode.facturador.features.projects.domain.usecases.GetProjectUseCase
import com.danielitocode.facturador.features.projects.domain.usecases.UpdateProjectUseCase
import com.danielitocode.facturador.features.projects.domain.usecases.slugify
import com.danielitocode.facturador.features.projects.ui.model.ProjectEditorUiState
import com.danielitocode.facturador.infrastructure.data.cloudinary.CloudinaryUploader
import com.danielitocode.facturador.infrastructure.media.ImageCompressor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ProjectEditorViewModel(
    private val projectId: String?,
    private val getProject: GetProjectUseCase,
    private val createProject: CreateProjectUseCase,
    private val updateProject: UpdateProjectUseCase,
    private val deleteProject: DeleteProjectUseCase,
    private val imageCompressor: ImageCompressor,
    private val cloudinaryUploader: CloudinaryUploader
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ProjectEditorUiState(
            isNew = projectId.isNullOrBlank(),
            isLoading = !projectId.isNullOrBlank()
        )
    )
    val uiState: StateFlow<ProjectEditorUiState> = _uiState.asStateFlow()

    init {
        if (!projectId.isNullOrBlank()) load(projectId)
    }

    private fun load(id: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            getProject(id)
                .onSuccess { p ->
                    val d = p.toDraft()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isNew = false,
                            title = d.title,
                            slug = d.slug,
                            location = d.location,
                            category = d.category,
                            systemName = d.systemName,
                            capacityKw = d.capacityKw?.toString().orEmpty(),
                            inverter = d.inverter,
                            panels = d.panels,
                            battery = d.battery,
                            description = d.description,
                            specifications = d.specifications.ifEmpty {
                                listOf(
                                    ProjectSpec("Inversor", ""),
                                    ProjectSpec("Paneles", ""),
                                    ProjectSpec("Respaldo", "")
                                )
                            },
                            gallery = d.gallery,
                            layout = d.layout,
                            isPublished = d.isPublished,
                            sortOrder = d.sortOrder.toString()
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "No se pudo cargar el proyecto"
                        )
                    }
                }
        }
    }

    fun onTitle(v: String) {
        _uiState.update { state ->
            val autoSlug = state.isNew &&
                (state.slug.isBlank() || state.slug == slugify(state.title))
            state.copy(
                title = v,
                slug = if (autoSlug) slugify(v) else state.slug
            )
        }
    }

    fun onSlug(v: String) = _uiState.update { it.copy(slug = v) }
    fun onLocation(v: String) = _uiState.update { it.copy(location = v) }
    fun onCategory(v: String) = _uiState.update { it.copy(category = v) }
    fun onSystemName(v: String) = _uiState.update { it.copy(systemName = v) }
    fun onCapacityKw(v: String) = _uiState.update { it.copy(capacityKw = v) }
    fun onInverter(v: String) = _uiState.update { it.copy(inverter = v) }
    fun onPanels(v: String) = _uiState.update { it.copy(panels = v) }
    fun onBattery(v: String) = _uiState.update { it.copy(battery = v) }
    fun onDescription(v: String) = _uiState.update { it.copy(description = v) }
    fun onLayout(v: ProjectLayout) = _uiState.update { it.copy(layout = v) }
    fun onPublished(v: Boolean) = _uiState.update { it.copy(isPublished = v) }
    fun onSortOrder(v: String) = _uiState.update { it.copy(sortOrder = v) }

    fun addSpec() {
        _uiState.update {
            it.copy(specifications = it.specifications + ProjectSpec("", ""))
        }
    }

    fun updateSpecLabel(index: Int, label: String) {
        _uiState.update { state ->
            val list = state.specifications.toMutableList()
            if (index in list.indices) {
                list[index] = list[index].copy(label = label)
            }
            state.copy(specifications = list)
        }
    }

    fun updateSpecValue(index: Int, value: String) {
        _uiState.update { state ->
            val list = state.specifications.toMutableList()
            if (index in list.indices) {
                list[index] = list[index].copy(value = value)
            }
            state.copy(specifications = list)
        }
    }

    fun removeSpec(index: Int) {
        _uiState.update { state ->
            state.copy(
                specifications = state.specifications.filterIndexed { i, _ -> i != index }
            )
        }
    }

    fun removeImage(url: String) {
        _uiState.update { it.copy(gallery = it.gallery.filterNot { u -> u == url }) }
    }

    fun uploadPickedImage(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isUploadingImage = true, errorMessage = null, successMessage = null)
            }
            imageCompressor.compressUri(uri)
                .mapCatching { compressed ->
                    cloudinaryUploader.uploadImage(
                        bytes = compressed.bytes,
                        fileName = compressed.fileName,
                        mimeType = compressed.mimeType,
                        folder = CloudinaryUploader.FOLDER_PROJECTS
                    ).getOrThrow()
                }
                .onSuccess { upload ->
                    _uiState.update { state ->
                        state.copy(
                            isUploadingImage = false,
                            gallery = state.gallery + upload.secureUrl,
                            successMessage = "Foto subida"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isUploadingImage = false,
                            errorMessage = error.message ?: "No se pudo subir la foto"
                        )
                    }
                }
        }
    }

    fun save(onSaved: (String) -> Unit = {}) {
        val s = _uiState.value
        val draft = ProjectDraft(
            id = projectId,
            title = s.title,
            slug = s.slug,
            location = s.location,
            category = s.category,
            systemName = s.systemName,
            capacityKw = s.capacityKw.toDoubleOrNull(),
            inverter = s.inverter,
            panels = s.panels,
            battery = s.battery,
            description = s.description,
            specifications = s.specifications.filter {
                it.label.isNotBlank() && it.value.isNotBlank()
            },
            gallery = s.gallery,
            layout = s.layout,
            isPublished = s.isPublished,
            sortOrder = s.sortOrder.toIntOrNull() ?: 0
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            val result = if (projectId.isNullOrBlank()) {
                createProject(draft)
            } else {
                updateProject(projectId, draft)
            }
            result
                .onSuccess { project ->
                    _uiState.update {
                        it.copy(isSaving = false, isNew = false, successMessage = "Guardado")
                    }
                    onSaved(project.id)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.message ?: "No se pudo guardar"
                        )
                    }
                }
        }
    }

    fun delete(onDeleted: () -> Unit = {}) {
        val id = projectId ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isDeleting = true, errorMessage = null, successMessage = null)
            }
            deleteProject(id)
                .onSuccess {
                    _uiState.update { it.copy(isDeleting = false, successMessage = "Eliminado") }
                    onDeleted()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isDeleting = false,
                            errorMessage = error.message ?: "No se pudo eliminar"
                        )
                    }
                }
        }
    }
}
