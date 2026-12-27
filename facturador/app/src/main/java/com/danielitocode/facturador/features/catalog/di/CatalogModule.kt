package com.danielitocode.facturador.features.catalog.di

import com.danielitocode.facturador.features.catalog.data.datasource.remote.CatalogRemoteDataSource
import com.danielitocode.facturador.features.catalog.data.repository.CatalogRepositoryImpl
import com.danielitocode.facturador.features.catalog.domain.repository.CatalogRepository
import com.danielitocode.facturador.features.catalog.domain.usecases.CreateCatalogItemUseCase
import com.danielitocode.facturador.features.catalog.domain.usecases.DeleteCatalogItemUseCase
import com.danielitocode.facturador.features.catalog.domain.usecases.GetCatalogItemUseCase
import com.danielitocode.facturador.features.catalog.domain.usecases.GetCatalogItemsUseCase
import com.danielitocode.facturador.features.catalog.domain.usecases.SetCatalogItemActiveUseCase
import com.danielitocode.facturador.features.catalog.domain.usecases.UpdateCatalogItemUseCase
import com.danielitocode.facturador.features.catalog.ui.viewmodel.CatalogEditorViewModel
import com.danielitocode.facturador.features.catalog.ui.viewmodel.CatalogListViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val catalogModule = module {
    single { CatalogRemoteDataSource(clientProvider = get()) }
    single<CatalogRepository> { CatalogRepositoryImpl(remote = get()) }

    factory { GetCatalogItemsUseCase(repository = get()) }
    factory { GetCatalogItemUseCase(repository = get()) }
    factory { CreateCatalogItemUseCase(repository = get()) }
    factory { UpdateCatalogItemUseCase(repository = get()) }
    factory { SetCatalogItemActiveUseCase(repository = get()) }
    factory { DeleteCatalogItemUseCase(repository = get()) }

    viewModel { CatalogListViewModel(getItems = get(), setActive = get()) }
    viewModel { (itemId: String?) ->
        CatalogEditorViewModel(
            itemId = itemId,
            getItem = get(),
            createItem = get(),
            updateItem = get(),
            imageCompressor = get(),
            cloudinaryUploader = get()
        )
    }
}
