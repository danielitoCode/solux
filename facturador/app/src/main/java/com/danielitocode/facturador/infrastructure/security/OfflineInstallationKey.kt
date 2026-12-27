package com.danielitocode.facturador.infrastructure.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** Clave ECDSA P-256 no exportable, protegida por Android Keystore. */
class OfflineInstallationKey {
    private val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun publicKeySpki(): ByteArray = keyPair().public.encoded

    fun thumbprint(): String = MessageDigest.getInstance("SHA-256")
        .digest(publicKeySpki()).joinToString("") { "%02x".format(it) }

    fun signNonce(nonce: String): ByteArray {
        val signature = Signature.getInstance("SHA256withECDSA")
        signature.initSign(keyPair().private)
        signature.update(nonce.toByteArray(Charsets.UTF_8))
        return signature.sign()
    }

    fun delete() {
        keyStore.deleteEntry(KEY_ALIAS)
    }

    private fun keyPair(): KeyPair {
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.PrivateKeyEntry
        if (existing != null) return KeyPair(existing.certificate.publicKey, existing.privateKey)

        val generator = KeyPairGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_EC,
            "AndroidKeyStore"
        )
        generator.initialize(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setUserAuthenticationRequired(false)
                .build()
        )
        return generator.generateKeyPair()
    }

    companion object {
        private const val KEY_ALIAS = "solux_offline_installation_p256"

        fun base64Url(bytes: ByteArray): String =
            Base64.encodeToString(
                bytes,
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
    }
}
