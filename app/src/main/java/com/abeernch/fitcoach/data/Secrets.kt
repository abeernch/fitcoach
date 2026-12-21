package com.abeernch.fitcoach.data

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
 * API keys typed in Settings, encrypted with a key that lives in the phone's Android Keystore and never
 * leaves it. Not in the database, so not in backups: a restored phone needs the keys typed again.
 */
class Secrets(context: Context) {
    private val prefs = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)
    private val plain = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun put(name: String, value: String?) {
        if (value.isNullOrBlank()) {
            prefs.edit().remove(name).apply()
            return
        }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val data = c.iv + c.doFinal(value.trim().toByteArray(Charsets.UTF_8))
        prefs.edit().putString(name, Base64.encodeToString(data, Base64.NO_WRAP)).apply()
    }

    fun get(name: String): String? {
        val stored = prefs.getString(name, null) ?: return null
        return runCatching {
            val data = Base64.decode(stored, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
            String(c.doFinal(data, 12, data.size - 12), Charsets.UTF_8)
        }.getOrNull()
    }

    fun has(name: String) = prefs.contains(name)

    /** The last 4 characters, for showing which key is saved without showing the key. */
    fun hint(name: String): String? = get(name)?.takeLast(4)

    var claudeModel: String
        get() = plain.getString("claude_model", null) ?: com.abeernch.fitcoach.net.Claude.DEFAULT_MODEL
        set(v) { plain.edit().putString("claude_model", v).apply() }

    /** Target id and calories of a suggestion the person chose to skip. */
    var adaptDismissed: String
        get() = plain.getString("adapt_dismissed", "") ?: ""
        set(v) { plain.edit().putString("adapt_dismissed", v).apply() }

    /** The person agreed that their data may be sent to Claude for the coach. */
    var coachConsent: Boolean
        get() = plain.getBoolean("coach_consent", false)
        set(v) { plain.edit().putBoolean("coach_consent", v).apply() }

    /** Health conditions and medications go to the coach only when this is on. */
    var coachHealthNotes: Boolean
        get() = plain.getBoolean("coach_health", false)
        set(v) { plain.edit().putBoolean("coach_health", v).apply() }

    companion object {
        private const val ALIAS = "fitcoach_secrets"
        const val CLAUDE = "claude_api_key"
        const val USDA = "usda_api_key"
    }
}
