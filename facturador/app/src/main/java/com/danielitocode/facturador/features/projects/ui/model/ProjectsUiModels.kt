package com.danielitocode.facturador.features.projects.ui.model

import com.danielitocode.facturador.features.projects.domain.entities.Project
import com.danielitocode.facturador.features.projects.domain.entities.ProjectLayout
import com.danielitocode.facturador.features.projects.domain.entities.ProjectSpec

data class ProjectsListUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val items: List<Project> = emptyList(),
    val publishedOnly: Boolean = false,
    val errorMessage: String? = null
) {
    val visible: List<Project>
        get() = if (publishedOnly) items.filter { it.isPublished } else items
}

data class ProjectEditorUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val isDeleting: Boolean = false,
    val isUploadingImage: Boolean = false,
    val isNew: Boolean = true,
    val title: String = "",
    val slug: String = "",
    val location: String = "",
    val category: String = "Instalación solar",
    val systemName: String = "",
    val capacityKw: String = "",
    val inverter: String = "",
    val panels: String = "",
    val battery: String = "",
    val description: String = "",
    val specifications: List<ProjectSpec> = emptyList(),
    val gallery: List<String> = emptyList(),
    val layout: ProjectLayout = ProjectLayout.HERO_LEFT,
    val isPublished: Boolean = false,
    val sortOrder: String = "0",
    val errorMessage: String? = null,
    val successMessage: String? = null
)
