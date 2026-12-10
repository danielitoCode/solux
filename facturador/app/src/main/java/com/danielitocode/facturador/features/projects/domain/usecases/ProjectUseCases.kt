package com.danielitocode.facturador.features.projects.domain.usecases

import com.danielitocode.facturador.features.projects.domain.entities.Project
import com.danielitocode.facturador.features.projects.domain.repository.ProjectRepository

class GetProjectsUseCase(
    private val repository: ProjectRepository
) {
    suspend operator fun invoke(): Result<List<Project>> = repository.getAll()
}

class CreateFinishedProjectUseCase(
    private val repository: ProjectRepository
) {
    suspend operator fun invoke(project: Project): Result<Project> = repository.create(project)
}

class UpdateProjectUseCase(
    private val repository: ProjectRepository
) {
    suspend operator fun invoke(project: Project): Result<Project> = repository.update(project)
}

class DeleteProjectUseCase(
    private val repository: ProjectRepository
) {
    suspend operator fun invoke(id: String): Result<Unit> = repository.delete(id)
}
