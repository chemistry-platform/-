package com.example.data.repository

import com.example.BuildConfig
import com.example.core.AccountSession
import com.example.core.AccountSessionStore
import com.example.core.AccountValidationResult
import com.example.core.AccountValidator
import com.example.core.BilingualMessage
import com.example.core.CountryPhoneRule
import com.example.core.LastProfilePrefill
import com.example.core.NetworkMonitor
import com.example.core.SemVer
import com.example.data.remote.AccountRemoteApi
import com.example.data.remote.AdminCountOutcome
import com.example.data.remote.AdminUsersOutcome
import com.example.data.remote.SupabaseRpcOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AccountFieldErrors(
    val fullNameError: BilingualMessage? = null,
    val phoneError: BilingualMessage? = null,
    val birthDateError: BilingualMessage? = null,
    val privacyError: BilingualMessage? = null,
    val adminCodeError: BilingualMessage? = null,
    val generalError: BilingualMessage? = null
) {
    val hasAny: Boolean
        get() = fullNameError != null ||
            phoneError != null ||
            birthDateError != null ||
            privacyError != null ||
            adminCodeError != null ||
            generalError != null
}

sealed class AccountActionResult {
    data class Success(val session: AccountSession) : AccountActionResult()
    data class ValidationFailed(val errors: AccountFieldErrors) : AccountActionResult()
    data class RemoteFailed(val message: BilingualMessage) : AccountActionResult()
}

sealed class AccountDeleteResult {
    data object Deleted : AccountDeleteResult()
    data class Failed(val message: BilingualMessage) : AccountDeleteResult()
}

