package com.ramia.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.util.Base64
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import com.ramia.data.network.SessionTokenStore

/** Keeps API access and refresh tokens encrypted at rest with an Android Keystore key. */
class TokenVault(context: Context) : SessionTokenStore {
    private val prefs = context.applicationContext.getSharedPreferences("ramia_session", Context.MODE_PRIVATE)
    private val alias = "ramia.session.aes.v1"

    @Synchronized override fun save(access: String, refresh: String) {
        val bytes = "$access\n$refresh".toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encryptedBytes = cipher.doFinal(bytes)
        val encrypted = ByteBuffer.allocate(4 + cipher.iv.size + encryptedBytes.size)
            .putInt(cipher.iv.size).put(cipher.iv).put(encryptedBytes).array()
        prefs.edit().putString("tokens", Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply()
    }

    @Synchronized override fun read(): Pair<String, String>? = try {
        val packed = Base64.decode(prefs.getString("tokens", null), Base64.NO_WRAP)
        val buffer = ByteBuffer.wrap(packed)
        val iv = ByteArray(buffer.int).also(buffer::get)
        val ciphertext = ByteArray(buffer.remaining()).also(buffer::get)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        val parts = String(cipher.doFinal(ciphertext), Charsets.UTF_8).split('\n', limit = 2)
        if (parts.size != 2) null else parts[0] to parts[1]
    } catch (_: Exception) {
        clear()
        null
    }

    @Synchronized override fun clear() { prefs.edit().remove("tokens").apply() }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = try {
            store.getKey(alias, null) as? SecretKey
        } catch (_: UnrecoverableKeyException) {
            store.deleteEntry(alias)
            null
        }
        if (existing != null) {
            try {
                // Detect a key invalidated by lock-screen/security changes before
                // trying to persist a fresh login with the unusable alias.
                Cipher.getInstance("AES/GCM/NoPadding").init(Cipher.ENCRYPT_MODE, existing)
                return existing
            } catch (_: KeyPermanentlyInvalidatedException) {
                store.deleteEntry(alias)
            }
        }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build())
            generateKey()
        }
    }
}
