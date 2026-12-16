package com.danielitocode.facturador.infrastructure.cache

import android.content.Context
import com.danielitocode.facturador.infrastructure.sync.FacturadorDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * En esta instalación solo puede existir una cuenta operativa activa.
 * Los datos Room sin accessUserId se purgan al cambiar la identidad autenticada.
 */
class UserScopedCacheCleaner(
    context: Context,
    private val database: FacturadorDatabase
) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        "user_scoped_cache_owner",
        Context.MODE_PRIVATE
    )
    private val mutex = Mutex()

    suspend fun ensureOwner(userId: String) {
        require(userId.isNotBlank()) { "userId es obligatorio." }
        mutex.withLock {
            val currentOwner = preferences.getString(KEY_OWNER, null)
            if (currentOwner == userId) return
            if (currentOwner != null) {
                check(database.pendingMutationDao().countRunning(currentOwner) == 0) {
                    "running_mutation_must_finish_before_account_switch"
                }
            }
            clearSensitiveCaches()
            check(preferences.edit().putString(KEY_OWNER, userId).commit()) {
                "No se pudo persistir el propietario de la caché."
            }
        }
    }

    suspend fun assertOwner(userId: String) {
        require(userId.isNotBlank()) { "userId es obligatorio." }
        mutex.withLock {
            check(preferences.getString(KEY_OWNER, null) == userId) {
                "local_cache_owner_mismatch"
            }
        }
    }

    suspend fun clear() {
        mutex.withLock {
            val currentOwner = preferences.getString(KEY_OWNER, null)
            if (currentOwner != null) {
                check(database.pendingMutationDao().countRunning(currentOwner) == 0) {
                    "running_mutation_must_finish_before_cache_clear"
                }
            }
            clearSensitiveCaches()
            check(preferences.edit().remove(KEY_OWNER).commit()) {
                "No se pudo limpiar el propietario de la caché."
            }
        }
    }

    private suspend fun clearSensitiveCaches() {
        database.reservationCacheDao().clearAllReservations()
        database.reservationCacheDao().clearAllWorkAccess()
        database.materialsCacheDao().clearAllReservationMaterials()
        database.financeCacheDao().clearAll()
        database.businessEstimateDao().clearAll()
        database.invoiceSnapshotDao().clearAll()
        database.invoiceDocumentIndexDao().clearAll()

        File(appContext.filesDir, "invoices").deleteRecursively()
    }

    private companion object {
        const val KEY_OWNER = "owner_user_id"
    }
}
