package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "AppUpdateManager"
private const val TARGET_ASSET_NAME = "app-release.apk"
private const val TARGET_SHA256_ASSET_NAME = "app-release.apk.sha256"
private const val UPDATES_SUBDIR = "updates"
private const val PREFS_NAME = "app_update_prefs"
private const val KEY_PENDING_APK_PATH = "pending_apk_path"
private const val KEY_PENDING_TAG = "pending_tag"
private const val KEY_PENDING_VERSION_CODE = "pending_version_code"
private const val KEY_PENDING_SHA256 = "pending_sha256"

private const val MSG_UP_TO_DATE = "التطبيق محدّث"
private const val MSG_CHECK_FAILED = "تعذر التحقق، حاول لاحقاً"
private const val MSG_OFFLINE = "لا يوجد اتصال بالإنترنت"
private const val MSG_SHA256_MISMATCH = "تعذر التحقق من سلامة ملف التحديث"

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpdateAvailable(val downloadUrl: String, val versionTag: String = "") : UpdateUiState
    data class Downloading(val progress: Float, val indeterminate: Boolean = false) : UpdateUiState
    data class ReadyToInstall(val apkFile: File, val versionTag: String = "") : UpdateUiState
    data class NeedsInstallPermission(val apkFile: File) : UpdateUiState
    data class Message(val text: String) : UpdateUiState
}

