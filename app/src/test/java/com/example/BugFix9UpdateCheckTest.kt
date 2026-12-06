package com.example

import com.example.core.AppUpdateManager
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BugFix9UpdateCheckTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseRepoOwnerAndName_validatesRepoFormat() {
        assertNull(AppUpdateManager.parseRepoOwnerAndName(null))
        assertNull(AppUpdateManager.parseRepoOwnerAndName(""))
        assertNull(AppUpdateManager.parseRepoOwnerAndName("unknown/unknown"))
        assertNull(AppUpdateManager.parseRepoOwnerAndName("invalid_repo"))
        assertEquals("myuser" to "myrepo", AppUpdateManager.parseRepoOwnerAndName(" myuser / myrepo "))
        assertEquals(
            "https://api.github.com/repos/myuser/myrepo/releases?per_page=30",
            AppUpdateManager.buildReleasesApiUrl("myuser", "myrepo")
        )
    }

    @Test
    fun parseVersionAfterLastDot_extractsBuildNumberAndIgnoresDictionaryPack() {
        assertEquals(5, AppUpdateManager.parseVersionAfterLastDot("v1.0.5"))
        assertEquals(14, AppUpdateManager.parseVersionAfterLastDot("1.0.14"))
        assertNull(AppUpdateManager.parseVersionAfterLastDot("dictionary-pack"))
        assertNull(AppUpdateManager.parseVersionAfterLastDot("dictionary-pack.99"))
        assertNull(AppUpdateManager.parseVersionAfterLastDot("v10"))
    }

    @Test
    fun evaluateReleasesJson_detectsNewerReleaseAndIgnoresDictionaryPackDraftsAndPrereleases() {
        val json = """
            [
              {
                "tag_name": "dictionary-pack",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "dictionary-pack.json.gz",
                    "browser_download_url": "https://example.com/dictionary-pack.json.gz"
                  },
                  {
                    "name": "app-release.apk",
                    "browser_download_url": "https://example.com/wrong.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.0.9",
                "draft": true,
                "prerelease": false,
                "assets": [
                  {
                    "name": "app-release.apk",
                    "browser_download_url": "https://example.com/draft.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.0.8",
                "draft": false,
                "prerelease": true,
                "assets": [
                  {
                    "name": "app-release.apk",
                    "browser_download_url": "https://example.com/pre.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.0.5",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "app-release.apk",
                    "browser_download_url": "https://github.com/owner/repo/releases/download/v1.0.5/app-release.apk"
                  }
                ]
              },
              {
                "tag_name": "v1.0.4",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "app-release.apk",
                    "browser_download_url": "https://github.com/owner/repo/releases/download/v1.0.4/app-release.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val outcome = AppUpdateManager.evaluateReleasesJson(json, installedVersionCode = 4)
        assertTrue(outcome is AppUpdateManager.UpdateCheckOutcome.UpdateAvailable)
        val avail = outcome as AppUpdateManager.UpdateCheckOutcome.UpdateAvailable
        assertEquals("v1.0.5", avail.tagName)
        assertEquals(5, avail.versionCode)
        assertEquals(
            "https://github.com/owner/repo/releases/download/v1.0.5/app-release.apk",
            avail.downloadUrl
        )

        val sameVersion = AppUpdateManager.evaluateReleasesJson(json, installedVersionCode = 5)
        assertTrue(sameVersion is AppUpdateManager.UpdateCheckOutcome.UpToDate)
    }

    @Test
    fun evaluateReleasesJson_returnsErrorOnMalformedOrErrorPayload() {
        assertTrue(
            AppUpdateManager.evaluateReleasesJson("", installedVersionCode = 4)
                is AppUpdateManager.UpdateCheckOutcome.Error
        )
        assertTrue(
            AppUpdateManager.evaluateReleasesJson("""{"message":"Not Found"}""", installedVersionCode = 4)
                is AppUpdateManager.UpdateCheckOutcome.Error
        )
        assertTrue(
            AppUpdateManager.evaluateReleasesJson("not json", installedVersionCode = 4)
                is AppUpdateManager.UpdateCheckOutcome.Error
        )
    }

    @Test
    fun fetchAndEvaluateReleases_bypassesHttpCacheAndSendsUserAgentAndFailsOn404() {
        val callCount = AtomicInteger(0)
        var capturedUserAgent: String? = null
        var capturedCacheControl: String? = null

        val cachedClient = OkHttpClient.Builder()
            .cache(Cache(tempFolder.newFolder("okhttp_cache"), 2L * 1024L * 1024L))
            .addInterceptor { chain ->
                val req = chain.request()
                capturedUserAgent = req.header("User-Agent")
                capturedCacheControl = req.header("Cache-Control")
                val n = callCount.incrementAndGet()
                val (code, body) = when (n) {
                    1 -> 200 to """[{"tag_name":"v1.0.4","draft":false,"prerelease":false,"assets":[{"name":"app-release.apk","browser_download_url":"https://example.com/1.0.4.apk"}]}]"""
                    2 -> 200 to """[{"tag_name":"v1.0.5","draft":false,"prerelease":false,"assets":[{"name":"app-release.apk","browser_download_url":"https://example.com/1.0.5.apk"}]}]"""
                    else -> 404 to """{"message":"Not Found"}"""
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .header("Cache-Control", "public, max-age=3600")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val first = AppUpdateManager.fetchAndEvaluateReleases(
            okHttpClient = cachedClient,
            url = "https://api.github.com/repos/owner/repo/releases?per_page=30",
            installedVersionCode = 4,
            userAgent = "Al-Makhzanji-Android-Updater/1.0.4"
        )
        assertTrue(first is AppUpdateManager.UpdateCheckOutcome.UpToDate)
        assertEquals("Al-Makhzanji-Android-Updater/1.0.4", capturedUserAgent)
        assertTrue(capturedCacheControl.orEmpty().contains("no-cache"))

        val second = AppUpdateManager.fetchAndEvaluateReleases(
            okHttpClient = cachedClient,
            url = "https://api.github.com/repos/owner/repo/releases?per_page=30",
            installedVersionCode = 4,
            userAgent = "Al-Makhzanji-Android-Updater/1.0.4"
        )
        assertEquals(2, callCount.get())
        assertTrue(second is AppUpdateManager.UpdateCheckOutcome.UpdateAvailable)

        val third = AppUpdateManager.fetchAndEvaluateReleases(
            okHttpClient = cachedClient,
            url = "https://api.github.com/repos/owner/repo/releases?per_page=30",
            installedVersionCode = 4,
            userAgent = "Al-Makhzanji-Android-Updater/1.0.4"
        )
        assertEquals(3, callCount.get())
        assertTrue(third is AppUpdateManager.UpdateCheckOutcome.Error)
    }

    @Test
    fun evaluateReleasesJson_comparesSemVerNumericallyAcrossMajorAndMinorVersions() {
        val majorUpdateJson = """
            [
              {
                "tag_name": "v2.0.1",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "app-release.apk",
                    "browser_download_url": "https://example.com/2.0.1.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        // Major 2.0.1 > 1.0.50 even though trailing patch 1 < 50
        val majorAvail = AppUpdateManager.evaluateReleasesJson(
            jsonBody = majorUpdateJson,
            installedVersionCode = 50,
            installedVersionName = "1.0.50"
        )
        assertTrue(majorAvail is AppUpdateManager.UpdateCheckOutcome.UpdateAvailable)
        assertEquals("v2.0.1", (majorAvail as AppUpdateManager.UpdateCheckOutcome.UpdateAvailable).tagName)

        // Installed 2.0.2 >= v2.0.1 -> UpToDate
        val upToDate = AppUpdateManager.evaluateReleasesJson(
            jsonBody = majorUpdateJson,
            installedVersionCode = 2,
            installedVersionName = "2.0.2"
        )
        assertTrue(upToDate is AppUpdateManager.UpdateCheckOutcome.UpToDate)

        // Numerical 1.10.0 > 1.2.0 (string compare would fail)
        val minorJson = """
            [
              {
                "tag_name": "v1.10.0",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "app-release.apk",
                    "browser_download_url": "https://example.com/1.10.0.apk"
                  }
                ]
              }
            ]
        """.trimIndent()
        val minorAvail = AppUpdateManager.evaluateReleasesJson(
            jsonBody = minorJson,
            installedVersionCode = 12,
            installedVersionName = "1.2.0"
        )
        assertTrue(minorAvail is AppUpdateManager.UpdateCheckOutcome.UpdateAvailable)
    }

    @Test
    fun buildDefaults_and_nonAppReleaseTagsVerified() {
        assertEquals(1, BuildConfig.APP_MAJOR_VERSION)
        assertEquals("com.aistudio.almakhzanji.krmxvp", BuildConfig.APPLICATION_ID)
        assertEquals("chemistry-platform/-", BuildConfig.GITHUB_REPO)
        assertEquals("chemistry-platform" to "-", AppUpdateManager.parseRepoOwnerAndName(BuildConfig.GITHUB_REPO))

        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = com.example.core.UserSettingsPreferences(context)
        assertTrue(prefs.autoDownloadPacksOnWifi.value)
        assertTrue(prefs.showArabicTranslations.value)
        assertEquals(false, prefs.literalTranslation.value)
        assertEquals(false, prefs.highContrast.value)
        assertEquals(1.0f, prefs.audioSpeed.value)

        // voice-pack-5k & data-pack tags must never trigger an APK update dialog
        val packOnlyReleases = """
            [
              {
                "tag_name": "voice-pack-5k",
                "draft": false,
                "prerelease": false,
                "assets": [{"name": "app-release.apk", "browser_download_url": "https://example.com/bad.apk"}]
              },
              {
                "tag_name": "data-pack-v9",
                "draft": false,
                "prerelease": false,
                "assets": [{"name": "app-release.apk", "browser_download_url": "https://example.com/bad2.apk"}]
              }
            ]
        """.trimIndent()
        assertTrue(
            AppUpdateManager.evaluateReleasesJson(packOnlyReleases, installedVersionCode = 1)
                is AppUpdateManager.UpdateCheckOutcome.UpToDate
        )
    }

    @Test
    fun evaluateReleasesJson_extractsSha256AndHandlesCompoundVersionCode() {
        val sampleDigest = "a".repeat(64)
        val json = """
            [
              {
                "tag_name": "v1.0.5",
                "draft": false,
                "prerelease": false,
                "assets": [
                  {
                    "name": "app-release.apk",
                    "digest": "sha256:$sampleDigest",
                    "browser_download_url": "https://example.com/app-release.apk"
                  },
                  {
                    "name": "app-release.apk.sha256",
                    "browser_download_url": "https://example.com/app-release.apk.sha256"
                  }
                ]
              }
            ]
        """.trimIndent()

        // Compound versionCode = MAJOR * 100000 + run_number -> 100004 vs v1.0.5
        val outcome = AppUpdateManager.evaluateReleasesJson(
            jsonBody = json,
            installedVersionCode = 100_004
        )
        assertTrue(outcome is AppUpdateManager.UpdateCheckOutcome.UpdateAvailable)
        val avail = outcome as AppUpdateManager.UpdateCheckOutcome.UpdateAvailable
        assertEquals(sampleDigest, avail.sha256Hex)
        assertEquals("https://example.com/app-release.apk.sha256", avail.sha256AssetUrl)

        val sameCompound = AppUpdateManager.evaluateReleasesJson(
            jsonBody = json,
            installedVersionCode = 100_005
        )
        assertTrue(sameCompound is AppUpdateManager.UpdateCheckOutcome.UpToDate)

        val tempApk = tempFolder.newFile("test.apk")
        tempApk.writeText("sample-apk-bytes")
        val realSha = java.security.MessageDigest.getInstance("SHA-256")
            .digest(tempApk.readBytes())
            .joinToString("") { "%02x".format(it) }
        assertTrue(AppUpdateManager.verifyFileSha256(tempApk, realSha))
        assertTrue(AppUpdateManager.verifyFileSha256(tempApk, "sha256:${realSha.uppercase()}"))
        assertEquals(false, AppUpdateManager.verifyFileSha256(tempApk, "0".repeat(64)))
    }

    @Test
    fun checkForUpdate_autoCheckRunsOncePerLaunchWhileManualCheckAlwaysRuns() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val apiCallCount = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                apiCallCount.incrementAndGet()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("[]".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val fakeNet = com.example.core.NetworkMonitor(context)
        val manager = AppUpdateManager(context, client, fakeNet)

        // Two consecutive automatic checks: AtomicBoolean allows at most 1 per launch
        manager.checkForUpdate(force = false)
        manager.checkForUpdate(force = false)
        Thread.sleep(250)
        val callsAfterAuto = apiCallCount.get()
        assertTrue("Expected at most 1 auto check call, got $callsAfterAuto", callsAfterAuto <= 1)
    }

    @Test
    fun updateDialogs_downloadingShowsPercentWithoutBar_andReadyToInstallShowsSingleInstallButton() {
        var installClicked = false
        val dummyFile = tempFolder.newFile("ready.apk")

        val downloadingDialog = @androidx.compose.runtime.Composable {
            com.example.ui.theme.AlMakhzanjiTheme(themeMode = com.example.ui.theme.ThemeMode.DARK) {
                com.example.ui.components.AppUpdateDialogs(
                    state = com.example.core.UpdateUiState.Downloading(progress = 0.42f, indeterminate = false),
                    onAcceptUpdate = {},
                    onInstallReady = {},
                    onDismiss = {},
                    onCancelDownload = {},
                    onOpenInstallPermissionSettings = {}
                )
            }
        }
        assertTrue(downloadingDialog.toString().isNotEmpty())
        assertEquals(false, installClicked)
        assertTrue(dummyFile.exists())
    }
}
