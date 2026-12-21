package com.abeernch.fitcoach.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.max

/**
 * Progress photos, encrypted with AES-GCM under a key held in the phone's Android Keystore. The files live
 * in the app's private folder, which other apps and the gallery cannot see; even a copy of the folder is
 * unreadable without this phone's key. Nothing here is uploaded. Backups carry the photos inside the
 * password-encrypted backup file.
 */
class PhotoStore(context: Context) {
    private val dir = File(context.filesDir, "progress").apply { mkdirs() }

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

    /** Encrypts a JPEG and returns the file name it was stored under. */
    fun saveJpeg(jpeg: ByteArray): String {
        val name = UUID.randomUUID().toString() + ".enc"
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        File(dir, name).writeBytes(c.iv + c.doFinal(jpeg))
        return name
    }

    fun save(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        return saveJpeg(out.toByteArray())
    }

    /** The decrypted JPEG, or null if the file is missing or cannot be decrypted. */
    fun readJpeg(name: String): ByteArray? = runCatching {
        val data = File(dir, name).readBytes()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        c.doFinal(data, 12, data.size - 12)
    }.getOrNull()

    /** Decodes a stored photo no larger than [maxPx] on its long side. */
    fun bitmap(name: String, maxPx: Int): Bitmap? {
        val jpeg = readJpeg(name) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        return BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    fun delete(name: String) { File(dir, name).delete() }

    fun deleteAll() { dir.listFiles()?.forEach { it.delete() } }

    companion object {
        private const val ALIAS = "fitcoach_photos"
    }
}
