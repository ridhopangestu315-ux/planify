package com.example.planify.inti.sesi

import android.content.Context
import com.example.planify.inti.notifikasi.ReminderScheduler
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Menyimpan token terenkripsi dengan kunci AES-GCM yang disimpan Android Keystore. */
class SessionManager(context: Context) {
    val app = context.applicationContext
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    init {
        synchronized(ReminderScheduler) {
            if (preferences.contains(TOKEN_KEY) && ReminderScheduler.owner(app) == null) {
                ReminderScheduler.reset(app, true)
            }
        }
    }

    @Synchronized
    fun saveToken(token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(token.toByteArray(StandardCharsets.UTF_8))
        val payload = byteArrayOf(iv.size.toByte()) + iv + ciphertext
        synchronized(ReminderScheduler) {
            ReminderScheduler.reset(app, true)
            preferences.edit()
                .putString(TOKEN_KEY, Base64.encodeToString(payload, Base64.NO_WRAP))
                .apply()
        }
    }

    @Synchronized
    fun getToken(): String? {
        val encoded = preferences.getString(TOKEN_KEY, null) ?: return null
        return try {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            val ivSize = payload.firstOrNull()?.toInt()?.and(0xFF) ?: return clearAndReturnNull()
            if (ivSize == 0 || payload.size <= 1 + ivSize) return clearAndReturnNull()

            val iv = payload.copyOfRange(1, 1 + ivSize)
            val ciphertext = payload.copyOfRange(1 + ivSize, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            clearAndReturnNull()
        }
    }

    @Synchronized
    fun clearToken() {
        synchronized(ReminderScheduler) {
            preferences.edit().remove(TOKEN_KEY).apply()
            ReminderScheduler.reset(app, false)
        }
    }

    private fun clearAndReturnNull(): String? {
        clearToken()
        return null
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        val specification = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(specification)
        return keyGenerator.generateKey()
    }

    private companion object {
        const val PREFERENCES_NAME = "planify_secure_session"
        const val TOKEN_KEY = "encrypted_bearer_token"
        const val KEY_ALIAS = "planify_api_session_aes"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
    }
}
