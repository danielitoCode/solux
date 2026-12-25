package com.danielitocode.facturador.infrastructure.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.danielitocode.facturador.R
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File
import java.io.FileOutputStream
import java.net.URL

@Serializable
private data class CompanyInvoiceProfileDto(
    val name: String = "SOLUX",
    val tagline: String = "",
    @SerialName("logo_url") val logoUrl: String? = null
)

@Serializable
private data class InvoiceContactDto(
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val city: String = "",
    val country: String = ""
)

data class InvoiceBranding(
    val companyName: String = "SOLUX",
    val tagline: String = "SERVICIOS TÉCNICOS",
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val logoFile: File? = null
)

class InvoiceBrandingProvider(
    context: Context,
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("invoice_branding", Context.MODE_PRIVATE)
    private val logoFile = File(appContext.filesDir, "invoice-branding/company-logo")

    suspend fun load(): InvoiceBranding = withContext(Dispatchers.IO) {
        if (!logoFile.isFile || logoFile.length() == 0L) cacheLocalLogo()
        if (clientProvider.isConfigured) {
            runCatching {
                val profile = clientProvider.client
                    .from("company_profile")
                    .select()
                    .decodeSingleOrNull<CompanyInvoiceProfileDto>()
                val contact = clientProvider.client
                    .from("contact_info")
                    .select()
                    .decodeSingleOrNull<InvoiceContactDto>()
                if (profile != null) {
                    preferences.edit()
                        .putString("companyName", profile.name)
                        .putString("tagline", profile.tagline)
                        .putString("logoUrl", profile.logoUrl)
                        .apply()
                    profile.logoUrl?.takeIf { it.startsWith("https://") }?.let(::cacheLogo)
                }
                if (contact != null) {
                    preferences.edit()
                        .putString("email", contact.email)
                        .putString("phone", contact.phone)
                        .putString(
                            "address",
                            listOf(contact.address, contact.city, contact.country)
                                .filter(String::isNotBlank)
                                .joinToString(", ")
                        )
                        .apply()
                }
            }
        }
        InvoiceBranding(
            companyName = preferences.getString("companyName", "SOLUX").orEmpty().ifBlank { "SOLUX" },
            tagline = preferences.getString("tagline", "SERVICIOS TÉCNICOS").orEmpty(),
            email = preferences.getString("email", "").orEmpty(),
            phone = preferences.getString("phone", "").orEmpty(),
            address = preferences.getString("address", "").orEmpty(),
            logoFile = logoFile.takeIf { it.isFile && it.length() > 0L }
        )
    }

    private fun cacheLocalLogo() {
        runCatching {
            logoFile.parentFile?.mkdirs()
            val drawable = appContext.getDrawable(R.drawable.solux_logo) ?: return
            val size = 512
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            FileOutputStream(logoFile).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    private fun cacheLogo(url: String) {
        runCatching {
            logoFile.parentFile?.mkdirs()
            URL(url).openConnection().apply {
                connectTimeout = 5_000
                readTimeout = 5_000
            }.getInputStream().use { input ->
                val temporary = File(logoFile.parentFile, "company-logo.tmp")
                temporary.outputStream().use { output -> input.copyTo(output) }
                if (temporary.length() in 1L..2_097_152L) {
                    temporary.copyTo(logoFile, overwrite = true)
                }
                temporary.delete()
            }
        }
    }
}
