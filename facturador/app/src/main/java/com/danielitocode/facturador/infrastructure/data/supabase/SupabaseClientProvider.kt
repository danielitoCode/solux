package com.danielitocode.facturador.infrastructure.data.supabase

import com.danielitocode.facturador.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest

object SupabaseClientProvider {

    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() &&
            BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    val client: SupabaseClient by lazy {
        require(isConfigured) {
            "Supabase no configurado. Añade SUPABASE_URL y SUPABASE_ANON_KEY en local.properties " +
                "(ver local.properties.example)."
        }
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_ANON_KEY
        ) {
            install(Auth) {
                // Persistir sesión y cargarla antes de consultar currentUserOrNull().
                autoLoadFromStorage = true
                autoSaveToStorage = true
                alwaysAutoRefresh = true
            }
            install(Postgrest)
        }
    }

    fun assertConfigured() {
        check(isConfigured) {
            "Supabase no configurado. Añade SUPABASE_URL y SUPABASE_ANON_KEY en local.properties."
        }
    }
}
