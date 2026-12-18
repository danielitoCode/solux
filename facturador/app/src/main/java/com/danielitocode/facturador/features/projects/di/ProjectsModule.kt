package com.danielitocode.facturador.features.projects.di

import com.danielitocode.facturador.features.projects.data.datasource.remote.ProjectRemoteDataSource
import com.danielitocode.facturador.features.projects.data.repository.ProjectRepositoryImpl
import com.danielitocode.facturador.features.projects.domain.repository.ProjectRepository
import com.danielitocode.facturador.features.projects.domain.usecases.CreateProjectUseCase
import com.danielitocode.facturador.features.projects.domain.usecases.DeleteProjectUseCase
import com.danielitocode.facturador.features.projects.domain.usecases.GetProjectUseCase
import com.danielitocode.facturador.features.projects.domain.usecases.GetProjectsUseCase
import com.danielitocode.facturador.features.projects.domain.usecases.SetProjectPublishedUseCase
import com.danielitocode.facturador.features.projects.domain.usecases.UpdateProjectUseCase
import com.danielitocode.facturador.features.projects.ui.viewmodel.ProjectEditorViewModel
import com.danielitocode.facturador.features.projects.ui.viewmodel.ProjectsListViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val projectsModule = module {
    single { ProjectRemoteDataSource(clientProvider = get()) }
    single<ProjectRepository> { ProjectRepositoryImpl(remote = get()) }

    factory { GetProjectsUseCase(repository = get()) }
    factory { GetProjectUseCase(repository = get()) }
    factory { CreateProjectUseCase(repository = get()) }
    factory { UpdateProjectUseCase(repository = get()) }
    factory { SetProjectPublishedUseCase(repository = get()) }
    factory { DeleteProjectUseCase(repository = get()) }

    viewModel {
        ProjectsListViewModel(
            getProjects = get(),
            setPublished = get()
        )
    }
    viewModel { (projectId: String?) ->
        ProjectEditorViewModel(
            projectId = projectId,
            getProject = get(),
            createProject = get(),
            updateProject = get(),
            deleteProject = get(),
            imageCompressor = get(),
            cloudinaryUploader = get()
        )
    }
}
