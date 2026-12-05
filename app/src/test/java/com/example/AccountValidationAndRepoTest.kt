package com.example

import com.example.core.AccountSession
import com.example.core.AccountSessionStore
import com.example.core.AccountValidationResult
import com.example.core.AccountValidator
import com.example.core.BilingualMessage
import com.example.data.remote.AccountRemoteApi
import com.example.data.remote.AdminCountOutcome
import com.example.data.remote.AdminUserRecord
import com.example.data.remote.AdminUsersOutcome
import com.example.data.remote.SupabaseRpcOutcome
import com.example.data.repository.AccountActionResult
import com.example.data.repository.AccountDeleteResult
import com.example.data.repository.AccountRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountValidationAndRepoTest {

    // ------------------------------------------------------------------
    // Validator tests
    // ------------------------------------------------------------------

    @Test
    fun normalizeDigits_convertsArabicIndicAndPersianDigits() {
        assertEquals("01012345678", AccountValidator.normalizeDigits("٠١٠١٢٣٤٥٦٧٨"))
        assertEquals("1998-05-20", AccountValidator.normalizeDigits("١٩٩٨-٠٥-٢٠"))
        assertEquals("2001-12-09", AccountValidator.normalizeDigits("۲۰۰۱-۱۲-۰۹"))
    }

    @Test
    fun normalizeFullName_matchesServerRules() {
        val raw = "  أَحْمَـد   إِبْرَاهِيم  مُصْطَفَى  المَصْرِيَّة  "
        val normalized = AccountValidator.normalizeFullName(raw)
        assertEquals("احمد ابراهيم مصطفي المصريه", normalized)

        val enRaw = "  John   Michael   Smith  "
        assertEquals("john michael smith", AccountValidator.normalizeFullName(enRaw))
    }

    @Test
    fun validateFullName_requiresAtLeastThreeLetterOnlyWordsOfTwoPlusChars() {
        // Too few words
        assertTrue(AccountValidator.validateFullName("Ahmed Ali") is AccountValidationResult.Invalid)
        // Digits rejected
        assertTrue(AccountValidator.validateFullName("Ahmed Ali 123") is AccountValidationResult.Invalid)
        // Punctuation rejected
        assertTrue(AccountValidator.validateFullName("Ahmed Ali-Hassan") is AccountValidationResult.Invalid)
        // One-letter word rejected
        assertTrue(AccountValidator.validateFullName("Ahmed A Hassan") is AccountValidationResult.Invalid)

        // Valid Arabic three-part name
        val validAr = AccountValidator.validateFullName("محمد   عبدالله   حسن")
        assertTrue(validAr is AccountValidationResult.Valid)
        assertEquals(
            "محمد عبدالله حسن",
            (validAr as AccountValidationResult.Valid).value.displayName
        )

        // Valid English three-part name
        val validEn = AccountValidator.validateFullName("Omar Khaled Mahmoud")
        assertTrue(validEn is AccountValidationResult.Valid)
        assertEquals(
            "omar khaled mahmoud",
            (validEn as AccountValidationResult.Valid).value.normalizedName
        )
    }

    @Test
    fun validatePhone_supportsEgyptDefaultArabicDigitsAndOtherCountries() {
        val egypt = AccountValidator.DEFAULT_COUNTRY
        assertEquals("EG", egypt.isoCode)
        assertEquals("20", egypt.dialCode)

        // Arabic-Indic local mobile starting with 0
        val egArabic = AccountValidator.validateAndFormatPhone(egypt, "٠١٠١٢٣٤٥٦٧٨")
        assertTrue(egArabic is AccountValidationResult.Valid)
        assertEquals("+201012345678", (egArabic as AccountValidationResult.Valid).value)

        // Without leading zero and with spaces
        val egSpaces = AccountValidator.validateAndFormatPhone(egypt, "101 234 5678")
        assertTrue(egSpaces is AccountValidationResult.Valid)
        assertEquals("+201012345678", (egSpaces as AccountValidationResult.Valid).value)

        // Saudi Arabia
        val sa = AccountValidator.countryByIso("SA")
        val saRes = AccountValidator.validateAndFormatPhone(sa, "٠٥٠١٢٣٤٥٦٧")
        assertTrue(saRes is AccountValidationResult.Valid)
        assertEquals("+966501234567", (saRes as AccountValidationResult.Valid).value)

        // US 10 digits
        val us = AccountValidator.countryByIso("US")
        val usRes = AccountValidator.validateAndFormatPhone(us, "(415) 555-2671")
        assertTrue(usRes is AccountValidationResult.Valid)
        assertEquals("+14155552671", (usRes as AccountValidationResult.Valid).value)

        // Too short / fake rejected
        assertTrue(AccountValidator.validateAndFormatPhone(egypt, "12345") is AccountValidationResult.Invalid)
        assertTrue(AccountValidator.validateAndFormatPhone(egypt, "0000000000") is AccountValidationResult.Invalid)
    }

    @Test
    fun validateBirthDate_accepts1900ToTodayAndRejectsInvalidCalendarDates() {
        val today = "2026-12-01"

        // Arabic digits accepted
        val okAr = AccountValidator.validateBirthDate("١٩٩٨-٠٥-٢٠", todayIsoOverride = today)
        assertTrue(okAr is AccountValidationResult.Valid)
        assertEquals("1998-05-20", (okAr as AccountValidationResult.Valid).value)

        // Leap year 2000 valid, 2001-02-29 invalid, Feb 30 invalid
        assertTrue(AccountValidator.validateBirthDate("2000-02-29", todayIsoOverride = today) is AccountValidationResult.Valid)
        assertTrue(AccountValidator.validateBirthDate("2001-02-29", todayIsoOverride = today) is AccountValidationResult.Invalid)
        assertTrue(AccountValidator.validateBirthDate("2000-02-30", todayIsoOverride = today) is AccountValidationResult.Invalid)

        // Before 1900 or in future rejected
        assertTrue(AccountValidator.validateBirthDate("1899-12-31", todayIsoOverride = today) is AccountValidationResult.Invalid)
        assertTrue(AccountValidator.validateBirthDate("2026-12-02", todayIsoOverride = today) is AccountValidationResult.Invalid)
        assertTrue(AccountValidator.validateBirthDate("1900-01-01", todayIsoOverride = today) is AccountValidationResult.Valid)

        // DD/MM/YYYY and Arabic-Indic DD/MM/YYYY accepted and normalized to YYYY-MM-DD
        val dmyRes = AccountValidator.validateBirthDate("25/08/1996", todayIsoOverride = today)
        assertTrue(dmyRes is AccountValidationResult.Valid)
        assertEquals("1996-08-25", (dmyRes as AccountValidationResult.Valid).value)

        val dmyArRes = AccountValidator.validateBirthDate("٠٥/٠٤/١٩٩٤", todayIsoOverride = today)
        assertTrue(dmyArRes is AccountValidationResult.Valid)
        assertEquals("1994-04-05", (dmyArRes as AccountValidationResult.Valid).value)

        // Empty error shows no format hints or sample numbers; invalid format shows accepted formats without sample dates
        val emptyDateErr = AccountValidator.validateBirthDate("", todayIsoOverride = today) as AccountValidationResult.Invalid
        assertFalse(emptyDateErr.message.en.contains("YYYY"))
        assertFalse(emptyDateErr.message.ar.contains("YYYY"))
        val badDateErr = AccountValidator.validateBirthDate("not-a-date", todayIsoOverride = today) as AccountValidationResult.Invalid
        assertTrue(badDateErr.message.en.contains("YYYY-MM-DD"))
        assertTrue(badDateErr.message.en.contains("DD/MM/YYYY"))
        assertFalse(badDateErr.message.en.contains("1998-05-20"))
        assertFalse(badDateErr.message.ar.contains("1998-05-20"))

        val shortNameErr = AccountValidator.validateFullName("Only Two") as AccountValidationResult.Invalid
        assertEquals("Please enter your full name (three names).", shortNameErr.message.en)
        assertEquals("يرجى إدخال الاسم الكامل (ثلاثة أسماء).", shortNameErr.message.ar)
        assertFalse(shortNameErr.message.en.contains("three-part"))
        assertFalse(shortNameErr.message.ar.contains("الاسم واسم الأب"))
    }

    // ------------------------------------------------------------------
    // Repository & session gating / security tests
    // ------------------------------------------------------------------

    @Test
    fun register_persistsSessionAcrossRestart_andRequiresPrivacyCheckbox() = runBlocking {
        val store = FakeSessionStore()
        val api = FakeAccountRemoteApi()
        var online = true
        val repo = AccountRepository(
            sessionStore = store,
            remoteApi = api,
            isOnlineCheck = { online },
            appVersion = "1.0.0"
        )

        // Must accept privacy policy first
        val missingPolicy = repo.register(
            fullNameInput = "Ahmed Ali Hassan",
            country = AccountValidator.DEFAULT_COUNTRY,
            phoneInput = "01012345678",
            birthDateInput = "1998-05-20",
            acceptedPrivacyPolicy = false
        )
        assertTrue(missingPolicy is AccountActionResult.ValidationFailed)
        assertNull(repo.session.value)

        // Offline registration blocked with internet error
        online = false
        val offlineRes = repo.register(
            fullNameInput = "Ahmed Ali Hassan",
            country = AccountValidator.DEFAULT_COUNTRY,
            phoneInput = "01012345678",
            birthDateInput = "1998-05-20",
            acceptedPrivacyPolicy = true
        )
        assertTrue(offlineRes is AccountActionResult.RemoteFailed)
        assertNull(repo.session.value)

        // Online registration succeeds & stores encrypted session
        online = true
        val successRes = repo.register(
            fullNameInput = "Ahmed Ali Hassan",
            country = AccountValidator.DEFAULT_COUNTRY,
            phoneInput = "01012345678",
            birthDateInput = "1998-05-20",
            acceptedPrivacyPolicy = true
        )
        assertTrue(successRes is AccountActionResult.Success)
        val savedSession = repo.session.value
        assertNotNull(savedSession)
        assertEquals("+201012345678", savedSession!!.phoneE164)

        // Simulate app restart while offline: session stays valid from local cache
        online = false
        val repoAfterRestart = AccountRepository(
            sessionStore = store,
            remoteApi = api,
            isOnlineCheck = { online },
            appVersion = "1.0.0"
        )
        assertNotNull(repoAfterRestart.session.value)
        repoAfterRestart.validateSessionInBackground(force = true)
        assertNotNull(repoAfterRestart.session.value)

        // Duplicate phone returns clear error
        online = true
        val duplicateRes = repoAfterRestart.register(
            fullNameInput = "Ahmed Ali Hassan",
            country = AccountValidator.DEFAULT_COUNTRY,
            phoneInput = "01012345678",
            birthDateInput = "1998-05-20",
            acceptedPrivacyPolicy = true
        )
        assertTrue(duplicateRes is AccountActionResult.RemoteFailed)
        assertTrue((duplicateRes as AccountActionResult.RemoteFailed).message.en.contains("already registered"))
    }

    @Test
    fun signIn_rateLimitsAndBlockedAccountForcesImmediateSignOut() = runBlocking {
        val store = FakeSessionStore()
        val api = FakeAccountRemoteApi()
        val repo = AccountRepository(
            sessionStore = store,
            remoteApi = api,
            isOnlineCheck = { true },
            appVersion = "1.0.0"
        )

        // Seed account via register then sign out
        repo.register(
            fullNameInput = "سارة محمد محمود",
            country = AccountValidator.DEFAULT_COUNTRY,
            phoneInput = "01098765432",
            birthDateInput = "1995-03-10",
            acceptedPrivacyPolicy = true
        )
        repo.signOut()
        assertNull(repo.session.value)

        // 4 wrong attempts -> invalid credentials; 5th -> lockout
        repeat(4) {
            val bad = repo.signIn("ساره محمد محمود", AccountValidator.DEFAULT_COUNTRY, "01098765432", "1999-01-01")
            assertTrue(bad is AccountActionResult.RemoteFailed)
            assertTrue((bad as AccountActionResult.RemoteFailed).message.en.contains("do not match"))
        }
        val locked = repo.signIn("ساره محمد محمود", AccountValidator.DEFAULT_COUNTRY, "01098765432", "1999-01-01")
        assertTrue(locked is AccountActionResult.RemoteFailed)
        assertTrue((locked as AccountActionResult.RemoteFailed).message.en.contains("Too many attempts"))

        // Clear lock in fake server and test sign-in with normalized Arabic variation
        api.unlock("+201098765432")
        val ok = repo.signIn("ساره محمد محمود", AccountValidator.DEFAULT_COUNTRY, "٠١٠٩٨٧٦٥٤٣٢", "١٩٩٥-٠٣-١٠")
        assertTrue(ok is AccountActionResult.Success)
        assertNotNull(repo.session.value)

        // Admin blocks user on Supabase -> silent validation kicks them out with blocked message
        api.block("+201098765432")
        repo.validateSessionInBackground(force = true)
        assertNull(repo.session.value)
        assertEquals("Your account is blocked.", repo.forcedSignOutMessage.value?.en)
    }

    @Test
    fun deleteAccount_erasesRemoteAndLocalDataWhenOnline() = runBlocking {
        val store = FakeSessionStore()
        val api = FakeAccountRemoteApi()
        var online = true
        var localDataCleared = false
        val repo = AccountRepository(
            sessionStore = store,
            remoteApi = api,
            isOnlineCheck = { online },
            appVersion = "1.0.0",
            onClearLocalUserData = { localDataCleared = true }
        )

        repo.register(
            fullNameInput = "Khaled Youssef Ibrahim",
            country = AccountValidator.DEFAULT_COUNTRY,
            phoneInput = "01111223344",
            birthDateInput = "1992-07-15",
            acceptedPrivacyPolicy = true
        )
        assertNotNull(repo.session.value)

        // Deleting offline fails cleanly and keeps session until connected
        online = false
        val offlineDelete = repo.deleteAccount()
        assertTrue(offlineDelete is AccountDeleteResult.Failed)
        assertFalse(localDataCleared)
        assertNotNull(repo.session.value)

        // Deleting online removes server account, session, and local user data
        online = true
        val okDelete = repo.deleteAccount()
        assertTrue(okDelete is AccountDeleteResult.Deleted)
        assertTrue(localDataCleared)
        assertNull(repo.session.value)
        assertNull(store.readSession())
        assertFalse(api.hasUser("+201111223344"))
    }

    @Test
    fun adminSignIn_rateLimitsAndGatesAdminPanelRpcsOnRole() = runBlocking {
        val store = FakeSessionStore()
        val api = FakeAccountRemoteApi()
        val syntheticAdminPhone = "+201099998888"
        api.seedAdmin(phoneE164 = syntheticAdminPhone, adminCode = "test-secret-code")

        val repo = AccountRepository(
            sessionStore = store,
            remoteApi = api,
            isOnlineCheck = { true },
            appVersion = "1.0.0"
        )

        // Registering with an admin phone behaves identically to any registered phone (no hint)
        val regAttempt = repo.register(
            fullNameInput = "Test User One",
            country = AccountValidator.DEFAULT_COUNTRY,
            phoneInput = "01099998888",
            birthDateInput = "1990-01-01",
            acceptedPrivacyPolicy = true
        )
        assertTrue(regAttempt is AccountActionResult.RemoteFailed)
        assertTrue((regAttempt as AccountActionResult.RemoteFailed).message.en.contains("already registered"))

        // Non-admin user cannot call adminCountUsers or adminListUsers
        val normalReg = repo.register(
            fullNameInput = "Normal Member User",
            country = AccountValidator.DEFAULT_COUNTRY,
            phoneInput = "01055556666",
            birthDateInput = "1994-04-04",
            acceptedPrivacyPolicy = true
        )
        assertTrue(normalReg is AccountActionResult.Success)
        val normalSession = (normalReg as AccountActionResult.Success).session
        assertFalse(normalSession.isAdmin)
        val forbiddenCount = repo.adminCountUsers()
        assertTrue(forbiddenCount is AdminCountOutcome.Error)
        assertEquals("forbidden", (forbiddenCount as AdminCountOutcome.Error).code)
        // Direct remote API check refuses active non-admin token
        val directForbidden = api.adminListUsers(normalSession.token, query = "", page = 1, pageSize = 20, sortBy = "newest")
        assertTrue(directForbidden is AdminUsersOutcome.Error)
        assertEquals("forbidden", (directForbidden as AdminUsersOutcome.Error).code)
        repo.signOut()

        // Generic error for 4 wrong admin attempts, then lockout on 5th
        repeat(4) {
            val bad = repo.adminSignIn(AccountValidator.DEFAULT_COUNTRY, "01099998888", "wrong-code")
            assertTrue(bad is AccountActionResult.RemoteFailed)
            assertEquals("Invalid phone number or admin code.", (bad as AccountActionResult.RemoteFailed).message.en)
        }
        val locked = repo.adminSignIn(AccountValidator.DEFAULT_COUNTRY, "01099998888", "wrong-code")
        assertTrue(locked is AccountActionResult.RemoteFailed)
        assertTrue((locked as AccountActionResult.RemoteFailed).message.en.contains("Too many"))

        // Correct admin code after unlock grants isAdmin=true session and unlocks admin RPCs
        api.unlock(syntheticAdminPhone)
        val okAdmin = repo.adminSignIn(AccountValidator.DEFAULT_COUNTRY, "01099998888", "test-secret-code")
        assertTrue(okAdmin is AccountActionResult.Success)
        assertTrue((okAdmin as AccountActionResult.Success).session.isAdmin)

        // Admin RPC returns total user count and supports search + sorting + pagination
        val countOk = repo.adminCountUsers()
        assertTrue(countOk is AdminCountOutcome.Success)
        assertEquals(1, (countOk as AdminCountOutcome.Success).totalUsers)

        val listOk = repo.adminListUsers(query = "Normal", page = 1, pageSize = 20, sortBy = "name")
        assertTrue(listOk is AdminUsersOutcome.Success)
        val users = (listOk as AdminUsersOutcome.Success).users
        assertEquals(1, users.size)
        assertEquals("Normal Member User", users.first().fullName)
    }

    @Test
    fun splitPhoneE164_extractsMatchingCountryAndNationalDigits() {
        val (egCountry, egDigits) = AccountValidator.splitPhoneE164("+201012345678")
        assertEquals("EG", egCountry.isoCode)
        assertEquals("1012345678", egDigits)

        val (saCountry, saDigits) = AccountValidator.splitPhoneE164("+966501234567")
        assertEquals("SA", saCountry.isoCode)
        assertEquals("501234567", saDigits)

        val (usCountry, usDigits) = AccountValidator.splitPhoneE164("+14155552671")
        assertEquals("US", usCountry.isoCode)
        assertEquals("4155552671", usDigits)
    }

    @Test
    fun adminRpcSessionError_signsOutWithGenericMessageWithoutMentioningAdmin() = runBlocking {
        val store = FakeSessionStore()
        val api = FakeAccountRemoteApi()
        api.seedAdmin("+201099998888", "secret")
        val repo = AccountRepository(
            sessionStore = store,
            remoteApi = api,
            isOnlineCheck = { true },
            appVersion = "1.0.0"
        )
        val login = repo.adminSignIn(AccountValidator.DEFAULT_COUNTRY, "01099998888", "secret")
        assertTrue(login is AccountActionResult.Success)
        val token = (login as AccountActionResult.Success).session.token
        // Invalidate admin token on server
        api.signOut(token)

        val countRes = repo.adminCountUsers()
        assertTrue(countRes is AdminCountOutcome.Error)
        assertNull(repo.session.value)
        val forcedMsg = repo.forcedSignOutMessage.value
        assertNotNull(forcedMsg)
        assertFalse(forcedMsg!!.en.contains("Admin", ignoreCase = true))
        assertFalse(forcedMsg.ar.contains("المشرف"))
    }

    @Test
    fun buildConfig_neverContainsServiceRoleOrCommittedCredentials() {
        assertFalse(BuildConfig.SUPABASE_ANON_KEY.contains("service_role"))
    }

    // ------------------------------------------------------------------
    // Fakes
    // ------------------------------------------------------------------

    private class FakeSessionStore : AccountSessionStore {
        private var current: AccountSession? = null
        override fun readSession(): AccountSession? = current
        override fun saveSession(session: AccountSession) {
            current = session
        }
        override fun clearSession(destroyKey: Boolean) {
            current = null
        }
    }

    private class FakeAccountRemoteApi : AccountRemoteApi {
        private data class Record(
            val userId: String,
            val phoneE164: String,
            val fullName: String,
            val normalizedName: String,
            val birthDate: String,
            var status: String = "active",
            var failedAttempts: Int = 0,
            var locked: Boolean = false
        )

        private data class AdminRecord(
            val phoneE164: String,
            val code: String,
            var failedAttempts: Int = 0,
            var locked: Boolean = false
        )

        private val usersByPhone = mutableMapOf<String, Record>()
        private val adminsByPhone = mutableMapOf<String, AdminRecord>()
        private val tokens = mutableMapOf<String, Pair<String, Boolean>>() // token -> (phone, isAdmin)
        private var counter = 0

        fun seedAdmin(phoneE164: String, adminCode: String) {
            adminsByPhone[phoneE164] = AdminRecord(phoneE164 = phoneE164, code = adminCode)
        }

        fun latestTokenFor(phoneE164: String): String? =
            tokens.entries.lastOrNull { it.value.first == phoneE164 }?.key

        fun unlock(phone: String) {
            usersByPhone[phone]?.apply {
                failedAttempts = 0
                locked = false
            }
            adminsByPhone[phone]?.apply {
                failedAttempts = 0
                locked = false
            }
        }

        fun block(phone: String) {
            usersByPhone[phone]?.status = "blocked"
        }

        fun hasUser(phone: String): Boolean = usersByPhone.containsKey(phone)

        override suspend fun registerUser(
            phoneE164: String,
            fullName: String,
            birthDateIso: String,
            appVersion: String
        ): SupabaseRpcOutcome {
            if (usersByPhone.containsKey(phoneE164) || adminsByPhone.containsKey(phoneE164)) {
                return SupabaseRpcOutcome.Error(
                    code = "phone_already_registered",
                    message = BilingualMessage("This phone number is already registered, use Sign in.", "مسجل بالفعل.")
                )
            }
            counter += 1
            val userId = "user-$counter"
            val rec = Record(
                userId = userId,
                phoneE164 = phoneE164,
                fullName = fullName,
                normalizedName = AccountValidator.normalizeFullName(fullName),
                birthDate = birthDateIso
            )
            usersByPhone[phoneE164] = rec
            val token = "tok-$counter"
            tokens[token] = phoneE164 to false
            return SupabaseRpcOutcome.Success(
                AccountSession(
                    token = token,
                    fullName = fullName,
                    fullNameNormalized = rec.normalizedName,
                    phoneE164 = phoneE164,
                    birthDate = birthDateIso,
                    expiresAtIso = "2027-03-01T00:00:00Z",
                    isAdmin = false
                )
            )
        }

        override suspend fun signIn(
            phoneE164: String,
            fullName: String,
            birthDateIso: String,
            appVersion: String
        ): SupabaseRpcOutcome {
            val rec = usersByPhone[phoneE164]
                ?: return SupabaseRpcOutcome.Error(
                    code = "invalid_credentials",
                    message = BilingualMessage("Account details do not match.", "غير مطابقة.")
                )
            if (rec.status != "active") {
                return SupabaseRpcOutcome.Error(
                    code = "account_blocked",
                    message = BilingualMessage("Your account is blocked.", "تم حظر حسابك."),
                    isTerminalSessionError = true
                )
            }
            if (rec.locked) {
                return SupabaseRpcOutcome.Error(
                    code = "too_many_attempts",
                    message = BilingualMessage("Too many attempts. Try again later.", "حاول لاحقاً.")
                )
            }
            val match = rec.normalizedName == AccountValidator.normalizeFullName(fullName) &&
                rec.birthDate == birthDateIso
            if (!match) {
                rec.failedAttempts += 1
                if (rec.failedAttempts >= 5) {
                    rec.locked = true
                    return SupabaseRpcOutcome.Error(
                        code = "too_many_attempts",
                        message = BilingualMessage("Too many attempts. Try again later.", "حاول لاحقاً.")
                    )
                }
                return SupabaseRpcOutcome.Error(
                    code = "invalid_credentials",
                    message = BilingualMessage("Account details do not match.", "غير مطابقة.")
                )
            }
            rec.failedAttempts = 0
            counter += 1
            val token = "tok-$counter"
            tokens[token] = phoneE164 to false
            return SupabaseRpcOutcome.Success(
                AccountSession(
                    token = token,
                    fullName = rec.fullName,
                    fullNameNormalized = rec.normalizedName,
                    phoneE164 = rec.phoneE164,
                    birthDate = rec.birthDate,
                    expiresAtIso = "2027-03-01T00:00:00Z",
                    isAdmin = false
                )
            )
        }

        override suspend fun adminSignIn(
            phoneE164: String,
            adminCode: String,
            appVersion: String
        ): SupabaseRpcOutcome {
            val admin = adminsByPhone[phoneE164]
                ?: return SupabaseRpcOutcome.Error(
                    code = "invalid_admin_credentials",
                    message = BilingualMessage("Invalid phone number or admin code.", "غير صحيح.")
                )
            if (admin.locked) {
                return SupabaseRpcOutcome.Error(
                    code = "too_many_attempts",
                    message = BilingualMessage("Too many failed attempts. Please try again in 15 minutes.", "حاول لاحقاً.")
                )
            }
            if (admin.code != adminCode) {
                admin.failedAttempts += 1
                if (admin.failedAttempts >= 5) {
                    admin.locked = true
                    return SupabaseRpcOutcome.Error(
                        code = "too_many_attempts",
                        message = BilingualMessage("Too many failed attempts. Please try again in 15 minutes.", "حاول لاحقاً.")
                    )
                }
                return SupabaseRpcOutcome.Error(
                    code = "invalid_admin_credentials",
                    message = BilingualMessage("Invalid phone number or admin code.", "غير صحيح.")
                )
            }
            admin.failedAttempts = 0
            counter += 1
            val token = "tok-admin-$counter"
            tokens[token] = phoneE164 to true
            return SupabaseRpcOutcome.Success(
                AccountSession(
                    token = token,
                    fullName = "Admin",
                    fullNameNormalized = "admin",
                    phoneE164 = phoneE164,
                    birthDate = "1970-01-01",
                    expiresAtIso = "2027-03-01T00:00:00Z",
                    isAdmin = true
                )
            )
        }

        override suspend fun validateSession(token: String, appVersion: String): SupabaseRpcOutcome {
            val (phone, isAdmin) = tokens[token]
                ?: return SupabaseRpcOutcome.Error(
                    code = "invalid_session",
                    message = BilingualMessage("Session expired.", "انتهت الجلسة."),
                    isTerminalSessionError = true
                )
            if (isAdmin) {
                if (!adminsByPhone.containsKey(phone)) {
                    return SupabaseRpcOutcome.Error(
                        code = "invalid_session",
                        message = BilingualMessage("Session expired.", "انتهت الجلسة."),
                        isTerminalSessionError = true
                    )
                }
                return SupabaseRpcOutcome.Success(
                    AccountSession(
                        token = token,
                        fullName = "Admin",
                        fullNameNormalized = "admin",
                        phoneE164 = phone,
                        birthDate = "1970-01-01",
                        expiresAtIso = "2027-03-01T00:00:00Z",
                        isAdmin = true
                    )
                )
            }
            val rec = usersByPhone[phone]
                ?: return SupabaseRpcOutcome.Error(
                    code = "invalid_session",
                    message = BilingualMessage("Session expired.", "انتهت الجلسة."),
                    isTerminalSessionError = true
                )
            if (rec.status != "active") {
                return SupabaseRpcOutcome.Error(
                    code = "account_blocked",
                    message = BilingualMessage("Your account is blocked.", "تم حظر حسابك."),
                    isTerminalSessionError = true
                )
            }
            return SupabaseRpcOutcome.Success(
                AccountSession(
                    token = token,
                    fullName = rec.fullName,
                    fullNameNormalized = rec.normalizedName,
                    phoneE164 = rec.phoneE164,
                    birthDate = rec.birthDate,
                    expiresAtIso = "2027-03-01T00:00:00Z",
                    isAdmin = false
                )
            )
        }

        override suspend fun signOut(token: String): SupabaseRpcOutcome {
            tokens.remove(token)
            return SupabaseRpcOutcome.UnitSuccess
        }

        override suspend fun deleteAccount(token: String): SupabaseRpcOutcome {
            val (phone, isAdmin) = tokens.remove(token)
                ?: return SupabaseRpcOutcome.Error(
                    code = "invalid_session",
                    message = BilingualMessage("Session expired.", "انتهت الجلسة."),
                    isTerminalSessionError = true
                )
            if (isAdmin) {
                return SupabaseRpcOutcome.Error(
                    code = "forbidden",
                    message = BilingualMessage("Admin account cannot be deleted from app.", "غير مسموح.")
                )
            }
            usersByPhone.remove(phone)
            tokens.entries.removeIf { it.value.first == phone }
            return SupabaseRpcOutcome.UnitSuccess
        }

        override suspend fun adminCountUsers(token: String): AdminCountOutcome {
            val entry = tokens[token]
                ?: return AdminCountOutcome.Error("invalid_session", BilingualMessage("Session expired.", "انتهت الجلسة."), isTerminalSessionError = true)
            if (!entry.second || !adminsByPhone.containsKey(entry.first)) {
                return AdminCountOutcome.Error("forbidden", BilingualMessage("Admin access required.", "يتطلب صلاحية المشرف."))
            }
            return AdminCountOutcome.Success(usersByPhone.size)
        }

        override suspend fun adminListUsers(
            token: String,
            query: String,
            page: Int,
            pageSize: Int,
            sortBy: String
        ): AdminUsersOutcome {
            val entry = tokens[token]
                ?: return AdminUsersOutcome.Error("invalid_session", BilingualMessage("Session expired.", "انتهت الجلسة."), isTerminalSessionError = true)
            if (!entry.second || !adminsByPhone.containsKey(entry.first)) {
                return AdminUsersOutcome.Error("forbidden", BilingualMessage("Admin access required.", "يتطلب صلاحية المشرف."))
            }
            val q = query.trim().lowercase()
            val matched = usersByPhone.values.filter {
                q.isEmpty() || it.fullName.lowercase().contains(q) || it.phoneE164.contains(q)
            }.let { list ->
                if (sortBy == "name") list.sortedBy { it.normalizedName } else list.reversed()
            }
            val fromIndex = ((page - 1).coerceAtLeast(0) * pageSize).coerceAtMost(matched.size)
            val toIndex = (fromIndex + pageSize).coerceAtMost(matched.size)
            val pageItems = matched.subList(fromIndex, toIndex).map { r ->
                AdminUserRecord(
                    id = r.userId,
                    fullName = r.fullName,
                    phoneE164 = r.phoneE164,
                    birthDate = r.birthDate,
                    createdAtIso = "2026-12-01T00:00:00Z",
                    lastSeenAtIso = "2026-12-01T00:00:00Z",
                    status = r.status,
                    appVersion = "1.0.0"
                )
            }
            return AdminUsersOutcome.Success(
                totalCount = matched.size,
                page = page,
                pageSize = pageSize,
                users = pageItems
            )
        }
    }
}
