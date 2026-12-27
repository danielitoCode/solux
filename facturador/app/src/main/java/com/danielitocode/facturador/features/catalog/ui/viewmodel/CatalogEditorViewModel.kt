package com.danielitocode.facturador.features.catalog.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.danielitocode.facturador.features.catalog.data.mapper.toDraft
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogCategory
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemDraft
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemType
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogScope
import com.danielitocode.facturador.features.catalog.domain.usecases.CreateCatalogItemUseCase
import com.danielitocode.facturador.features.catalog.domain.usecases.GetCatalogItemUseCase
import com.danielitocode.facturador.features.catalog.domain.usecases.UpdateCatalogItemUseCase
import com.danielitocode.facturador.features.catalog.ui.model.CatalogEditorUiState
import com.danielitocode.facturador.infrastructure.data.cloudinary.CloudinaryUploader
import com.danielitocode.facturador.infrastructure.media.ImageCompressor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CatalogEditorViewModel(
    private val itemId: String?,
    private val getItem: GetCatalogItemUseCase,
    private val createItem: CreateCatalogItemUseCase,
    private val updateItem: UpdateCatalogItemUseCase,
    private val imageCompressor: ImageCompressor,
    private val cloudinaryUploader: CloudinaryUploader
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CatalogEditorUiState(isNew = itemId.isNullOrBlank(), isLoading = !itemId.isNullOrBlank())
    )
    val uiState: StateFlow<CatalogEditorUiState> = _uiState.asStateFlow()

    init {
        if (!itemId.isNullOrBlank()) load(itemId)
    }

    private fun load(id: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            getItem(id)
                .onSuccess { item ->
                    val d = item.toDraft()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isNew = false,
                            name = d.name,
                            shortDescription = d.shortDescription,
                            description = d.description,
                            price = d.price?.toString().orEmpty(),
                            provider = d.provider.orEmpty(),
                            type = d.type,
                            category = d.category,
                            scope = d.scope,
                            isActive = d.isActive,
                            isFeatured = d.isFeatured,
                            sortOrder = d.sortOrder.toString(),
                            imageUrls = d.imageUrls.ifEmpty { listOfNotNull(d.imageUrl) }
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "No se pudo cargar el ítem"
                        )
                    }
                }
        }
    }

    fun onName(v: String) = _uiState.update { it.copy(name = v) }
    fun onShortDescription(v: String) = _uiState.update { it.copy(shortDescription = v) }
    fun onDescription(v: String) = _uiState.update { it.copy(description = v) }
    fun onPrice(v: String) = _uiState.update { it.copy(price = v) }
    fun onProvider(v: String) = _uiState.update { it.copy(provider = v) }
    fun onType(v: CatalogItemType) = _uiState.update { it.copy(type = v) }
    fun onCategory(v: CatalogCategory) = _uiState.update { it.copy(category = v) }
    fun onScope(v: CatalogScope) = _uiState.update { it.copy(scope = v) }
    fun onActive(v: Boolean) = _uiState.update { it.copy(isActive = v) }
    fun onFeatured(v: Boolean) = _uiState.update { it.copy(isFeatured = v) }
    fun onSortOrder(v: String) = _uiState.update { it.copy(sortOrder = v) }

    fun removeImage(url: String) {
        _uiState.update { state ->
            state.copy(imageUrls = state.imageUrls.filterNot { it == url })
        }
    }

    /**
     * Photo Picker URI → compress (shared) → Cloudinary folder catalog.
     */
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
                        folder = CloudinaryUploader.FOLDER_CATALOG
                    ).getOrThrow()
                }
                .onSuccess { upload ->
                    _uiState.update { state ->
                        state.copy(
                            isUploadingImage = false,
                            imageUrls = state.imageUrls + upload.secureUrl,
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
        val draft = CatalogItemDraft(
            id = itemId,
            type = s.type,
            category = s.category,
            name = s.name,
            shortDescription = s.shortDescription,
            description = s.description,
            price = s.price.toDoubleOrNull(),
            imageUrl = s.imageUrls.firstOrNull(),
            imageUrls = s.imageUrls,
            provider = s.provider.ifBlank { null },
            scope = s.scope,
            isActive = s.isActive,
            isFeatured = s.isFeatured,
            sortOrder = s.sortOrder.toIntOrNull() ?: 0
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            val result = if (itemId.isNullOrBlank()) {
                createItem(draft)
            } else {
                updateItem(itemId, draft)
            }
            result
                .onSuccess { item ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isNew = false,
                            successMessage = "Guardado"
                        )
                    }
                    onSaved(item.id)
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
}
