package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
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
    val isAdmin: Boolean = false,
    val sessionMajorVersion: Int = 1
)

@Serializable
data class LastProfilePrefill(
    val fullName: String,
    val phoneE164: String,
    val birthDate: String
)

@Serializable
internal data class EncryptedStorageEnvelope(
    val storageSchemaVersion: Int = 2,
    val ivBase64: String,
    val ciphertextBase64: String
)

interface AccountSessionStore {
    fun readSession(): AccountSession?
    fun saveSession(session: AccountSession)
    fun clearSession(destroyKey: Boolean = false)
    fun readPrefill(): LastProfilePrefill? = null
    fun savePrefill(prefill: LastProfilePrefill) {}
    fun clearPrefill() {}
}

internal interface SessionCipherKeyProvider {
    fun getExistingKey(): SecretKey?
    fun getOrCreateKey(): SecretKey
    fun deleteKey()
}

private class AndroidKeyStoreSessionKeyProvider(
    private val alias: String
) : SessionCipherKeyProvider {

    override fun getExistingKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }

    override fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    override fun deleteKey() {
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(alias)) {
                ks.deleteEntry(alias)
            }
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}

/**
 * Hardware-backed Android Keystore (AES-256-GCM) encrypted file storage inside
 * [Context.getFilesDir] (`account/session_v2.enc` and `account/prefill_v2.enc`)
 * with atomic writes, corruption tolerance, and transparent migration from v1 SharedPreferences.
 */
class EncryptedSessionStorage internal constructor(
    context: Context,
    private val keyProvider: SessionCipherKeyProvider
) : AccountSessionStore {

    constructor(context: Context) : this(
        context = context,
        keyProvider = AndroidKeyStoreSessionKeyProvider(KEY_ALIAS)
    )

    private val appContext = context.applicationContext
    private val accountDir = File(appContext.filesDir, ACCOUNT_DIR_NAME)
    private val sessionFile = File(accountDir, SESSION_FILE_NAME)
    private val prefillFile = File(accountDir, PREFILL_FILE_NAME)
    private val legacyPrefs by lazy {
        appContext.getSharedPreferences(LEGACY_PREFS_FILE, Context.MODE_PRIVATE)
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun readSession(): AccountSession? {
        if (sessionFile.exists()) {
            val decoded = readEncryptedObject(sessionFile, AccountSession.serializer())
            if (decoded == null || decoded.token.isBlank()) {
                sessionFile.delete()
                return null
            }
            return decoded
        }

        // Transparent v1 SharedPreferences -> v2 filesDir migration
        val legacyEncoded = runCatching { legacyPrefs.getString(LEGACY_KEY_CIPHERTEXT, null) }.getOrNull()
            ?: return null
        val migrated = decryptLegacySession(legacyEncoded)
        if (migrated == null || migrated.token.isBlank()) {
            legacyPrefs.edit().clear().commit()
            return null
        }
        runCatching {
            saveSession(migrated)
            legacyPrefs.edit().clear().commit()
        }
        return migrated
    }

    override fun saveSession(session: AccountSession) {
        val encodedJson = json.encodeToString(AccountSession.serializer(), session)
            .toByteArray(Charsets.UTF_8)
        writeEncryptedAtomically(sessionFile, encodedJson)
    }

    override fun clearSession(destroyKey: Boolean) {
        runCatching { sessionFile.delete() }
        runCatching {
            accountDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("$SESSION_FILE_NAME.") && file.name.endsWith(".tmp")) {
                    file.delete()
                }
            }
        }
        runCatching { legacyPrefs.edit().clear().commit() }
        if (destroyKey) {
            clearPrefill()
            keyProvider.deleteKey()
        }
    }

    override fun readPrefill(): LastProfilePrefill? {
        if (!prefillFile.exists()) return null
        val decoded = readEncryptedObject(prefillFile, LastProfilePrefill.serializer())
        if (decoded == null || decoded.phoneE164.isBlank()) {
            prefillFile.delete()
            return null
        }
        return decoded
    }

    override fun savePrefill(prefill: LastProfilePrefill) {
        val encodedJson = json.encodeToString(LastProfilePrefill.serializer(), prefill)
            .toByteArray(Charsets.UTF_8)
        writeEncryptedAtomically(prefillFile, encodedJson)
    }

    override fun clearPrefill() {
        runCatching { prefillFile.delete() }
        runCatching {
            accountDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("$PREFILL_FILE_NAME.") && file.name.endsWith(".tmp")) {
                    file.delete()
                }
            }
        }
    }

    private fun <T> readEncryptedObject(
        file: File,
        serializer: kotlinx.serialization.KSerializer<T>
    ): T? {
        return runCatching {
            val rawText = file.readText(Charsets.UTF_8)
            val envelope = json.decodeFromString(EncryptedStorageEnvelope.serializer(), rawText)
            if (envelope.storageSchemaVersion != STORAGE_SCHEMA_VERSION) {
                return null
            }
            val iv = Base64.decode(envelope.ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(envelope.ciphertextBase64, Base64.NO_WRAP)
            if (iv.size != GCM_IV_LENGTH || ciphertext.isEmpty()) {
                return null
            }
            val secretKey = keyProvider.getExistingKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintext = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
            json.decodeFromString(serializer, plaintext)
        }.getOrElse {
            runCatching { file.delete() }
            null
        }
    }

    private fun writeEncryptedAtomically(targetFile: File, plaintextUtf8: ByteArray) {
        if (!accountDir.exists()) {
            accountDir.mkdirs()
        }
        val secretKey = keyProvider.getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintextUtf8)
        val envelope = EncryptedStorageEnvelope(
            storageSchemaVersion = STORAGE_SCHEMA_VERSION,
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        )
        val encodedEnvelope = json.encodeToString(EncryptedStorageEnvelope.serializer(), envelope)
        val tempFile = File(accountDir, "${targetFile.name}.${System.nanoTime()}.tmp")
        tempFile.writeText(encodedEnvelope, Charsets.UTF_8)
        if (targetFile.exists()) {
            targetFile.delete()
        }
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
    }

    private fun decryptLegacySession(encoded: String): AccountSession? {
        return runCatching {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            if (payload.size <= GCM_IV_LENGTH) return null
            val buffer = ByteBuffer.wrap(payload)
            val iv = ByteArray(GCM_IV_LENGTH)
            buffer.get(iv)
            val ciphertext = ByteArray(buffer.remaining())
            buffer.get(ciphertext)
            val secretKey = keyProvider.getExistingKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintext = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
            json.decodeFromString(AccountSession.serializer(), plaintext)
        }.getOrNull()
    }

    internal companion object {
        const val ACCOUNT_DIR_NAME = "account"
        const val SESSION_FILE_NAME = "session_v2.enc"
        const val PREFILL_FILE_NAME = "prefill_v2.enc"
        const val STORAGE_SCHEMA_VERSION = 2
        const val LEGACY_PREFS_FILE = "account_encrypted_session"
        const val LEGACY_KEY_CIPHERTEXT = "encrypted_account_session_v1"
        const val KEY_ALIAS = "almakhzanji_account_session_aes256_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_LENGTH = 12
        const val GCM_TAG_BITS = 128
    }
}
