package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.diagnostics.CrashLogger
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore backed AES-256-GCM encrypted storage for API keys and secrets.
 * Values are encrypted at rest and never logged.
 */
class SecretBox(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun putSecret(key: String, value: String) {
        if (value.isBlank()) {
            removeSecret(key)
            return
        }
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val encodedIv = Base64.encodeToString(iv, Base64.NO_WRAP)
            val encodedData = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            prefs.edit().putString(key, "$encodedIv:$encodedData").apply()
        } catch (t: Throwable) {
            CrashLogger.logError("SecretBox", "Failed to encrypt key \"$key\" in Keystore", t)
        }
    }

    fun getSecret(key: String): String {
        val raw = try {
            prefs.getString(key, null)
        } catch (t: Throwable) {
            CrashLogger.logError("SecretBox", "Failed to read prefs for \"$key\"", t)
            null
        } ?: return ""
        return try {
            val parts = raw.split(":", limit = 2)
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (t: Throwable) {
            CrashLogger.logError("SecretBox", "Failed to decrypt key \"$key\" from Keystore", t)
            ""
        }
    }

    fun hasSecret(key: String): Boolean = try {
        !prefs.getString(key, null).isNullOrBlank()
    } catch (_: Throwable) {
        false
    }

    fun removeSecret(key: String) {
        try {
            prefs.edit().remove(key).apply()
        } catch (t: Throwable) {
            CrashLogger.logError("SecretBox", "Failed to remove key \"$key\"", t)
        }
    }

    companion object {
        private const val PREFS_NAME = "agent_jenny_secret_box"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "agent_jenny_master_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
