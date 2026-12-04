package com.example.data.remote

import com.example.BuildConfig
import com.example.core.AccountSession
import com.example.core.BilingualMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class SupabaseRpcOutcome {
    data class Success(val session: AccountSession) : SupabaseRpcOutcome()
    data object UnitSuccess : SupabaseRpcOutcome()
    data class Error(
        val code: String,
        val message: BilingualMessage,
        val isTerminalSessionError: Boolean = false
    ) : SupabaseRpcOutcome()
}

data class AdminUserRecord(
    val id: String,
    val fullName: String,
    val phoneE164: String,
    val birthDate: String,
    val createdAtIso: String,
    val lastSeenAtIso: String,
    val status: String,
    val appVersion: String
)

sealed class AdminCountOutcome {
    data class Success(val totalUsers: Int) : AdminCountOutcome()
    data class Error(
        val code: String,
        val message: BilingualMessage,
        val isTerminalSessionError: Boolean = false
    ) : AdminCountOutcome()
}

sealed class AdminUsersOutcome {
    data class Success(
        val totalCount: Int,
        val page: Int,
        val pageSize: Int,
        val users: List<AdminUserRecord>
    ) : AdminUsersOutcome()

    data class Error(
        val code: String,
        val message: BilingualMessage,
        val isTerminalSessionError: Boolean = false
    ) : AdminUsersOutcome()
}

interface AccountRemoteApi {
    val isConfigured: Boolean
        get() = true

    suspend fun registerUser(
        phoneE164: String,
        fullName: String,
        birthDateIso: String,
        appVersion: String
    ): SupabaseRpcOutcome

    suspend fun signIn(
        phoneE164: String,
        fullName: String,
        birthDateIso: String,
        appVersion: String
    ): SupabaseRpcOutcome

    suspend fun adminSignIn(
        phoneE164: String,
        adminCode: String,
        appVersion: String
    ): SupabaseRpcOutcome

    suspend fun validateSession(
        token: String,
        appVersion: String
    ): SupabaseRpcOutcome

    suspend fun signOut(token: String): SupabaseRpcOutcome

    suspend fun deleteAccount(token: String): SupabaseRpcOutcome

    suspend fun adminCountUsers(token: String): AdminCountOutcome

    suspend fun adminListUsers(
        token: String,
        query: String,
        page: Int,
        pageSize: Int,
        sortBy: String
    ): AdminUsersOutcome
}

