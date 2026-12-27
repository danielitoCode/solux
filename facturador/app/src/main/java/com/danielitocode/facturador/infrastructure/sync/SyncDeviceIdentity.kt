package com.danielitocode.facturador.infrastructure.sync

import android.content.Context
import java.util.UUID

/** Identidad persistente de esta instalación para claves idempotentes entre dispositivos. */
class SyncDeviceIdentity(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "facturador_sync_identity",
        Context.MODE_PRIVATE
    )

    fun get(): String = synchronized(lock) {
        preferences.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().also { id ->
            check(preferences.edit().putString(KEY_DEVICE_ID, id).commit()) {
                "No se pudo persistir la identidad del dispositivo."
            }
        }
    }

    private companion object {
        const val KEY_DEVICE_ID = "device_id"
        val lock = Any()
    }
}
