package com.danielitocode.facturador.features.projects.data.mapper

import com.danielitocode.facturador.features.projects.data.dto.ProjectDto
import com.danielitocode.facturador.features.projects.domain.entities.Project
import com.danielitocode.facturador.features.projects.domain.entities.ProjectDraft
import com.danielitocode.facturador.features.projects.domain.entities.ProjectLayout
import com.danielitocode.facturador.features.projects.domain.entities.ProjectSpec

fun ProjectDto.toDomain(): Project = Project(
    id = id,
    title = title,
    slug = slug,
    location = location,
    category = category,
    systemName = systemName,
    capacityKw = capacityKw,
    inverter = inverter,
    panels = panels,
    battery = battery,
    description = description,
    specifications = specifications.orEmpty().map { ProjectSpec(it.label, it.value) },
    gallery = gallery.orEmpty(),
    layout = ProjectLayout.fromDb(layout),
    isPublished = isPublished,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ProjectDraft.toInsertMap(): Map<String, Any?> = mapOf(
    "title" to title.trim(),
    "slug" to slug.trim(),
    "location" to location.trim(),
    "category" to category.trim(),
    "system_name" to systemName.trim(),
    "capacity_kw" to capacityKw,
    "inverter" to inverter.trim(),
    "panels" to panels.trim(),
    "battery" to battery.trim(),
    "description" to description.trim(),
    "specifications" to specifications
        .filter { it.label.isNotBlank() && it.value.isNotBlank() }
        .map { mapOf("label" to it.label.trim(), "value" to it.value.trim()) },
    "gallery" to gallery,
    "layout" to layout.db,
    "is_published" to isPublished,
    "sort_order" to sortOrder
)

fun Project.toDraft(): ProjectDraft = ProjectDraft(
    id = id,
    title = title,
    slug = slug,
    location = location,
    category = category,
    systemName = systemName,
    capacityKw = capacityKw,
    inverter = inverter,
    panels = panels,
    battery = battery,
    description = description,
    specifications = specifications,
    gallery = gallery,
    layout = layout,
    isPublished = isPublished,
    sortOrder = sortOrder
)
