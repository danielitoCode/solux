package com.danielitocode.facturador.infrastructure.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.danielitocode.facturador.BuildConfig
import com.danielitocode.facturador.features.auth.data.dto.PermissionDto
import com.danielitocode.facturador.features.auth.data.mapper.toDomainOrNull
import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserPermissionGrant
import com.danielitocode.facturador.features.auth.domain.entities.JobActionGrant
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.json.JSONObject
import java.security.KeyFactory
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.abs

data class OfflineLeaseStatus(
    val userId: String,
    val role: String,
    val expiresAtEpochSeconds: Long,
    val offlineScopes: Set<String>,
    val permissions: List<UserPermissionGrant>,
    val jobActionGrants: List<JobActionGrant>
)

/** Persiste lease cifrado y verifica firma Ed25519, identidad y reloj monotónico. */
class OfflineLeaseStore(
    context: Context,
    private val wallClockMillis: () -> Long = System::currentTimeMillis
) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized
    fun save(userId: String, token: String, serverTimeEpochSeconds: Long, user: User) {
        Log.d(TAG, "save:start userId=$userId")
        require(userId.isNotBlank() && serverTimeEpochSeconds > 0)
        verifySignature(token)
        val publicKeyThumbprint = installationThumbprint()
        val claims = claims(token)
        require(claims.getString("sub") == userId) { "offline_lease_user_mismatch" }
        require(claims.getString("installation_key_thumbprint") == publicKeyThumbprint) {
            "offline_lease_installation_mismatch"
        }
        val expectedRole = when (user.role) {
            UserRole.ADMIN -> "admin"
            UserRole.ENGINEER -> "ingeniero"
            UserRole.OPERATOR -> "operador"
            else -> error("offline_lease_role_not_supported")
        }
        require(claims.getString("role") == expectedRole) { "offline_lease_role_mismatch" }
        require(abs(serverTimeEpochSeconds - claims.getLong("iat")) <= CLOCK_SKEW_SECONDS) {
            "offline_lease_server_time_mismatch"
        }
        val payload = JSONObject()
            .put("user_id", userId)
            .put("token", token)
            .put("server_time", serverTimeEpochSeconds)
            .put("wall_clock_ms", wallClockMillis())
            .put("last_seen_wall_clock_ms", System.currentTimeMillis())
            .put("user", JSONObject()
                .put("id", user.id)
                .put("email", user.email)
                .put("full_name", user.fullName)
                .put("phone", user.phone)
                .put("role", user.role.name)
                .put("is_active", user.isActive)
                .put("created_at", user.createdAt)
                .put("updated_at", user.updatedAt))
        val encrypted = encrypt(payload.toString().toByteArray(Charsets.UTF_8))
        check(preferences.edit().putString(KEY_ENVELOPE, Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit()) {
            "offline_lease_persistence_failed"
        }
        Log.i(TAG, "save:success userId=$userId exp=${claims.getLong("exp")}")
    }

    @Synchronized
    fun validate(userId: String): OfflineLeaseStatus? {
        Log.d(TAG, "validate:start userId=$userId")
        val encoded = preferences.getString(KEY_ENVELOPE, null) ?: run {
            Log.w(TAG, "validate:no_stored_lease userId=$userId")
            return null
        }
        return try {
            val envelope = JSONObject(
                decrypt(Base64.decode(encoded, Base64.NO_WRAP)).toString(Charsets.UTF_8)
            )
            if (envelope.getString("user_id") != userId) {
                Log.w(TAG, "validate:user_mismatch requested=$userId stored=${envelope.optString("user_id")}")
                return null
            }

            // El reloj de pared permite continuidad tras reinicio. Se conserva un
            // high-water mark cifrado para rechazar retrocesos del reloj del dispositivo.
            val savedWallClock = envelope.optLong("wall_clock_ms", 0L)
            val lastSeenWallClock = envelope.optLong("last_seen_wall_clock_ms", savedWallClock)
            val currentWallClock = System.currentTimeMillis()
            if (savedWallClock <= 0L || lastSeenWallClock < savedWallClock ||
                currentWallClock < savedWallClock || currentWallClock < lastSeenWallClock
            ) {
                Log.w(TAG, "validate:clock_rollback_or_anchor_invalid userId=$userId saved=$savedWallClock lastSeen=$lastSeenWallClock current=$currentWallClock")
                return null
            }

            val token = envelope.getString("token")
            verifySignature(token)
            val payload = claims(token)
            if (payload.getString("sub") != userId ||
                payload.getString("installation_key_thumbprint") != installationThumbprint() ||
                !payload.getBoolean("offline_access")
            ) {
                Log.w(TAG, "validate:claims_or_installation_invalid userId=$userId")
                return null
            }

            val serverNow = envelope.getLong("server_time") +
                ((currentWallClock - savedWallClock) / 1000L)
            val issuedAt = payload.getLong("iat")
            val notBefore = payload.getLong("nbf")
            val expiresAt = payload.getLong("exp")
            if (serverNow < notBefore || serverNow < issuedAt - CLOCK_SKEW_SECONDS ||
                serverNow >= expiresAt
            ) {
                Log.w(TAG, "validate:time_invalid userId=$userId serverNow=$serverNow nbf=$notBefore iat=$issuedAt exp=$expiresAt")
                return null
            }

            envelope.put("last_seen_wall_clock_ms", currentWallClock)
            val updatedEnvelope = encrypt(envelope.toString().toByteArray(Charsets.UTF_8))
            val persisted = preferences.edit()
                .putString(KEY_ENVELOPE, Base64.encodeToString(updatedEnvelope, Base64.NO_WRAP))
                .commit()
            if (!persisted) {
                Log.e(TAG, "validate:high_water_mark_persist_failed userId=$userId")
                return null
            }

            val scopesJson = payload.optJSONArray("offline_scopes")
            val scopes = buildSet {
                if (scopesJson != null) {
                    for (index in 0 until scopesJson.length()) add(scopesJson.getString(index))
                }
            }
            val role = payload.getString("role")
            if (role !in setOf("admin", "ingeniero", "operador")) return null
            val grants = payload.optJSONArray("permissions")
            val permissions = buildList {
                if (grants != null) for (index in 0 until grants.length()) {
                    val grant = grants.getJSONObject(index)
                    PermissionDto(
                        featureKey = grant.optString("feature_key"),
                        canRead = grant.optBoolean("can_read"),
                        canWrite = grant.optBoolean("can_write"),
                        expiresAt = grant.optString("expires_at").takeIf { it.isNotBlank() && it != "null" },
                        revokedAt = grant.optString("revoked_at").takeIf { it.isNotBlank() && it != "null" }
                    ).toDomainOrNull()?.let { add(it) }
                }
            }
            val actionGrants = buildList {
                val actions = payload.optJSONArray("job_action_permissions")
                if (actions != null) for (index in 0 until actions.length()) {
                    val grant = actions.getJSONObject(index)
                    val actionKey = grant.optString("action_key")
                    val expiry = grant.optString("expires_at").takeIf { it.isNotBlank() && it != "null" }
                    val active = expiry == null || runCatching {
                        java.time.Instant.parse(expiry).epochSecond > serverNow
                    }.getOrDefault(false)
                    if (actionKey.startsWith("jobs.") && active) add(JobActionGrant(actionKey, expiry))
                }
            }
            Log.i(TAG, "validate:success userId=$userId role=$role exp=$expiresAt scopes=${scopes.size} permissions=${permissions.size} jobActions=${actionGrants.size}")
            OfflineLeaseStatus(
                userId = userId,
                role = role,
                expiresAtEpochSeconds = expiresAt,
                offlineScopes = scopes,
                permissions = permissions,
                jobActionGrants = actionGrants
            )
        } catch (error: Exception) {
            Log.e(TAG, "validate:exception userId=$userId type=${error.javaClass.simpleName} message=${error.message}", error)
            null
        }
    }

    @Synchronized
    fun storedUserId(): String? = runCatching {
        val encoded = preferences.getString(KEY_ENVELOPE, null) ?: return null
        JSONObject(decrypt(Base64.decode(encoded, Base64.NO_WRAP)).toString(Charsets.UTF_8))
            .optString("user_id").takeIf { it.isNotBlank() }
    }.getOrNull()

    @Synchronized
    fun restoreUser(userId: String): User? = runCatching {
        validate(userId) ?: return null
        val encoded = preferences.getString(KEY_ENVELOPE, null) ?: return null
        val envelope = JSONObject(decrypt(Base64.decode(encoded, Base64.NO_WRAP)).toString(Charsets.UTF_8))
        val snapshot = envelope.getJSONObject("user")
        User(
            id = snapshot.getString("id"),
            email = snapshot.getString("email"),
            fullName = snapshot.getString("full_name"),
            phone = snapshot.optString("phone").takeIf { it.isNotBlank() && it != "null" },
            role = UserRole.valueOf(snapshot.getString("role")),
            isActive = snapshot.getBoolean("is_active"),
            createdAt = snapshot.getString("created_at"),
            updatedAt = snapshot.getString("updated_at")
        )
    }.getOrNull()

    /** Invalida lease revocado sin destruir clave de instalación. */
    @Synchronized
    fun invalidateLease() {
        Log.w(TAG, "invalidateLease:stored_lease_only")
        check(preferences.edit().remove(KEY_ENVELOPE).commit()) {
            "offline_lease_invalidation_failed"
        }
    }

    @Synchronized
    fun clear() {
        Log.w(TAG, "clear:lease_and_installation_key")
        preferences.edit().remove(KEY_ENVELOPE).commit()
        OfflineInstallationKey().delete()
    }

    private fun verifySignature(token: String) {
        val parts = token.split('.')
        require(parts.size == 3) { "offline_lease_invalid_jwt" }
        val header = JSONObject(decodeUrl(parts[0]).toString(Charsets.UTF_8))
        require(header.optString("alg") == "EdDSA" && header.optString("typ") == "JWT" &&
            header.optString("kid") == BuildConfig.OFFLINE_LEASE_PUBLIC_KEY_ID
        ) {
            "offline_lease_invalid_algorithm"
        }
        require(BuildConfig.OFFLINE_LEASE_PUBLIC_KEY.isNotBlank()) {
            "offline_lease_public_key_not_configured"
        }
        val publicKeyBytes = Base64.decode(BuildConfig.OFFLINE_LEASE_PUBLIC_KEY, Base64.DEFAULT)
        val provider = BouncyCastleProvider()
        val publicKey = KeyFactory.getInstance("Ed25519", provider)
            .generatePublic(X509EncodedKeySpec(publicKeyBytes))
        val verifier = Signature.getInstance("Ed25519", provider)
        verifier.initVerify(publicKey)
        verifier.update((parts[0] + "." + parts[1]).toByteArray(Charsets.US_ASCII))
        require(verifier.verify(decodeUrl(parts[2]))) { "offline_lease_signature_invalid" }
    }

    private fun claims(token: String): JSONObject {
        val payload = token.split('.')[1]
        val result = JSONObject(decodeUrl(payload).toString(Charsets.UTF_8))
        require(result.optString("aud") == AUDIENCE) { "offline_lease_invalid_audience" }
        require(result.optString("iss").trimEnd('/') == BuildConfig.SUPABASE_URL.trimEnd('/')) {
            "offline_lease_invalid_issuer"
        }
        return result
    }

    private fun installationThumbprint(): String =
        MessageDigest.getInstance("SHA-256")
            .digest(OfflineInstallationKey().publicKeySpki())
            .joinToString("") { "%02x".format(it) }

    private fun encrypt(plainText: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText)
        return iv + encrypted
    }

    private fun decrypt(cipherText: ByteArray): ByteArray {
        require(cipherText.size > GCM_IV_BYTES) { "offline_lease_ciphertext_invalid" }
        val iv = cipherText.copyOfRange(0, GCM_IV_BYTES)
        val encrypted = cipherText.copyOfRange(GCM_IV_BYTES, cipherText.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted)
    }

    private fun encryptionKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(ENCRYPTION_KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ENCRYPTION_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun decodeUrl(value: String): ByteArray =
        Base64.decode(value, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    companion object {
        private const val TAG = "SESSION_LEASE"
        private const val PREFERENCES = "solux_offline_lease"
        private const val KEY_ENVELOPE = "encrypted_lease"
        private const val ENCRYPTION_KEY_ALIAS = "solux_offline_lease_aes"
        private const val GCM_IV_BYTES = 12
        private const val AUDIENCE = "solux-android"
        private const val CLOCK_SKEW_SECONDS = 30L
    }
}
