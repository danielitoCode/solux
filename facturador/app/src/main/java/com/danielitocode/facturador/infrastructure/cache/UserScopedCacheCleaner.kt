package com.danielitocode.facturador.infrastructure.cache

import android.content.Context
import com.danielitocode.facturador.infrastructure.sync.FacturadorDatabase

/**
 * Los registros Room representan datos compartidos del equipo.
 * El cambio de identidad nunca elimina datos operativos ni documentos locales.
 */
class UserScopedCacheCleaner(
    context: Context,
    private val database: FacturadorDatabase
) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "user_scoped_cache_owner",
        Context.MODE_PRIVATE
    )

    suspend fun ensureOwner(userId: String) {
        require(userId.isNotBlank()) { "userId es obligatorio." }
        // Compatibilidad con callers antiguos: owner es metadato, no ámbito de datos.
        check(preferences.edit().putString(KEY_OWNER, userId).commit()) {
            "No se pudo persistir el propietario de la caché."
        }
    }

    suspend fun assertOwner(userId: String) {
        require(userId.isNotBlank()) { "userId es obligatorio." }
    }

    suspend fun clear() {
        // Logout limpia sesión/lease, no cachés compartidas.
        check(preferences.edit().remove(KEY_OWNER).commit()) {
            "No se pudo limpiar el propietario de la caché."
        }
    }

    private companion object {
        const val KEY_OWNER = "owner_user_id"
    }
}
