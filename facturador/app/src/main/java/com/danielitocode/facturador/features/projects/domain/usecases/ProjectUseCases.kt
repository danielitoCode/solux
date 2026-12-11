package com.danielitocode.facturador.features.projects.domain.usecases

import com.danielitocode.facturador.features.projects.domain.entities.Project
import com.danielitocode.facturador.features.projects.domain.entities.ProjectDraft
import com.danielitocode.facturador.features.projects.domain.repository.ProjectRepository

class GetProjectsUseCase(
    private val repository: ProjectRepository
) {
    suspend operator fun invoke(): Result<List<Project>> = repository.getAll()
}

class GetProjectUseCase(
    private val repository: ProjectRepository
) {
    suspend operator fun invoke(id: String): Result<Project> = repository.getById(id)
}

class CreateProjectUseCase(
    private val repository: ProjectRepository
) {
    suspend operator fun invoke(draft: ProjectDraft): Result<Project> {
        if (draft.title.isBlank()) {
            return Result.failure(IllegalArgumentException("El título es obligatorio"))
        }
        val withSlug = if (draft.slug.isBlank()) {
            draft.copy(slug = slugify(draft.title))
        } else {
            draft.copy(slug = slugify(draft.slug))
        }
        return repository.create(withSlug)
    }
}

class UpdateProjectUseCase(
    private val repository: ProjectRepository
) {
    suspend operator fun invoke(id: String, draft: ProjectDraft): Result<Project> {
        if (draft.title.isBlank()) {
            return Result.failure(IllegalArgumentException("El título es obligatorio"))
        }
        val withSlug = if (draft.slug.isBlank()) {
            draft.copy(slug = slugify(draft.title))
        } else {
            draft.copy(slug = slugify(draft.slug))
        }
        return repository.update(id, withSlug)
    }
}

class SetProjectPublishedUseCase(
    private val repository: ProjectRepository
) {
    suspend operator fun invoke(id: String, published: Boolean): Result<Project> =
        repository.setPublished(id, published)
}

class DeleteProjectUseCase(
    private val repository: ProjectRepository
) {
    suspend operator fun invoke(id: String): Result<Unit> = repository.delete(id)
}

internal fun slugify(input: String): String =
    input.trim().lowercase()
        .replace(Regex("[áàäâ]"), "a")
        .replace(Regex("[éèëê]"), "e")
        .replace(Regex("[íìïî]"), "i")
        .replace(Regex("[óòöô]"), "o")
        .replace(Regex("[úùüû]"), "u")
        .replace("ñ", "n")
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .ifBlank { "proyecto" }
