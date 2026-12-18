package com.danielitocode.facturador.infrastructure.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class CompressedImage(
    val bytes: ByteArray,
    val mimeType: String = "image/jpeg",
    val fileName: String = "image.jpg",
    val width: Int,
    val height: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CompressedImage) return false
        return bytes.contentEquals(other.bytes) &&
            mimeType == other.mimeType &&
            fileName == other.fileName &&
            width == other.width &&
            height == other.height
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + width
        result = 31 * result + height
        return result
    }
}

/**
 * Compresor compartido (catálogo, proyectos, etc.).
 * Reduce lado mayor y re-encode JPEG en background.
 */
class ImageCompressor(
    private val appContext: Context
) {

    /**
     * @param maxSidePx lado mayor máximo (default 1600)
     * @param quality JPEG 0–100 (default 82)
     */
    suspend fun compressUri(
        uri: Uri,
        maxSidePx: Int = DEFAULT_MAX_SIDE,
        quality: Int = DEFAULT_QUALITY,
        fileName: String = "image.jpg"
    ): Result<CompressedImage> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeBitmap(uri)
                ?: error("No se pudo decodificar la imagen")
            val scaled = scaleDown(bitmap, maxSidePx)
            if (scaled !== bitmap) {
                bitmap.recycle()
            }
            val out = ByteArrayOutputStream()
            val ok = scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 100), out)
            if (!ok) error("Fallo al comprimir JPEG")
            val bytes = out.toByteArray()
            val w = scaled.width
            val h = scaled.height
            if (scaled !== bitmap) {
                // already handled
            }
            scaled.recycle()
            CompressedImage(
                bytes = bytes,
                mimeType = "image/jpeg",
                fileName = fileName.removeSuffix(".png").removeSuffix(".webp")
                    .removeSuffix(".jpg").removeSuffix(".jpeg") + ".jpg",
                width = w,
                height = h
            )
        }
    }

    private fun decodeBitmap(uri: Uri): Bitmap? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(appContext.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = false
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)
            }
        }
    }

    private fun scaleDown(source: Bitmap, maxSidePx: Int): Bitmap {
        val maxSide = max(source.width, source.height)
        if (maxSide <= maxSidePx) return source
        val ratio = maxSidePx.toFloat() / maxSide.toFloat()
        val w = max(1, (source.width * ratio).roundToInt())
        val h = max(1, (source.height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    companion object {
        const val DEFAULT_MAX_SIDE = 1600
        const val DEFAULT_QUALITY = 82
    }
}
