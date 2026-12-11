package com.danielitocode.facturador.features.projects.domain.repository

import com.danielitocode.facturador.features.projects.domain.entities.Project
import com.danielitocode.facturador.features.projects.domain.entities.ProjectDraft

interface ProjectRepository {
    suspend fun getAll(): Result<List<Project>>
    suspend fun getById(id: String): Result<Project>
    suspend fun create(draft: ProjectDraft): Result<Project>
    suspend fun update(id: String, draft: ProjectDraft): Result<Project>
    suspend fun setPublished(id: String, published: Boolean): Result<Project>
    suspend fun delete(id: String): Result<Unit>
}
