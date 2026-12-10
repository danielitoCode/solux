package com.danielitocode.facturador.di

import com.danielitocode.facturador.infrastructure.data.cloudinary.CloudinaryConfig
import com.danielitocode.facturador.infrastructure.data.cloudinary.CloudinaryUploader
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import org.koin.dsl.module

/**
 * DI global de infraestructura (instancias transversales).
 */
val appModule = module {
    single { SupabaseClientProvider }
    single { CloudinaryConfig }
    single { CloudinaryUploader(config = get()) }
}