class AppUpdateManager(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val networkMonitor: NetworkMonitor
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var checkJob: Job? = null
    private var activeCheckForced: Boolean = false
    private var downloadJob: Job? = null
    private val autoCheckPerformed = AtomicBoolean(false)

    private var activeCandidate: UpdateCheckOutcome.UpdateAvailable? = null
    private var pendingInstallFile: File? = null
    private var pendingInstallTag: String = ""
    private var awaitingPermissionGrant: Boolean = false

    init {
        cleanupStaleApksIfInstalled()
    }

    internal fun resetAutoCheckForTesting() {
        autoCheckPerformed.set(false)
    }

    fun checkForUpdate(force: Boolean = false) {
        cleanupStaleApksIfInstalled()

        if (!force && !autoCheckPerformed.compareAndSet(false, true)) {
            return
        }

        if (_uiState.value is UpdateUiState.Downloading ||
            _uiState.value is UpdateUiState.UpdateAvailable ||
            _uiState.value is UpdateUiState.NeedsInstallPermission ||
            _uiState.value is UpdateUiState.ReadyToInstall
        ) {
            return
        }

        val pending = findValidPendingApkForNewerVersion()
        if (pending != null && !networkMonitor.isOnline()) {
            pendingInstallFile = pending.file
            pendingInstallTag = pending.tagName
            _uiState.value = UpdateUiState.ReadyToInstall(pending.file, pending.tagName)
            return
        }

        if (checkJob?.isActive == true) {
            if (force && !activeCheckForced) {
                checkJob?.cancel()
            } else {
                return
            }
        }

        val repoPair = parseRepoOwnerAndName(BuildConfig.GITHUB_REPO)
        if (repoPair == null) {
            if (force) {
                Log.w(TAG, "Manual update check unavailable: BuildConfig.GITHUB_REPO='${BuildConfig.GITHUB_REPO}'")
                _uiState.value = UpdateUiState.Message(MSG_CHECK_FAILED)
            } else {
                Log.d(TAG, "Background update check skipped: BuildConfig.GITHUB_REPO='${BuildConfig.GITHUB_REPO}'")
            }
            return
        }

        if (!networkMonitor.isOnline()) {
            if (force) {
                Log.w(TAG, "Manual update check skipped: device is offline")
                _uiState.value = UpdateUiState.Message(MSG_OFFLINE)
            } else {
                Log.d(TAG, "Background update check skipped: device is offline")
            }
            return
        }

        val (owner, repo) = repoPair
        val url = buildReleasesApiUrl(owner, repo)
        val installed = readInstalledVersion(appContext)

        activeCheckForced = force
        checkJob = scope.launch {
            if (force) {
                _uiState.value = UpdateUiState.Checking
            }
            try {
                Log.d(
                    TAG,
                    "Checking updates for repo=$owner/$repo installed=${installed.versionName} (${installed.versionCode}) url=$url"
                )
                val outcome = withContext(Dispatchers.IO) {
                    fetchAndEvaluateReleases(
                        okHttpClient = okHttpClient,
                        url = url,
                        installedVersionCode = installed.versionCode.toInt(),
                        userAgent = "Al-Makhzanji-Android-Updater/${installed.versionName}",
                        installedVersionName = installed.versionName
                    )
                }

                when (outcome) {
                    is UpdateCheckOutcome.UpdateAvailable -> {
                        activeCandidate = outcome
                        val existingPending = findValidPendingApkMatchingRelease(outcome)
                        if (existingPending != null) {
                            Log.d(TAG, "Verified pending APK already on disk for ${outcome.tagName}")
                            pendingInstallFile = existingPending.file
                            pendingInstallTag = outcome.tagName
                            _uiState.value = UpdateUiState.ReadyToInstall(existingPending.file, outcome.tagName)
                        } else {
                            Log.d(
                                TAG,
                                "Update available: remote=${outcome.tagName} (${outcome.semVer ?: outcome.versionCode}) > installed=${installed.versionName} (${installed.versionCode})"
                            )
                            _uiState.value = UpdateUiState.UpdateAvailable(
                                downloadUrl = outcome.downloadUrl,
                                versionTag = outcome.tagName
                            )
                        }
                    }
                    is UpdateCheckOutcome.UpToDate -> {
                        activeCandidate = null
                        clearPendingUpdateMetadataAndFiles()
                        Log.d(TAG, "App is up to date (installed=${installed.versionName} / ${installed.versionCode})")
                        _uiState.value = if (force) {
                            UpdateUiState.Message(MSG_UP_TO_DATE)
                        } else {
                            UpdateUiState.Idle
                        }
                    }
                    is UpdateCheckOutcome.Error -> {
                        val fallbackPending = findValidPendingApkForNewerVersion()
                        if (fallbackPending != null) {
                            pendingInstallFile = fallbackPending.file
                            pendingInstallTag = fallbackPending.tagName
                            _uiState.value = UpdateUiState.ReadyToInstall(fallbackPending.file, fallbackPending.tagName)
                        } else {
                            Log.e(TAG, "GitHub release check failed: ${outcome.reason}", outcome.throwable)
                            _uiState.value = if (force) {
                                UpdateUiState.Message(MSG_CHECK_FAILED)
                            } else {
                                UpdateUiState.Idle
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected exception during update check", e)
                _uiState.value = if (force) {
                    UpdateUiState.Message(MSG_CHECK_FAILED)
                } else {
                    UpdateUiState.Idle
                }
            } finally {
                activeCheckForced = false
            }
        }
    }

    fun startUpdateDownload() {
        val current = _uiState.value as? UpdateUiState.UpdateAvailable ?: return
        val candidate = activeCandidate
        val downloadUrl = current.downloadUrl
        val versionTag = current.versionTag.ifBlank { candidate?.tagName.orEmpty() }

        val existingPending = candidate?.let { findValidPendingApkMatchingRelease(it) }
        if (existingPending != null) {
            proceedToInstall(existingPending.file, existingPending.tagName)
            return
        }

        if (!networkMonitor.isOnline()) {
            _uiState.value = UpdateUiState.Message(MSG_OFFLINE)
            return
        }

        downloadJob?.cancel()
        downloadJob = scope.launch {
            _uiState.value = UpdateUiState.Downloading(progress = 0f, indeterminate = true)
            val updatesDir = File(appContext.filesDir, UPDATES_SUBDIR)
            val tempFile = File(updatesDir, "$TARGET_ASSET_NAME.tmp")
            val targetFile = File(updatesDir, TARGET_ASSET_NAME)
            try {
                val (apkFile, computedSha256) = withContext(Dispatchers.IO) {
                    updatesDir.mkdirs()
                    if (tempFile.exists()) tempFile.delete()

                    val expectedSha256 = resolveExpectedSha256(
                        candidate = candidate,
                        okHttpClient = okHttpClient
                    )

                    val request = Request.Builder()
                        .url(downloadUrl)
                        .cacheControl(CacheControl.FORCE_NETWORK)
                        .header("Cache-Control", "no-cache")
                        .header("User-Agent", "Al-Makhzanji-Android-Updater/${BuildConfig.VERSION_NAME}")
                        .build()

                    val digest = MessageDigest.getInstance("SHA-256")
                    okHttpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IllegalStateException("Download failed with HTTP ${response.code}")
                        }
                        val body = response.body ?: throw IllegalStateException("Empty APK response body")
                        val totalBytes = body.contentLength()
                        val input = body.byteStream()
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(8 * 1024)
                            var downloaded = 0L
                            var lastEmitPercent = -1
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    val fraction = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    val percent = (fraction * 100).toInt()
                                    if (percent != lastEmitPercent) {
                                        lastEmitPercent = percent
                                        _uiState.value = UpdateUiState.Downloading(
                                            progress = fraction,
                                            indeterminate = false
                                        )
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    val actualSha256 = digest.digest().toHexString()
                    if (expectedSha256 != null && !actualSha256.equals(expectedSha256, ignoreCase = true)) {
                        tempFile.delete()
                        throw SecurityException(
                            "APK SHA-256 mismatch: expected=$expectedSha256 actual=$actualSha256"
                        )
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                    targetFile to actualSha256
                }

                savePendingUpdateMetadata(
                    apkFile = apkFile,
                    tagName = versionTag,
                    versionCode = candidate?.versionCode ?: 0,
                    sha256Hex = computedSha256
                )
                proceedToInstall(apkFile, versionTag)
            } catch (e: CancellationException) {
                tempFile.delete()
                _uiState.value = UpdateUiState.Idle
            } catch (e: SecurityException) {
                Log.e(TAG, "APK integrity verification failed", e)
                tempFile.delete()
                targetFile.delete()
                clearPendingUpdateMetadataAndFiles()
                _uiState.value = UpdateUiState.Message(MSG_SHA256_MISMATCH)
            } catch (e: Exception) {
                Log.e(TAG, "Failed downloading APK update", e)
                tempFile.delete()
                _uiState.value = UpdateUiState.Message("تعذر تحميل التحديث، حاول مجدداً")
            }
        }
    }

    fun installReadyUpdate() {
        cleanupStaleApksIfInstalled()
        val file = (_uiState.value as? UpdateUiState.ReadyToInstall)?.apkFile
            ?: pendingInstallFile
            ?: findValidPendingApkForNewerVersion()?.file
        if (file == null || !file.exists()) {
            clearPendingUpdateMetadataAndFiles()
            _uiState.value = UpdateUiState.Idle
            checkForUpdate(force = true)
            return
        }
        val tag = (_uiState.value as? UpdateUiState.ReadyToInstall)?.versionTag?.ifBlank { pendingInstallTag }
            ?: pendingInstallTag
        proceedToInstall(file, tag)
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _uiState.value = UpdateUiState.Idle
    }

    fun dismissDialog() {
        awaitingPermissionGrant = false
        _uiState.value = UpdateUiState.Idle
    }

    fun buildManageUnknownSourcesIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${appContext.packageName}")
        }
    }

    fun onHostResumed() {
        cleanupStaleApksIfInstalled()
        val file = pendingInstallFile ?: return
        if (!file.exists()) {
            pendingInstallFile = null
            awaitingPermissionGrant = false
            return
        }
        val canInstall = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            appContext.packageManager.canRequestPackageInstalls()
        if (awaitingPermissionGrant && canInstall) {
            awaitingPermissionGrant = false
            launchApkInstaller(file, pendingInstallTag)
        }
    }

    private fun proceedToInstall(apkFile: File, versionTag: String) {
        pendingInstallFile = apkFile
        pendingInstallTag = versionTag
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            awaitingPermissionGrant = true
            _uiState.value = UpdateUiState.NeedsInstallPermission(apkFile)
        } else {
            awaitingPermissionGrant = false
            launchApkInstaller(apkFile, versionTag)
        }
    }

    private fun launchApkInstaller(apkFile: File, versionTag: String) {
        try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(installIntent)
            // Keep ReadyToInstall state with single "Install" button if user cancels installer dialog
            _uiState.value = UpdateUiState.ReadyToInstall(apkFile, versionTag)
        } catch (e: Exception) {
            Log.e(TAG, "Failed launching APK installer", e)
            _uiState.value = UpdateUiState.Message("تعذر فتح مثبّت التحديث")
        }
    }

    private fun savePendingUpdateMetadata(
        apkFile: File,
        tagName: String,
        versionCode: Int,
        sha256Hex: String
    ) {
        prefs.edit()
            .putString(KEY_PENDING_APK_PATH, apkFile.absolutePath)
            .putString(KEY_PENDING_TAG, tagName)
            .putInt(KEY_PENDING_VERSION_CODE, versionCode)
            .putString(KEY_PENDING_SHA256, sha256Hex)
            .apply()
    }

    internal fun cleanupStaleApksIfInstalled() {
        val installed = readInstalledVersion(appContext)
        val pendingTag = prefs.getString(KEY_PENDING_TAG, null)?.trim().orEmpty()
        val pendingCode = prefs.getInt(KEY_PENDING_VERSION_CODE, 0)
        val installedSemVer = SemVer.parse(installed.versionName)
        val pendingSemVer = SemVer.parse(pendingTag)

        val isAlreadyInstalled = when {
            installedSemVer != null && pendingSemVer != null -> installedSemVer >= pendingSemVer
            pendingCode > 0 -> isInstalledCodeAtLeast(installed.versionCode, pendingCode)
            else -> false
        }

        if (isAlreadyInstalled) {
            clearPendingUpdateMetadataAndFiles()
            val cur = _uiState.value
            if (cur is UpdateUiState.ReadyToInstall ||
                cur is UpdateUiState.UpdateAvailable ||
                cur is UpdateUiState.NeedsInstallPermission
            ) {
                _uiState.value = UpdateUiState.Idle
            }
        } else {
            // Also clean legacy cacheDir APK if present
            val legacyCache = File(appContext.cacheDir, TARGET_ASSET_NAME)
            if (legacyCache.exists()) legacyCache.delete()
        }
    }

    private fun clearPendingUpdateMetadataAndFiles() {
        val storedPath = prefs.getString(KEY_PENDING_APK_PATH, null)
        if (!storedPath.isNullOrBlank()) {
            File(storedPath).delete()
        }
        File(File(appContext.filesDir, UPDATES_SUBDIR), TARGET_ASSET_NAME).delete()
        File(File(appContext.filesDir, UPDATES_SUBDIR), "$TARGET_ASSET_NAME.tmp").delete()
        File(appContext.cacheDir, TARGET_ASSET_NAME).delete()
        prefs.edit().clear().apply()
        pendingInstallFile = null
        pendingInstallTag = ""
        awaitingPermissionGrant = false
    }

    private data class PendingApkRecord(
        val file: File,
        val tagName: String,
        val versionCode: Int,
        val sha256: String
    )

    private fun loadPendingApkRecord(): PendingApkRecord? {
        val path = prefs.getString(KEY_PENDING_APK_PATH, null)?.trim().orEmpty()
        val tag = prefs.getString(KEY_PENDING_TAG, null)?.trim().orEmpty()
        val code = prefs.getInt(KEY_PENDING_VERSION_CODE, 0)
        val sha = prefs.getString(KEY_PENDING_SHA256, null)?.trim().orEmpty()
        if (path.isEmpty() || sha.isEmpty()) return null
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        if (!verifyFileSha256(file, sha)) return null
        return PendingApkRecord(file = file, tagName = tag, versionCode = code, sha256 = sha)
    }

    private fun findValidPendingApkForNewerVersion(): PendingApkRecord? {
        val record = loadPendingApkRecord() ?: return null
        val installed = readInstalledVersion(appContext)
        val installedSemVer = SemVer.parse(installed.versionName)
        val pendingSemVer = SemVer.parse(record.tagName)
        val isNewer = when {
            installedSemVer != null && pendingSemVer != null -> pendingSemVer > installedSemVer
            record.versionCode > 0 -> !isInstalledCodeAtLeast(installed.versionCode, record.versionCode)
            else -> false
        }
        return if (isNewer) record else null
    }

    private fun findValidPendingApkMatchingRelease(
        remote: UpdateCheckOutcome.UpdateAvailable
    ): PendingApkRecord? {
        val record = findValidPendingApkForNewerVersion() ?: return null
        val remoteSemVer = remote.semVer ?: SemVer.parse(remote.tagName)
        val pendingSemVer = SemVer.parse(record.tagName)
        val matchesVersion = when {
            remoteSemVer != null && pendingSemVer != null -> pendingSemVer >= remoteSemVer
            else -> record.tagName == remote.tagName || record.versionCode >= remote.versionCode
        }
        if (!matchesVersion) return null
        val expectedSha = remote.sha256Hex
        if (expectedSha != null && !record.sha256.equals(expectedSha, ignoreCase = true)) {
            return null
        }
        return record
    }

    internal data class InstalledPackageVersion(
        val versionCode: Long,
        val versionName: String
    )

    internal sealed interface UpdateCheckOutcome {
        data class UpdateAvailable(
            val downloadUrl: String,
            val tagName: String,
            val versionCode: Int,
            val semVer: SemVer? = null,
            val sha256Hex: String? = null,
            val sha256AssetUrl: String? = null
        ) : UpdateCheckOutcome

        data object UpToDate : UpdateCheckOutcome

        data class Error(
            val reason: String,
            val throwable: Throwable? = null
        ) : UpdateCheckOutcome
    }

    companion object {
        internal fun readInstalledVersion(context: Context): InstalledPackageVersion {
            return try {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
                val name = info.versionName?.trim().takeIf { !it.isNullOrEmpty() }
                    ?: BuildConfig.VERSION_NAME
                InstalledPackageVersion(versionCode = code, versionName = name)
            } catch (_: Exception) {
                InstalledPackageVersion(
                    versionCode = BuildConfig.VERSION_CODE.toLong(),
                    versionName = BuildConfig.VERSION_NAME
                )
            }
        }

        private fun isInstalledCodeAtLeast(installedCode: Long, targetCode: Int): Boolean {
            if (targetCode <= 0) return false
            val normalizedInstalled = if (installedCode >= 100_000L && targetCode < 100_000) {
                (installedCode % 100_000L).toInt()
            } else {
                installedCode.toInt()
            }
            return normalizedInstalled >= targetCode
        }

        internal fun parseRepoOwnerAndName(rawRepo: String?): Pair<String, String>? {
            val trimmed = rawRepo?.trim() ?: return null
            if (trimmed.isEmpty() || trimmed.equals("unknown/unknown", ignoreCase = true)) {
                return null
            }
            val parts = trimmed.split("/")
            if (parts.size != 2) return null
            val owner = parts[0].trim()
            val repo = parts[1].trim()
            if (owner.isEmpty() || repo.isEmpty()) return null
            return owner to repo
        }

        internal fun buildReleasesApiUrl(owner: String, repo: String): String {
            return "https://api.github.com/repos/$owner/$repo/releases?per_page=30"
        }

        internal fun fetchAndEvaluateReleases(
            okHttpClient: OkHttpClient,
            url: String,
            installedVersionCode: Int,
            userAgent: String,
            installedVersionName: String? = null
        ): UpdateCheckOutcome {
            return try {
                val request = Request.Builder()
                    .url(url)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .header("Cache-Control", "no-cache, no-store, max-age=0")
                    .header("Pragma", "no-cache")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", userAgent)
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return UpdateCheckOutcome.Error(
                            reason = "HTTP ${response.code} from $url: ${rawBody.take(300)}"
                        )
                    }
                    evaluateReleasesJson(
                        jsonBody = rawBody,
                        installedVersionCode = installedVersionCode,
                        installedVersionName = installedVersionName
                    )
                }
            } catch (e: Exception) {
                UpdateCheckOutcome.Error(
                    reason = "Network or I/O error calling $url: ${e.message}",
                    throwable = e
                )
            }
        }

        /**
         * Parses GitHub releases JSON purely using org.json (no reflection) so R8 never breaks it.
         * Compares tags numerically via [SemVer] when [installedVersionName] is provided (falling back
         * to numeric version comparison when only [installedVersionCode] is supplied), ignoring draft,
         * prerelease, and dictionary-pack releases.
         */
        internal fun evaluateReleasesJson(
            jsonBody: String,
            installedVersionCode: Int = 0,
            installedVersionName: String? = null
        ): UpdateCheckOutcome {
            val trimmed = jsonBody.trim()
            if (trimmed.isEmpty()) {
                return UpdateCheckOutcome.Error("Empty response body from GitHub releases API")
            }

            if (trimmed.startsWith("{")) {
                val message = runCatching {
                    JSONObject(trimmed).optString("message", "").trim()
                }.getOrNull().orEmpty()
                return UpdateCheckOutcome.Error(
                    if (message.isNotEmpty()) {
                        "GitHub API returned error object: $message"
                    } else {
                        "Expected JSON array of releases but received JSON object"
                    }
                )
            }

            val releasesArray = try {
                JSONArray(trimmed)
            } catch (e: JSONException) {
                return UpdateCheckOutcome.Error(
                    reason = "Failed parsing GitHub releases JSONArray: ${e.message}",
                    throwable = e
                )
            }

            val installedSemVer = installedVersionName?.let { SemVer.parse(it) }

            var bestTag = ""
            var bestVersionCode = -1
            var bestSemVer: SemVer? = null
            var bestApkUrl: String? = null
            var bestSha256Hex: String? = null
            var bestSha256AssetUrl: String? = null

            for (i in 0 until releasesArray.length()) {
                val releaseObj = releasesArray.optJSONObject(i) ?: continue
                if (releaseObj.optBoolean("draft", false)) continue
                if (releaseObj.optBoolean("prerelease", false)) continue

                val tagName = releaseObj.optString("tag_name", "").trim()
                if (tagName.isEmpty()) continue
                if (isNonAppReleaseTag(tagName)) {
                    continue
                }

                val remoteSemVer = SemVer.parse(tagName)
                val versionCode = parseVersionAfterLastDot(tagName) ?: remoteSemVer?.patch
                if (installedSemVer != null) {
                    if (remoteSemVer == null) continue
                } else if (versionCode == null) {
                    continue
                }

                val assetsArray = releaseObj.optJSONArray("assets") ?: continue
                var apkUrl: String? = null
                var sha256Hex: String? = null
                var sha256AssetUrl: String? = null
                for (j in 0 until assetsArray.length()) {
                    val assetObj = assetsArray.optJSONObject(j) ?: continue
                    val assetName = assetObj.optString("name", "").trim()
                    val downloadUrl = assetObj.optString("browser_download_url", "").trim()
                    if (assetName.equals(TARGET_ASSET_NAME, ignoreCase = true) && downloadUrl.isNotEmpty()) {
                        apkUrl = downloadUrl
                        sha256Hex = extractSha256Hex(assetObj.optString("digest", ""))
                    } else if (assetName.equals(TARGET_SHA256_ASSET_NAME, ignoreCase = true) && downloadUrl.isNotEmpty()) {
                        sha256AssetUrl = downloadUrl
                    }
                }
                if (apkUrl == null) continue

                val isBetter = if (installedSemVer != null && remoteSemVer != null) {
                    bestSemVer == null || remoteSemVer > bestSemVer
                } else {
                    (versionCode ?: -1) > bestVersionCode
                }

                if (isBetter) {
                    bestVersionCode = versionCode ?: bestSemVer?.patch ?: -1
                    bestSemVer = remoteSemVer
                    bestTag = tagName
                    bestApkUrl = apkUrl
                    bestSha256Hex = sha256Hex
                    bestSha256AssetUrl = sha256AssetUrl
                }
            }

            val isNewer = when {
                installedSemVer != null && bestSemVer != null -> bestSemVer > installedSemVer
                installedVersionCode >= 100_000 && bestSemVer != null -> {
                    (bestSemVer.major * 100_000 + bestSemVer.patch) > installedVersionCode
                }
                else -> bestVersionCode > installedVersionCode
            }

            return if (bestApkUrl != null && isNewer) {
                UpdateCheckOutcome.UpdateAvailable(
                    downloadUrl = bestApkUrl,
                    tagName = bestTag,
                    versionCode = bestVersionCode.coerceAtLeast(0),
                    semVer = bestSemVer,
                    sha256Hex = bestSha256Hex,
                    sha256AssetUrl = bestSha256AssetUrl
                )
            } else {
                UpdateCheckOutcome.UpToDate
            }
        }

        internal fun extractSha256Hex(raw: String?): String? {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.isEmpty()) return null
            val match = Regex("(?:sha256:)?([0-9a-fA-F]{64})").find(cleaned)
            return match?.groupValues?.get(1)?.lowercase(Locale.US)
        }

        internal fun verifyFileSha256(file: File, expectedHex: String): Boolean {
            if (!file.exists() || !file.isFile) return false
            val expected = extractSha256Hex(expectedHex) ?: return false
            return runCatching {
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(8 * 1024)
                FileInputStream(file).use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        digest.update(buffer, 0, read)
                    }
                }
                digest.digest().toHexString().equals(expected, ignoreCase = true)
            }.getOrDefault(false)
        }

        private fun resolveExpectedSha256(
            candidate: UpdateCheckOutcome.UpdateAvailable?,
            okHttpClient: OkHttpClient
        ): String? {
            candidate?.sha256Hex?.let { return it }
            val sidecarUrl = candidate?.sha256AssetUrl ?: return null
            return runCatching {
                val req = Request.Builder()
                    .url(sidecarUrl)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .header("User-Agent", "Al-Makhzanji-Android-Updater/${BuildConfig.VERSION_NAME}")
                    .build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    extractSha256Hex(resp.body?.string())
                }
            }.getOrNull()
        }

        private fun ByteArray.toHexString(): String {
            val sb = StringBuilder(size * 2)
            for (b in this) {
                val i = b.toInt() and 0xFF
                if (i < 16) sb.append('0')
                sb.append(i.toString(16))
            }
            return sb.toString()
        }

        internal fun isNonAppReleaseTag(tagName: String): Boolean {
            return tagName.contains("dictionary-pack", ignoreCase = true) ||
                tagName.contains("voice-pack", ignoreCase = true) ||
                tagName.contains("data-pack", ignoreCase = true)
        }

        internal fun parseVersionAfterLastDot(tagName: String?): Int? {
            val raw = tagName?.trim() ?: return null
            if (raw.isEmpty() || isNonAppReleaseTag(raw)) return null
            val lastDot = raw.lastIndexOf('.')
            if (lastDot < 0 || lastDot >= raw.length - 1) return null
            val suffix = raw.substring(lastDot + 1).trim()
            return suffix.toIntOrNull()
        }
    }
}
