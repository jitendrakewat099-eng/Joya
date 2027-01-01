package com.Lia.assistant.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore (AES-256-GCM) store for the user's YouTube Data API key.
 * Encrypted ciphertext and IV are saved in MODE_PRIVATE SharedPreferences and excluded from backups.
 */
object YouTubeApiKeyStore {
    private const val PREFS_NAME = "nova_prefs"
    private const val KEY_ALIAS = "joya_youtube_api_key_aes"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    const val PREF_KEY_ENC = "youtube_api_key_enc"
    const val PREF_KEY_IV = "youtube_api_key_iv"

    fun saveKey(context: Context, key: String) {
        val clean = key.trim()
        if (clean.isEmpty()) {
            clearKey(context)
            return
        }
        val encrypted = encrypt(clean) ?: return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(PREF_KEY_ENC, encrypted.first)
            .putString(PREF_KEY_IV, encrypted.second)
            .apply()
    }

    fun getKey(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encB64 = prefs.getString(PREF_KEY_ENC, null)?.takeIf { it.isNotBlank() } ?: return ""
        val ivB64 = prefs.getString(PREF_KEY_IV, null)?.takeIf { it.isNotBlank() } ?: return ""
        val decrypted = decrypt(encB64, ivB64)
        if (decrypted == null) {
            // Keystore entry was invalidated or ciphertext corrupted; clear cleanly.
            clearKey(context)
            return ""
        }
        return decrypted.trim()
    }

    fun hasKey(context: Context): Boolean = getKey(context).isNotBlank()

    fun clearKey(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(PREF_KEY_ENC)
            .remove(PREF_KEY_IV)
            .apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): Pair<String, String>? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val encB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        encB64 to ivB64
    }.getOrNull()

    private fun decrypt(encB64: String, ivB64: String): String? = runCatching {
        val cipherBytes = Base64.decode(encB64, Base64.NO_WRAP)
        val ivBytes = Base64.decode(ivB64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_BITS, ivBytes)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()
}
