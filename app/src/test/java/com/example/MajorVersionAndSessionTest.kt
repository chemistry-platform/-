package com.example

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.core.AccountSession
import com.example.core.AccountSessionStore
import com.example.core.BilingualMessage
import com.example.core.EncryptedSessionStorage
import com.example.core.FirstLaunchDataStore
import com.example.core.LastProfilePrefill
import com.example.core.SemVer
import com.example.core.SessionCipherKeyProvider
import com.example.data.remote.AccountRemoteApi
import com.example.data.remote.AdminCountOutcome
import com.example.data.remote.AdminUsersOutcome
import com.example.data.remote.SupabaseRpcOutcome
import com.example.data.repository.AccountRepository
import com.example.ui.viewmodel.AccountTab
import com.example.ui.viewmodel.AccountViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MajorVersionAndSessionTest {

    @Test
    fun semVer_parsesAndComparesNumerically() {
        assertEquals(SemVer(1, 0, 5), SemVer.parse("v1.0.5"))
        assertEquals(SemVer(2, 10, 3), SemVer.parse("2.10.3-rc1"))
        assertEquals(1, SemVer.majorOf("1.9.4", fallback = 99))
        assertEquals(2, SemVer.majorOf("v2.0.0", fallback = 1))
        assertEquals(99, SemVer.majorOf("invalid", fallback = 99))

        assertTrue(SemVer.parse("2.0.1")!! > SemVer.parse("1.99.99")!!)
        assertTrue(SemVer.parse("1.10.0")!! > SemVer.parse("1.2.0")!!)
        assertTrue(SemVer.parse("1.0.0")!! == SemVer.parse("v1.0.0")!!)
    }

    @Test
    fun encryptedSessionStorage_usesFilesDirMigratesV1AndRecoversFromCorruption() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val accountDir = File(context.filesDir, EncryptedSessionStorage.ACCOUNT_DIR_NAME)
        accountDir.deleteRecursively()
        val legacyPrefs = context.getSharedPreferences(
            EncryptedSessionStorage.LEGACY_PREFS_FILE,
            Context.MODE_PRIVATE
        )
        legacyPrefs.edit().clear().commit()

        val testKey = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
        val keyProvider = object : SessionCipherKeyProvider {
            private var present = true
            override fun getExistingKey(): SecretKey? = if (present) testKey else null
            override fun getOrCreateKey(): SecretKey {
                present = true
                return testKey
            }
            override fun deleteKey() {
                present = false
            }
        }
        val storage = EncryptedSessionStorage(context, keyProvider)

        // 1) Save v2 session strictly inside filesDir (never cacheDir)
        val session = AccountSession(
            token = "tok-v2",
            fullName = "Nadia Samir Taha",
            fullNameNormalized = "nadia samir taha",
            phoneE164 = "+201022223333",
            birthDate = "1997-04-12",
            expiresAtIso = "2027-04-01T00:00:00Z",
            isAdmin = false,
            sessionMajorVersion = 1
        )
        storage.saveSession(session)
        val sessionFile = File(accountDir, EncryptedSessionStorage.SESSION_FILE_NAME)
        assertTrue("Session must be stored in filesDir/account", sessionFile.exists())
        assertTrue(sessionFile.absolutePath.startsWith(context.filesDir.absolutePath))
        assertFalse(File(context.cacheDir, EncryptedSessionStorage.SESSION_FILE_NAME).exists())
        assertTrue(sessionFile.readText().contains("\"storageSchemaVersion\":2"))
        assertEquals(session, storage.readSession())

        // 2) Prefill save / read / clear inside filesDir
        val prefill = LastProfilePrefill(
            fullName = "Nadia Samir Taha",
            phoneE164 = "+201022223333",
            birthDate = "1997-04-12"
        )
        storage.savePrefill(prefill)
        val prefillFile = File(accountDir, EncryptedSessionStorage.PREFILL_FILE_NAME)
        assertTrue(prefillFile.exists())
        assertEquals(prefill, storage.readPrefill())
        storage.clearPrefill()
        assertFalse(prefillFile.exists())
        assertNull(storage.readPrefill())

        // 3) Corrupt ciphertext returns null and deletes corrupted file safely
        sessionFile.writeText("{not-valid-encrypted-json}")
        assertNull(storage.readSession())
        assertFalse("Corrupted session file should be deleted", sessionFile.exists())

        // 4) Legacy v1 SharedPreferences -> v2 filesDir transparent migration
        val v1Json = """
            {"token":"tok-v1","fullName":"Tarek Ali Omar","fullNameNormalized":"tarek ali omar","phoneE164":"+201033334444","birthDate":"1990-01-02"}
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, testKey)
        val iv = cipher.iv
        val enc = cipher.doFinal(v1Json)
        val combined = ByteBuffer.allocate(iv.size + enc.size).put(iv).put(enc).array()
        legacyPrefs.edit()
            .putString(
                EncryptedSessionStorage.LEGACY_KEY_CIPHERTEXT,
                Base64.encodeToString(combined, Base64.NO_WRAP)
            )
            .commit()

        val migrated = storage.readSession()
        assertNotNull(migrated)
        assertEquals("tok-v1", migrated!!.token)
        assertEquals(1, migrated.sessionMajorVersion)
        assertTrue("Migrated v2 session file should be written", sessionFile.exists())
        assertNull(
            "Legacy SharedPreferences entry should be cleared after migration",
            legacyPrefs.getString(EncryptedSessionStorage.LEGACY_KEY_CIPHERTEXT, null)
        )
    }

    @Test
    fun minorUpdate_keepsSessionSignedInAndStampsMajorVersion() {
        val store = MemoryStore(
            AccountSession(
                token = "tok-minor",
                fullName = "Omar Adel Hassan",
                fullNameNormalized = "omar adel hassan",
                phoneE164 = "+201012345678",
                birthDate = "1993-08-21",
                isAdmin = false,
                sessionMajorVersion = 1
            )
        )
        var localCleared = false
        val repo = AccountRepository(
            sessionStore = store,
            remoteApi = DummyRemoteApi(),
            isOnlineCheck = { false },
            appVersion = "1.9.5",
            onClearLocalUserData = { localCleared = true }
        )

        assertNotNull("Minor/patch update must keep session signed in", repo.session.value)
        assertNull(repo.forcedSignOutMessage.value)
        assertNull(repo.initialPrefill.value)
        assertFalse(localCleared)
    }

    @Test
    fun majorUpdate_clearsNonAdminSessionPrefillsSignInAndPreservesFirstLaunchState() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val firstLaunchStore = FirstLaunchDataStore(context)
        firstLaunchStore.reset()
        try {
            firstLaunchStore.markFirstLaunchHandled()
            assertTrue(firstLaunchStore.firstLaunchHandled.first())

            val store = MemoryStore(
                AccountSession(
                    token = "tok-old-major",
                    fullName = "Heba Khaled Mansour",
                    fullNameNormalized = "heba khaled mansour",
                    phoneE164 = "+966501234567",
                    birthDate = "1995-11-04",
                    isAdmin = false,
                    sessionMajorVersion = 1
                )
            )
            var localCleared = false
            val repo = AccountRepository(
                sessionStore = store,
                remoteApi = DummyRemoteApi(),
                isOnlineCheck = { false },
                appVersion = "2.0.0",
                onClearLocalUserData = { localCleared = true }
            )

            // Session cleared on major bump, FirstLaunchDataStore & local data untouched
            assertNull(repo.session.value)
            assertFalse(localCleared)
            assertTrue(firstLaunchStore.firstLaunchHandled.first())
            assertEquals(
                "This is a major update. Please sign in again.",
                repo.forcedSignOutMessage.value?.en
            )

            val prefill = store.readPrefill()
            assertNotNull(prefill)
            assertEquals("Heba Khaled Mansour", prefill!!.fullName)
            assertEquals("+966501234567", prefill.phoneE164)
            assertEquals("1995-11-04", prefill.birthDate)

            // AccountViewModel switches to SIGN_IN and prefills all three fields
            val vm = AccountViewModel(repo)
            val deadline = System.currentTimeMillis() + 2_000L
            while (vm.uiState.value.fullName.isEmpty() && System.currentTimeMillis() < deadline) {
                Thread.sleep(10)
            }
            val state = vm.uiState.value
            assertEquals(AccountTab.SIGN_IN, state.selectedTab)
            assertFalse(state.isAdminMode)
            assertEquals("Heba Khaled Mansour", state.fullName)
            assertEquals("SA", state.selectedCountry.isoCode)
            assertEquals("501234567", state.phoneNumber)
            assertEquals("1995-11-04", state.birthDate)
        } finally {
            firstLaunchStore.reset()
        }
    }

    @Test
    fun majorUpdate_clearsAdminSessionWithoutSavingPrefill() {
        val store = MemoryStore(
            AccountSession(
                token = "tok-admin",
                fullName = "Admin",
                fullNameNormalized = "admin",
                phoneE164 = "+201099998888",
                birthDate = "1970-01-01",
                isAdmin = true,
                sessionMajorVersion = 1
            )
        )
        val repo = AccountRepository(
            sessionStore = store,
            remoteApi = DummyRemoteApi(),
            isOnlineCheck = { false },
            appVersion = "2.0.0"
        )

        assertNull(repo.session.value)
        assertNull("Admin session must never be saved to prefill", store.readPrefill())
        assertNull(repo.initialPrefill.value)
    }

    private class MemoryStore(initialSession: AccountSession?) : AccountSessionStore {
        private var session: AccountSession? = initialSession
        private var prefill: LastProfilePrefill? = null
        override fun readSession(): AccountSession? = session
        override fun saveSession(session: AccountSession) { this.session = session }
        override fun clearSession(destroyKey: Boolean) {
            this.session = null
            if (destroyKey) this.prefill = null
        }
        override fun readPrefill(): LastProfilePrefill? = prefill
        override fun savePrefill(prefill: LastProfilePrefill) { this.prefill = prefill }
        override fun clearPrefill() { this.prefill = null }
    }

    private class DummyRemoteApi : AccountRemoteApi {
        private fun offline() = SupabaseRpcOutcome.Error("offline", BilingualMessage("Offline", "غير متصل"))
        override suspend fun registerUser(phoneE164: String, fullName: String, birthDateIso: String, appVersion: String) = offline()
        override suspend fun signIn(phoneE164: String, fullName: String, birthDateIso: String, appVersion: String) = offline()
        override suspend fun validateSession(token: String, appVersion: String) = offline()
        override suspend fun signOut(token: String) = offline()
        override suspend fun deleteAccount(token: String) = offline()
        override suspend fun adminSignIn(phoneE164: String, adminCode: String, appVersion: String) = offline()
        override suspend fun adminCountUsers(token: String) = AdminCountOutcome.Error("offline", BilingualMessage("Offline", "غير متصل"))
        override suspend fun adminListUsers(token: String, query: String, page: Int, pageSize: Int, sortBy: String) =
            AdminUsersOutcome.Error("offline", BilingualMessage("Offline", "غير متصل"))
    }
}
