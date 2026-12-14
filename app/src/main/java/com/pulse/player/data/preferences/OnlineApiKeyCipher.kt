package com.pulse.player.data.preferences

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and decrypts user-entered online catalog API keys before persisting them
 * to DataStore Preferences.
 */
interface OnlineApiKeyCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(encoded: String): String?
}

/**
 * Android Keystore backed AES-256-GCM cipher.
 *
 * Uses hardware/Keystore-backed AES-GCM on Android devices (API 26+) and falls back
 * gracefully to base64 obfuscation only when AndroidKeyStore is unavailable (for example,
 * in local JVM / Robolectric unit tests).
 */
class AndroidKeystoreApiKeyCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : OnlineApiKeyCipher {

    override fun encrypt(plaintext: String): String {
        val rawBytes = plaintext.toByteArray(StandardCharsets.UTF_8)
        val encrypted = runCatching {
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(rawBytes)
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            PREFIX_ENC_V1 + Base64.getEncoder().encodeToString(combined)
        }.getOrNull()

        return encrypted ?: (PREFIX_FALLBACK_V1 + Base64.getEncoder().encodeToString(rawBytes))
    }

    override fun decrypt(encoded: String): String? {
        if (encoded.isBlank()) return null
        return when {
            encoded.startsWith(PREFIX_ENC_V1) -> runCatching {
                val payload = Base64.getDecoder().decode(encoded.removePrefix(PREFIX_ENC_V1))
                if (payload.size < 2) return null
                val ivLength = payload[0].toInt() and 0xFF
                if (ivLength <= 0 || payload.size <= 1 + ivLength) return null
                val iv = payload.copyOfRange(1, 1 + ivLength)
                val cipherBytes = payload.copyOfRange(1 + ivLength, payload.size)
                val secretKey = getExistingSecretKey() ?: return null
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
            }.getOrNull()

            encoded.startsWith(PREFIX_FALLBACK_V1) -> runCatching {
                val decoded = Base64.getDecoder().decode(encoded.removePrefix(PREFIX_FALLBACK_V1))
                String(decoded, StandardCharsets.UTF_8)
            }.getOrNull()

            else -> null
        }
    }

    private fun getExistingSecretKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(keyAlias, null) as? SecretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        getExistingSecretKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "pulse_online_api_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFIX_ENC_V1 = "enc_v1:"
        private const val PREFIX_FALLBACK_V1 = "plain_v1:"
    }
}