class SupabaseAccountClient(
    baseOkHttpClient: OkHttpClient,
    private val supabaseUrlProvider: () -> String = { BuildConfig.SUPABASE_URL },
    private val supabaseAnonKeyProvider: () -> String = { BuildConfig.SUPABASE_ANON_KEY }
) : AccountRemoteApi {

    private val client: OkHttpClient = baseOkHttpClient.newBuilder()
        .cache(null)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    override val isConfigured: Boolean
        get() = supabaseUrlProvider().trim().isNotBlank() && supabaseAnonKeyProvider().trim().isNotBlank()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun registerUser(
        phoneE164: String,
        fullName: String,
        birthDateIso: String,
        appVersion: String
    ): SupabaseRpcOutcome {
        val body = JSONObject().apply {
            put("phone", phoneE164)
            put("name", fullName)
            put("birth_date", birthDateIso)
            put("app_version", appVersion)
        }
        return callRpc("register_user", body, parseSession = true)
    }

    override suspend fun signIn(
        phoneE164: String,
        fullName: String,
        birthDateIso: String,
        appVersion: String
    ): SupabaseRpcOutcome {
        val body = JSONObject().apply {
            put("phone", phoneE164)
            put("name", fullName)
            put("birth_date", birthDateIso)
            put("app_version", appVersion)
        }
        return callRpc("sign_in", body, parseSession = true)
    }

    override suspend fun adminSignIn(
        phoneE164: String,
        adminCode: String,
        appVersion: String
    ): SupabaseRpcOutcome {
        val body = JSONObject().apply {
            put("phone", phoneE164)
            put("code", adminCode)
            put("app_version", appVersion)
        }
        return callRpc("admin_sign_in", body, parseSession = true)
    }

    override suspend fun validateSession(
        token: String,
        appVersion: String
    ): SupabaseRpcOutcome {
        val body = JSONObject().apply {
            put("token", token)
            put("app_version", appVersion)
        }
        return callRpc("validate_session", body, parseSession = true)
    }

    override suspend fun signOut(token: String): SupabaseRpcOutcome {
        val body = JSONObject().apply {
            put("token", token)
        }
        return callRpc("sign_out", body, parseSession = false)
    }

    override suspend fun deleteAccount(token: String): SupabaseRpcOutcome {
        val body = JSONObject().apply {
            put("token", token)
        }
        return callRpc("delete_account", body, parseSession = false)
    }

    override suspend fun adminCountUsers(token: String): AdminCountOutcome {
        val body = JSONObject().apply {
            put("token", token)
        }
        return when (val raw = executeRawRpc("admin_count_users", body)) {
            is RawRpcResult.Error -> AdminCountOutcome.Error(raw.error.code, raw.error.message, raw.error.isTerminalSessionError)
            is RawRpcResult.Json -> {
                val ok = raw.json.optBoolean("ok", false)
                if (!ok) {
                    val err = mapServerError(raw.json.optString("error", "unknown_error"))
                    AdminCountOutcome.Error(err.code, err.message, err.isTerminalSessionError)
                } else {
                    AdminCountOutcome.Success(raw.json.optInt("total_users", 0).coerceAtLeast(0))
                }
            }
        }
    }

    override suspend fun adminListUsers(
        token: String,
        query: String,
        page: Int,
        pageSize: Int,
        sortBy: String
    ): AdminUsersOutcome {
        val body = JSONObject().apply {
            put("token", token)
            put("query", query)
            put("page", page.coerceAtLeast(1))
            put("page_size", pageSize.coerceIn(1, 50))
            put("sort_by", if (sortBy == "name") "name" else "newest")
        }
        return when (val raw = executeRawRpc("admin_list_users", body)) {
            is RawRpcResult.Error -> AdminUsersOutcome.Error(raw.error.code, raw.error.message, raw.error.isTerminalSessionError)
            is RawRpcResult.Json -> {
                val ok = raw.json.optBoolean("ok", false)
                if (!ok) {
                    val err = mapServerError(raw.json.optString("error", "unknown_error"))
                    return AdminUsersOutcome.Error(err.code, err.message, err.isTerminalSessionError)
                }
                val arr = raw.json.optJSONArray("users")
                val users = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            add(
                                AdminUserRecord(
                                    id = obj.optString("id", ""),
                                    fullName = obj.optString("full_name", ""),
                                    phoneE164 = obj.optString("phone_e164", ""),
                                    birthDate = obj.optString("birth_date", ""),
                                    createdAtIso = obj.optString("created_at", ""),
                                    lastSeenAtIso = obj.optString("last_seen_at", ""),
                                    status = obj.optString("status", "active"),
                                    appVersion = obj.optString("app_version", "")
                                )
                            )
                        }
                    }
                }
                AdminUsersOutcome.Success(
                    totalCount = raw.json.optInt("total_count", users.size).coerceAtLeast(0),
                    page = raw.json.optInt("page", page).coerceAtLeast(1),
                    pageSize = raw.json.optInt("page_size", pageSize).coerceAtLeast(1),
                    users = users
                )
            }
        }
    }

    private sealed class RawRpcResult {
        data class Json(val json: JSONObject) : RawRpcResult()
        data class Error(val error: SupabaseRpcOutcome.Error) : RawRpcResult()
    }

    private suspend fun executeRawRpc(
        functionName: String,
        payload: JSONObject
    ): RawRpcResult = withContext(Dispatchers.IO) {
        val baseUrl = supabaseUrlProvider().trim().trimEnd('/')
        val anonKey = supabaseAnonKeyProvider().trim()

        if (baseUrl.isEmpty() || anonKey.isEmpty()) {
            return@withContext RawRpcResult.Error(
                SupabaseRpcOutcome.Error(
                    code = "not_configured",
                    message = BilingualMessage(
                        en = "Account service is not configured yet.",
                        ar = "خدمة الحسابات غير مُعدّة بعد."
                    )
                )
            )
        }
        if (!baseUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext RawRpcResult.Error(
                SupabaseRpcOutcome.Error(
                    code = "insecure_url",
                    message = BilingualMessage(
                        en = "Secure HTTPS connection is required.",
                        ar = "مطلوب اتصال آمن عبر HTTPS."
                    )
                )
            )
        }

        val request = Request.Builder()
            .url("$baseUrl/rest/v1/rpc/$functionName")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("Cache-Control", "no-store")
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverErr = runCatching { JSONObject(rawBody).optString("message") }.getOrNull()
                    return@use RawRpcResult.Error(
                        SupabaseRpcOutcome.Error(
                            code = "http_${response.code}",
                            message = if (response.code >= 500 || serverErr.isNullOrBlank()) {
                                BilingualMessage(
                                    en = "Could not reach the account server. Please try again.",
                                    ar = "تعذر الاتصال بخادم الحسابات. يرجى المحاولة مرة أخرى."
                                )
                            } else {
                                BilingualMessage(
                                    en = "Account request failed (${response.code}). Please try again.",
                                    ar = "تعذر إتمام الطلب (${response.code}). يرجى المحاولة مرة أخرى."
                                )
                            }
                        )
                    )
                }

                val jsonObj = runCatching { JSONObject(rawBody) }.getOrNull()
                    ?: return@use RawRpcResult.Error(
                        SupabaseRpcOutcome.Error(
                            code = "bad_response",
                            message = BilingualMessage(
                                en = "Unexpected response from account server.",
                                ar = "استجابة غير متوقعة من خادم الحسابات."
                            )
                        )
                    )
                RawRpcResult.Json(jsonObj)
            }
        } catch (_: IOException) {
            RawRpcResult.Error(
                SupabaseRpcOutcome.Error(
                    code = "network_error",
                    message = BilingualMessage(
                        en = "Connection failed. Check your internet and try again.",
                        ar = "فشل الاتصال بالشبكة. تحقق من الإنترنت وحاول مرة أخرى."
                    )
                )
            )
        } catch (_: Exception) {
            RawRpcResult.Error(
                SupabaseRpcOutcome.Error(
                    code = "unexpected_error",
                    message = BilingualMessage(
                        en = "Could not complete request. Please try again.",
                        ar = "تعذر إتمام الطلب. يرجى المحاولة مرة أخرى."
                    )
                )
            )
        }
    }

    private suspend fun callRpc(
        functionName: String,
        payload: JSONObject,
        parseSession: Boolean,
        overrideTokenOnValidate: String? = payload.optString("token", "")
    ): SupabaseRpcOutcome {
        return when (val raw = executeRawRpc(functionName, payload)) {
            is RawRpcResult.Error -> raw.error
            is RawRpcResult.Json -> {
                val jsonObj = raw.json
                val ok = jsonObj.optBoolean("ok", false)
                if (!ok) {
                    val errorCode = jsonObj.optString("error", "unknown_error")
                    return mapServerError(errorCode)
                }

                if (!parseSession) {
                    return SupabaseRpcOutcome.UnitSuccess
                }

                val returnedToken = jsonObj.optString("token", "").ifBlank {
                    overrideTokenOnValidate.orEmpty()
                }
                val fullName = jsonObj.optString("full_name", "")
                val fullNameNormalized = jsonObj.optString("full_name_normalized", "")
                val phoneE164 = jsonObj.optString("phone_e164", "")
                val birthDate = jsonObj.optString("birth_date", "")
                val expiresAt = jsonObj.optString("expires_at", "")
                val isAdmin = jsonObj.optBoolean("is_admin", false)

                if (returnedToken.isBlank() || phoneE164.isBlank()) {
                    return SupabaseRpcOutcome.Error(
                        code = "incomplete_session",
                        message = BilingualMessage(
                            en = "Incomplete session data returned from server.",
                            ar = "بيانات الجلسة الواردة من الخادم غير مكتملة."
                        )
                    )
                }

                SupabaseRpcOutcome.Success(
                    AccountSession(
                        token = returnedToken,
                        fullName = fullName,
                        fullNameNormalized = fullNameNormalized,
                        phoneE164 = phoneE164,
                        birthDate = birthDate,
                        expiresAtIso = expiresAt,
                        isAdmin = isAdmin
                    )
                )
            }
        }
    }

    private fun mapServerError(errorCode: String): SupabaseRpcOutcome.Error {
        return when (errorCode) {
            "phone_already_registered" -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "This phone number is already registered, use Sign in.",
                    ar = "رقم الهاتف هذا مسجل بالفعل، استخدم تسجيل الدخول."
                )
            )
            "invalid_credentials" -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "The details you entered do not match any account.",
                    ar = "البيانات المدخلة لا تطابق أي حساب مسجل."
                )
            )
            "invalid_admin_credentials" -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "Invalid phone number or admin code.",
                    ar = "رقم الهاتف أو رمز المشرف غير صحيح."
                )
            )
            "forbidden" -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "Admin access required.",
                    ar = "يتطلب صلاحية المشرف."
                ),
                isTerminalSessionError = false
            )
            "too_many_attempts" -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "Too many failed attempts. Please try again in 15 minutes.",
                    ar = "تم تجاوز عدد المحاولات المسموح به. يرجى المحاولة بعد 15 دقيقة."
                )
            )
            "account_blocked" -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "Your account is blocked.",
                    ar = "حسابك محظور."
                ),
                isTerminalSessionError = true
            )
            "session_expired", "invalid_session" -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "Your session has expired. Please sign in again.",
                    ar = "انتهت صلاحية الجلسة. يرجى تسجيل الدخول مجدداً."
                ),
                isTerminalSessionError = true
            )
            "invalid_name" -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "Full name must be at least 3 words using Arabic or English letters only.",
                    ar = "يجب أن يتكون الاسم من 3 كلمات على الأقل بحروف عربية أو إنجليزية فقط."
                )
            )
            "invalid_phone" -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "Enter a valid phone number.",
                    ar = "أدخل رقم هاتف صحيحاً."
                )
            )
            "invalid_birth_date" -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "Birth date must be between 1900 and today.",
                    ar = "يجب أن يكون تاريخ الميلاد بين عام 1900 واليوم."
                )
            )
            else -> SupabaseRpcOutcome.Error(
                code = errorCode,
                message = BilingualMessage(
                    en = "Unable to complete your request. Please try again.",
                    ar = "تعذر إتمام طلبك. يرجى المحاولة مرة أخرى."
                )
            )
        }
    }
}
