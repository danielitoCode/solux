package com.danielitocode.facturador.infrastructure.data.cloudinary

import com.danielitocode.facturador.BuildConfig

/**
 * Credenciales públicas de Cloudinary (unsigned upload).
 * Misma vía que Supabase: local.properties → Gradle → BuildConfig.
 *
 * No incluir API secret en la app.
 */
object CloudinaryConfig {

    val cloudName: String
        get() = BuildConfig.CLOUDINARY_CLOUD_NAME

    val uploadPreset: String
        get() = BuildConfig.CLOUDINARY_UPLOAD_PRESET

    val isConfigured: Boolean
        get() = cloudName.isNotBlank() && uploadPreset.isNotBlank()

    /** Endpoint unsigned image upload. */
    val uploadUrl: String
        get() = "https://api.cloudinary.com/v1_1/$cloudName/image/upload"

    fun assertConfigured() {
        check(isConfigured) {
            "Cloudinary no configurado. Añade CLOUDINARY_CLOUD_NAME y " +
                "CLOUDINARY_UPLOAD_PRESET en local.properties (ver local.properties.example)."
        }
    }
}
