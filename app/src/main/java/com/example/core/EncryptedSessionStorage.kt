package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
data class AccountSession(
    val token: String,
    val fullName: String,
    val fullNameNormalized: String,
    val phoneE164: String,
    val birthDate: String,
    val expiresAtIso: String = "",
    val isAdmin: Boolean = false
)

interface AccountSessionStore {
    fun readSession(): AccountSession?
    fun saveSession(session: AccountSession)
    fun clearSession(destroyKey: Boolean = false)
}

/**
 * Hardware-backed Android Keystore (AES-256-GCM) encrypted storage for the
 * user's session token and profile, using zero external crypto dependencies.
 */
class EncryptedSessionStorage(context: Context) : AccountSessionStore {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    private val json = Json { ignoreUnknownKeys = true }

    override fun readSession(): AccountSession? {
        val encoded = prefs.getString(KEY_CIPHERTEXT, null) ?: return null
        return runCatching {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            if (payload.size <= GCM_IV_LENGTH) {
                clearSession(destroyKey = false)
                return null
            }
            val buffer = ByteBuffer.wrap(payload)
            val iv = ByteArray(GCM_IV_LENGTH)
            buffer.get(iv)
            val ciphertext = ByteArray(buffer.remaining())
            buffer.get(ciphertext)

            val secretKey = getExistingKey() ?: run {
                clearSession(destroyKey = false)
                return null
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintext = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
            val decoded = json.decodeFromString<AccountSession>(plaintext)
            if (decoded.token.isBlank()) null else decoded
        }.getOrElse {
            clearSession(destroyKey = false)
            null
        }
    }

    override fun saveSession(session: AccountSession) {
        val encodedJson = json.encodeToString(AccountSession.serializer(), session)
            .toByteArray(Charsets.UTF_8)
        val secretKey = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(encodedJson)

        val combined = ByteBuffer.allocate(iv.size + ciphertext.size)
            .put(iv)
            .put(ciphertext)
            .array()
        val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
        prefs.edit().putString(KEY_CIPHERTEXT, encoded).commit()
    }

    override fun clearSession(destroyKey: Boolean) {
        prefs.edit().clear().commit()
        if (destroyKey) {
            runCatching {
                val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                if (ks.containsAlias(KEY_ALIAS)) {
                    ks.deleteEntry(KEY_ALIAS)
                }
            }
        }
    }

    private fun getExistingKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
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

    private companion object {
        const val PREFS_FILE = "account_encrypted_session"
        const val KEY_CIPHERTEXT = "encrypted_account_session_v1"
        const val KEY_ALIAS = "almakhzanji_account_session_aes256_v1"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_LENGTH = 12
        const val GCM_TAG_BITS = 128
    }
}
