package com.danielitocode.facturador.features.projects.data.repository

import com.danielitocode.facturador.features.projects.data.datasource.remote.ProjectRemoteDataSource
import com.danielitocode.facturador.features.projects.data.mapper.toDomain
import com.danielitocode.facturador.features.projects.domain.entities.Project
import com.danielitocode.facturador.features.projects.domain.entities.ProjectDraft
import com.danielitocode.facturador.features.projects.domain.repository.ProjectRepository

class ProjectRepositoryImpl(
    private val remote: ProjectRemoteDataSource
) : ProjectRepository {

    override suspend fun getAll(): Result<List<Project>> = runCatching {
        remote.listAll().map { it.toDomain() }
    }

    override suspend fun getById(id: String): Result<Project> = runCatching {
        remote.getById(id)?.toDomain() ?: error("Proyecto no encontrado")
    }

    override suspend fun create(draft: ProjectDraft): Result<Project> = runCatching {
        remote.insert(draft).toDomain()
    }

    override suspend fun update(id: String, draft: ProjectDraft): Result<Project> =
        runCatching { remote.update(id, draft).toDomain() }

    override suspend fun setPublished(id: String, published: Boolean): Result<Project> =
        runCatching { remote.setPublished(id, published).toDomain() }

    override suspend fun delete(id: String): Result<Unit> = runCatching {
        remote.delete(id)
    }
}
