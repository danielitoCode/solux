package com.danielitocode.facturador.features.catalog.ui.model

import com.danielitocode.facturador.features.catalog.domain.entities.CatalogCategory
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItem
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemType
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogScope

data class CatalogListUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val items: List<CatalogItem> = emptyList(),
    val activeOnly: Boolean = false,
    val errorMessage: String? = null
) {
    val visible: List<CatalogItem>
        get() = if (activeOnly) items.filter { it.isActive } else items
}

data class CatalogEditorUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isUploadingImage: Boolean = false,
    val isNew: Boolean = true,
    val name: String = "",
    val shortDescription: String = "",
    val description: String = "",
    val price: String = "",
    val provider: String = "",
    val type: CatalogItemType = CatalogItemType.PRODUCT,
    val category: CatalogCategory = CatalogCategory.SOLAR_PANELS,
    val scope: CatalogScope = CatalogScope.EQUIPMENT_ONLY,
    val isActive: Boolean = true,
    val isFeatured: Boolean = false,
    val sortOrder: String = "0",
    val imageUrls: List<String> = emptyList(),
    val errorMessage: String? = null,
    val successMessage: String? = null
)
