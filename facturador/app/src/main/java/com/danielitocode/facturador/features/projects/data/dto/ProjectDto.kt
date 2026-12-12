package com.danielitocode.facturador.features.projects.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class ProjectSpecDto(
    val label: String = "",
    val value: String = ""
)

@Serializable
data class ProjectDto(
    val id: String,
    val title: String,
    val slug: String,
    val location: String = "",
    val category: String = "",
    @SerialName("system_name") val systemName: String = "",
    @SerialName("capacity_kw") val capacityKw: Double? = null,
    val inverter: String = "",
    val panels: String = "",
    val battery: String = "",
    val description: String = "",
    val specifications: List<ProjectSpecDto>? = null,
    /** jsonb array de URLs (string) */
    val gallery: List<String>? = null,
    val layout: String = "hero-left",
    @SerialName("is_published") val isPublished: Boolean = false,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)
