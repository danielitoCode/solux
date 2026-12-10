package com.danielitocode.facturador.features.projects.domain.entities

data class ProjectMedia(
    val id: String,
    val url: String,
    val type: String,          // image | video
    val sortOrder: Int = 0
)

data class Project(
    val id: String,
    val title: String,
    val summary: String?,
    val description: String?,
    val location: String?,
    val completedAt: String?,
    val clientName: String?,
    val technicalDetails: String?,
    val media: List<ProjectMedia> = emptyList(),
    val isPublished: Boolean = true,
    val createdAt: String,
    val updatedAt: String
)
