package com.danielitocode.facturador.features.projects.domain.repository

import com.danielitocode.facturador.features.projects.domain.entities.Project

interface ProjectRepository {
    suspend fun getAll(): Result<List<Project>>
    suspend fun getById(id: String): Result<Project>
    suspend fun create(project: Project): Result<Project>
    suspend fun update(project: Project): Result<Project>
    suspend fun delete(id: String): Result<Unit>
}
