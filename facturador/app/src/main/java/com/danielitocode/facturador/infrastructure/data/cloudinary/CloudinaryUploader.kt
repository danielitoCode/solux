package com.danielitocode.facturador.infrastructure.data.cloudinary

import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CloudinaryUploadResult(
    @SerialName("secure_url") val secureUrl: String,
    @SerialName("public_id") val publicId: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val format: String = "",
    val bytes: Long = 0
)

/**
 * Upload unsigned a Cloudinary (preset público).
 * Pensado para fotos de catálogo y proyectos.
 */
class CloudinaryUploader(
    private val config: CloudinaryConfig = CloudinaryConfig,
    private val httpClient: HttpClient = HttpClient(Android),
    private val json: Json = Json { ignoreUnknownKeys = true }
) {

    /**
     * @param folder carpeta lógica en Cloudinary, p.ej. "solux/catalog" o "solux/projects"
     * @param bytes contenido de la imagen
     * @param fileName nombre del archivo (con extensión)
     * @param mimeType p.ej. "image/jpeg"
     */
    suspend fun uploadImage(
        bytes: ByteArray,
        fileName: String = "upload.jpg",
        mimeType: String = "image/jpeg",
        folder: String? = null
    ): Result<CloudinaryUploadResult> = runCatching {
        config.assertConfigured()

        val response = httpClient.post(config.uploadUrl) {
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("upload_preset", config.uploadPreset)
                        if (!folder.isNullOrBlank()) {
                            append("folder", folder)
                        }
                        append(
                            key = "file",
                            value = bytes,
                            headers = Headers.build {
                                append(HttpHeaders.ContentType, mimeType)
                                append(
                                    HttpHeaders.ContentDisposition,
                                    "filename=\"$fileName\""
                                )
                            }
                        )
                    }
                )
            )
        }

        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            error("Cloudinary upload failed (${response.status}): $body")
        }
        json.decodeFromString(CloudinaryUploadResult.serializer(), body)
    }

    suspend fun uploadImageFile(
        file: File,
        mimeType: String = "image/jpeg",
        folder: String? = null
    ): Result<CloudinaryUploadResult> =
        uploadImage(
            bytes = file.readBytes(),
            fileName = file.name,
            mimeType = mimeType,
            folder = folder
        )

    companion object {
        const val FOLDER_CATALOG = "solux/catalog"
        const val FOLDER_PROJECTS = "solux/projects"
    }
}