class AccountRepository(
    private val sessionStore: AccountSessionStore,
    private val remoteApi: AccountRemoteApi,
    private val isOnlineCheck: () -> Boolean,
    private val appVersion: String = BuildConfig.VERSION_NAME,
    private val onClearLocalUserData: suspend () -> Unit = {}
) {
    constructor(
        sessionStore: AccountSessionStore,
        remoteApi: AccountRemoteApi,
        networkMonitor: NetworkMonitor,
        onClearLocalUserData: suspend () -> Unit
    ) : this(
        sessionStore = sessionStore,
        remoteApi = remoteApi,
        isOnlineCheck = { networkMonitor.isOnline() },
        appVersion = BuildConfig.VERSION_NAME,
        onClearLocalUserData = onClearLocalUserData
    )

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val runningMajorVersion: Int =
        SemVer.majorOf(appVersion, BuildConfig.APP_MAJOR_VERSION)

    val isServiceConfigured: Boolean
        get() = remoteApi.isConfigured

    private val _session = MutableStateFlow<AccountSession?>(null)
    val session: StateFlow<AccountSession?> = _session.asStateFlow()

    private val _forcedSignOutMessage = MutableStateFlow<BilingualMessage?>(null)
    val forcedSignOutMessage: StateFlow<BilingualMessage?> = _forcedSignOutMessage.asStateFlow()

    private val _initialPrefill = MutableStateFlow<LastProfilePrefill?>(null)
    val initialPrefill: StateFlow<LastProfilePrefill?> = _initialPrefill.asStateFlow()

    @Volatile
    private var lastValidatedAtMs: Long = 0L

    init {
        val saved = sessionStore.readSession()
        if (saved != null && runningMajorVersion > saved.sessionMajorVersion) {
            if (!saved.isAdmin &&
                saved.fullName.isNotBlank() &&
                saved.phoneE164.isNotBlank() &&
                saved.birthDate.isNotBlank()
            ) {
                val prefill = LastProfilePrefill(
                    fullName = saved.fullName,
                    phoneE164 = saved.phoneE164,
                    birthDate = saved.birthDate
                )
                sessionStore.savePrefill(prefill)
                _initialPrefill.value = prefill
            } else {
                sessionStore.clearPrefill()
                _initialPrefill.value = null
            }
            // Clear ONLY local session; preserve offline packs / history / FirstLaunchDataStore
            sessionStore.clearSession(destroyKey = false)
            _session.value = null
            _forcedSignOutMessage.value = MAJOR_UPDATE_SIGN_IN_MESSAGE
        } else {
            _session.value = saved
            if (saved == null) {
                _initialPrefill.value = sessionStore.readPrefill()
            } else {
                sessionStore.clearPrefill()
                _initialPrefill.value = null
            }
        }
    }

    fun consumeForcedSignOutMessage() {
        _forcedSignOutMessage.value = null
    }

    fun consumePrefill() {
        _initialPrefill.value = null
        sessionStore.clearPrefill()
    }

    suspend fun register(
        fullNameInput: String,
        country: CountryPhoneRule,
        phoneInput: String,
        birthDateInput: String,
        acceptedPrivacyPolicy: Boolean
    ): AccountActionResult {
        val nameCheck = AccountValidator.validateFullName(fullNameInput)
        val phoneCheck = AccountValidator.validateAndFormatPhone(country, phoneInput)
        val dateCheck = AccountValidator.validateBirthDate(birthDateInput)
        val privacyErr = if (!acceptedPrivacyPolicy) {
            BilingualMessage(
                en = "Please agree to the Privacy Policy to register.",
                ar = "يرجى الموافقة على سياسة الخصوصية لإتمام التسجيل."
            )
        } else {
            null
        }

        val errors = AccountFieldErrors(
            fullNameError = (nameCheck as? AccountValidationResult.Invalid)?.message,
            phoneError = (phoneCheck as? AccountValidationResult.Invalid)?.message,
            birthDateError = (dateCheck as? AccountValidationResult.Invalid)?.message,
            privacyError = privacyErr
        )
        if (errors.hasAny) {
            return AccountActionResult.ValidationFailed(errors)
        }

        if (!isOnlineCheck()) {
            return AccountActionResult.RemoteFailed(
                BilingualMessage(
                    en = "Internet is required to register or sign in.",
                    ar = "مطلوب اتصال بالإنترنت للتسجيل أو تسجيل الدخول."
                )
            )
        }

        val validName = (nameCheck as AccountValidationResult.Valid).value
        val validPhone = (phoneCheck as AccountValidationResult.Valid).value
        val validDate = (dateCheck as AccountValidationResult.Valid).value

        return when (val outcome = remoteApi.registerUser(validPhone, validName.displayName, validDate, appVersion)) {
            is SupabaseRpcOutcome.Success -> {
                val stamped = stampSession(outcome.session)
                sessionStore.saveSession(stamped)
                consumePrefill()
                _forcedSignOutMessage.value = null
                lastValidatedAtMs = System.currentTimeMillis()
                _session.value = stamped
                AccountActionResult.Success(stamped)
            }
            is SupabaseRpcOutcome.Error -> AccountActionResult.RemoteFailed(outcome.message)
            SupabaseRpcOutcome.UnitSuccess -> AccountActionResult.RemoteFailed(
                BilingualMessage(
                    en = "Unexpected response during registration.",
                    ar = "استجابة غير متوقعة أثناء التسجيل."
                )
            )
        }
    }

    suspend fun signIn(
        fullNameInput: String,
        country: CountryPhoneRule,
        phoneInput: String,
        birthDateInput: String
    ): AccountActionResult {
        val nameCheck = AccountValidator.validateFullName(fullNameInput)
        val phoneCheck = AccountValidator.validateAndFormatPhone(country, phoneInput)
        val dateCheck = AccountValidator.validateBirthDate(birthDateInput)

        val errors = AccountFieldErrors(
            fullNameError = (nameCheck as? AccountValidationResult.Invalid)?.message,
            phoneError = (phoneCheck as? AccountValidationResult.Invalid)?.message,
            birthDateError = (dateCheck as? AccountValidationResult.Invalid)?.message
        )
        if (errors.hasAny) {
            return AccountActionResult.ValidationFailed(errors)
        }

        if (!isOnlineCheck()) {
            return AccountActionResult.RemoteFailed(
                BilingualMessage(
                    en = "Internet is required to register or sign in.",
                    ar = "مطلوب اتصال بالإنترنت للتسجيل أو تسجيل الدخول."
                )
            )
        }

        val validName = (nameCheck as AccountValidationResult.Valid).value
        val validPhone = (phoneCheck as AccountValidationResult.Valid).value
        val validDate = (dateCheck as AccountValidationResult.Valid).value

        return when (val outcome = remoteApi.signIn(validPhone, validName.displayName, validDate, appVersion)) {
            is SupabaseRpcOutcome.Success -> {
                val stamped = stampSession(outcome.session)
                sessionStore.saveSession(stamped)
                consumePrefill()
                _forcedSignOutMessage.value = null
                lastValidatedAtMs = System.currentTimeMillis()
                _session.value = stamped
                AccountActionResult.Success(stamped)
            }
            is SupabaseRpcOutcome.Error -> AccountActionResult.RemoteFailed(outcome.message)
            SupabaseRpcOutcome.UnitSuccess -> AccountActionResult.RemoteFailed(
                BilingualMessage(
                    en = "Unexpected response during sign in.",
                    ar = "استجابة غير متوقعة أثناء تسجيل الدخول."
                )
            )
        }
    }

    suspend fun adminSignIn(
        country: CountryPhoneRule,
        phoneInput: String,
        adminCodeInput: String
    ): AccountActionResult {
        val phoneCheck = AccountValidator.validateAndFormatPhone(country, phoneInput)
        val trimmedCode = adminCodeInput.trim()
        val codeError = if (trimmedCode.isEmpty()) {
            BilingualMessage(
                en = "Enter your admin code.",
                ar = "أدخل رمز المشرف."
            )
        } else {
            null
        }

        val errors = AccountFieldErrors(
            phoneError = (phoneCheck as? AccountValidationResult.Invalid)?.message,
            adminCodeError = codeError
        )
        if (errors.hasAny) {
            return AccountActionResult.ValidationFailed(errors)
        }

        if (!isOnlineCheck()) {
            return AccountActionResult.RemoteFailed(
                BilingualMessage(
                    en = "Internet is required to sign in.",
                    ar = "مطلوب اتصال بالإنترنت لتسجيل الدخول."
                )
            )
        }

        val validPhone = (phoneCheck as AccountValidationResult.Valid).value
        return when (val outcome = remoteApi.adminSignIn(validPhone, trimmedCode, appVersion)) {
            is SupabaseRpcOutcome.Success -> {
                val stamped = stampSession(outcome.session)
                sessionStore.saveSession(stamped)
                consumePrefill()
                _forcedSignOutMessage.value = null
                lastValidatedAtMs = System.currentTimeMillis()
                _session.value = stamped
                AccountActionResult.Success(stamped)
            }
            is SupabaseRpcOutcome.Error -> AccountActionResult.RemoteFailed(outcome.message)
            SupabaseRpcOutcome.UnitSuccess -> AccountActionResult.RemoteFailed(
                BilingualMessage(
                    en = "Unexpected response during admin sign in.",
                    ar = "استجابة غير متوقعة أثناء تسجيل دخول المشرف."
                )
            )
        }
    }

    suspend fun adminCountUsers(): AdminCountOutcome {
        val current = _session.value
        if (current == null || !current.isAdmin) {
            return AdminCountOutcome.Error(
                code = "forbidden",
                message = BilingualMessage(
                    en = "Admin access required.",
                    ar = "يتطلب صلاحية المشرف."
                )
            )
        }
        if (!isOnlineCheck()) {
            return AdminCountOutcome.Error(
                code = "offline",
                message = BilingualMessage(
                    en = "Internet connection required.",
                    ar = "مطلوب اتصال بالإنترنت."
                )
            )
        }
        val outcome = remoteApi.adminCountUsers(current.token)
        if (outcome is AdminCountOutcome.Error &&
            isTerminalAdminSessionError(outcome.code, outcome.isTerminalSessionError)
        ) {
            sessionStore.clearSession(destroyKey = false)
            _forcedSignOutMessage.value = GENERIC_SESSION_ENDED_MESSAGE
            _session.value = null
        }
        return outcome
    }

    suspend fun adminListUsers(
        query: String,
        page: Int,
        pageSize: Int = 20,
        sortBy: String = "newest"
    ): AdminUsersOutcome {
        val current = _session.value
        if (current == null || !current.isAdmin) {
            return AdminUsersOutcome.Error(
                code = "forbidden",
                message = BilingualMessage(
                    en = "Admin access required.",
                    ar = "يتطلب صلاحية المشرف."
                )
            )
        }
        if (!isOnlineCheck()) {
            return AdminUsersOutcome.Error(
                code = "offline",
                message = BilingualMessage(
                    en = "Internet connection required.",
                    ar = "مطلوب اتصال بالإنترنت."
                )
            )
        }
        val outcome = remoteApi.adminListUsers(current.token, query, page, pageSize, sortBy)
        if (outcome is AdminUsersOutcome.Error &&
            isTerminalAdminSessionError(outcome.code, outcome.isTerminalSessionError)
        ) {
            sessionStore.clearSession(destroyKey = false)
            _forcedSignOutMessage.value = GENERIC_SESSION_ENDED_MESSAGE
            _session.value = null
        }
        return outcome
    }

    /**
     * Silently verifies the active session when online at launch / foreground.
     * Trusts the cached session when offline or on transient network errors.
     * Signs the user out immediately only when the server explicitly reports
     * the account is blocked or the session is expired/invalid.
     */
    suspend fun validateSessionInBackground(force: Boolean = false) {
        val current = _session.value ?: return
        if (!isOnlineCheck()) return
        val now = System.currentTimeMillis()
        if (!force && (now - lastValidatedAtMs) < 30_000L) return

        when (val outcome = remoteApi.validateSession(current.token, appVersion)) {
            is SupabaseRpcOutcome.Success -> {
                lastValidatedAtMs = now
                val stamped = stampSession(outcome.session)
                if (stamped != current) {
                    sessionStore.saveSession(stamped)
                    _session.value = stamped
                }
            }
            is SupabaseRpcOutcome.Error -> {
                if (outcome.isTerminalSessionError) {
                    sessionStore.clearSession(destroyKey = false)
                    _forcedSignOutMessage.value = if (current.isAdmin) {
                        GENERIC_SESSION_ENDED_MESSAGE
                    } else {
                        outcome.message
                    }
                    _session.value = null
                }
            }
            SupabaseRpcOutcome.UnitSuccess -> Unit
        }
    }

    fun signOut() {
        val token = _session.value?.token
        sessionStore.clearSession(destroyKey = false)
        consumePrefill()
        _forcedSignOutMessage.value = null
        _session.value = null
        lastValidatedAtMs = 0L

        if (!token.isNullOrBlank() && isOnlineCheck()) {
            backgroundScope.launch {
                runCatching { remoteApi.signOut(token) }
            }
        }
    }

    suspend fun deleteAccount(): AccountDeleteResult {
        val current = _session.value
            ?: return AccountDeleteResult.Failed(
                BilingualMessage(
                    en = "No active session found.",
                    ar = "لا توجد جلسة نشطة."
                )
            )

        if (!isOnlineCheck()) {
            return AccountDeleteResult.Failed(
                BilingualMessage(
                    en = "Internet is required to delete your account from the server.",
                    ar = "مطلوب اتصال بالإنترنت لحذف حسابك من الخادم."
                )
            )
        }

        return when (val outcome = remoteApi.deleteAccount(current.token)) {
            is SupabaseRpcOutcome.UnitSuccess,
            is SupabaseRpcOutcome.Success -> {
                sessionStore.clearSession(destroyKey = true)
                consumePrefill()
                runCatching { onClearLocalUserData() }
                _forcedSignOutMessage.value = null
                lastValidatedAtMs = 0L
                _session.value = null
                AccountDeleteResult.Deleted
            }
            is SupabaseRpcOutcome.Error -> {
                if (outcome.isTerminalSessionError) {
                    sessionStore.clearSession(destroyKey = true)
                    consumePrefill()
                    runCatching { onClearLocalUserData() }
                    _forcedSignOutMessage.value = outcome.message
                    lastValidatedAtMs = 0L
                    _session.value = null
                    AccountDeleteResult.Deleted
                } else {
                    AccountDeleteResult.Failed(outcome.message)
                }
            }
        }
    }

    private fun stampSession(session: AccountSession): AccountSession =
        session.copy(sessionMajorVersion = maxOf(session.sessionMajorVersion, runningMajorVersion))

    private fun isTerminalAdminSessionError(code: String, isTerminal: Boolean): Boolean =
        isTerminal || code == "forbidden" || code == "session_expired" || code == "invalid_session"

    internal companion object {
        val MAJOR_UPDATE_SIGN_IN_MESSAGE = BilingualMessage(
            en = "This is a major update. Please sign in again.",
            ar = "هذا تحديث رئيسي. يرجى تسجيل الدخول مرة أخرى."
        )
        val GENERIC_SESSION_ENDED_MESSAGE = BilingualMessage(
            en = "Your session has ended. Please sign in again.",
            ar = "انتهت صلاحية الجلسة. يرجى تسجيل الدخول مرة أخرى."
        )
    }
}
