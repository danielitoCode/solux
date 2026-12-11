package com.danielitocode.facturador.features.projects.domain.entities

enum class ProjectLayout(val db: String, val labelEs: String) {
    HERO_LEFT("hero-left", "Hero izquierda"),
    EDITORIAL("editorial", "Editorial"),
    GALLERY_GRID("gallery-grid", "Galería"),
    TECHNICAL_REPORT("technical-report", "Informe técnico");

    companion object {
        fun fromDb(raw: String?): ProjectLayout =
            entries.find { it.db.equals(raw, ignoreCase = true) } ?: HERO_LEFT
    }
}

data class ProjectSpec(
    val label: String,
    val value: String
)

/** Proyecto publicado en el sitio (tabla site_projects). */
data class Project(
    val id: String,
    val title: String,
    val slug: String,
    val location: String = "",
    val category: String = "Instalación solar",
    val systemName: String = "",
    val capacityKw: Double? = null,
    val inverter: String = "",
    val panels: String = "",
    val battery: String = "",
    val description: String = "",
    val specifications: List<ProjectSpec> = emptyList(),
    val gallery: List<String> = emptyList(),
    val layout: ProjectLayout = ProjectLayout.HERO_LEFT,
    val isPublished: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: String = "",
    val updatedAt: String = ""
)

data class ProjectDraft(
    val id: String? = null,
    val title: String = "",
    val slug: String = "",
    val location: String = "",
    val category: String = "Instalación solar",
    val systemName: String = "",
    val capacityKw: Double? = null,
    val inverter: String = "",
    val panels: String = "",
    val battery: String = "",
    val description: String = "",
    val gallery: List<String> = emptyList(),
    val layout: ProjectLayout = ProjectLayout.HERO_LEFT,
    val isPublished: Boolean = false,
    val sortOrder: Int = 0
)
