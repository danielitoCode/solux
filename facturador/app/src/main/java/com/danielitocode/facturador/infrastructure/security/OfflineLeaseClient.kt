package com.danielitocode.facturador.infrastructure.security

import android.content.Context
import android.util.Base64
import android.util.Log
import com.danielitocode.facturador.BuildConfig
import com.danielitocode.facturador.features.auth.domain.entities.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/** Cliente del contrato POST /functions/v1/offline-lease. */
class OfflineLeaseClient(
    context: Context,
    private val installationKey: OfflineInstallationKey = OfflineInstallationKey(),
    private val store: OfflineLeaseStore = OfflineLeaseStore(context)
) {
    companion object { private const val TAG = "SESSION_LEASE" }

    suspend fun issue(accessToken: String, user: User): OfflineLeaseStatus =
        request("issue", accessToken, user)

    suspend fun renew(accessToken: String, user: User): OfflineLeaseStatus =
        request("renew", accessToken, user)

    private suspend fun request(
        operation: String,
        accessToken: String,
        user: User
    ): OfflineLeaseStatus = withContext(Dispatchers.IO) {
        Log.i(TAG, "request:start operation=$operation userId=${user.id}")
        require(accessToken.isNotBlank() && user.id.isNotBlank())
        require(BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()) {
            "supabase_not_configured"
        }
        val nonceBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val nonce = Base64.encodeToString(
            nonceBytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val body = JSONObject()
            .put("operation", operation)
            .put("proof_nonce", nonce)
            .put("proof_signature", OfflineInstallationKey.base64Url(installationKey.signNonce("$operation:${installationKey.thumbprint()}:$nonce")))
        if (operation == "issue") {
            body.put(
                "public_key_spki",
                OfflineInstallationKey.base64Url(installationKey.publicKeySpki())
            )
        } else {
            body.put("key_thumbprint", installationKey.thumbprint())
        }

        val connection = (URL(BuildConfig.SUPABASE_URL.trimEnd('/') + "/functions/v1/offline-lease")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("apikey", BuildConfig.SUPABASE_ANON_KEY)
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            Log.d(TAG, "request:http operation=$operation userId=${user.id} status=$statusCode responseLength=${responseText.length}")
            val response = JSONObject(responseText.ifBlank { "{}" })
            if (statusCode !in 200..299) {
                val errorCode = response.optString("error", "offline_lease_http_$statusCode")
                Log.e(TAG, "request:rejected operation=$operation userId=${user.id} status=$statusCode error=$errorCode")
                throw IllegalStateException(errorCode)
            }
            val token = response.getString("lease")
            val serverTime = response.getLong("server_time")
            store.save(user.id, token, serverTime, user)
            val verified = store.validate(user.id) ?: run {
                Log.e(TAG, "request:local_verification_failed operation=$operation userId=${user.id}")
                error("offline_lease_verification_failed")
            }
            Log.i(TAG, "request:success operation=$operation userId=${user.id} exp=${verified.expiresAtEpochSeconds}")
            verified
        } catch (error: Exception) {
            Log.e(TAG, "request:exception operation=$operation userId=${user.id} type=${error.javaClass.simpleName} message=${error.message}", error)
            throw error
        } finally {
            connection.disconnect()
        }
    }
}
