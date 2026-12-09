package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.core.NetworkMonitor
import com.example.core.OfflinePackManager
import com.example.core.ProPackDownloadWorker
import com.example.core.UserSettingsPreferences
import com.example.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProPackAutoDownloadWorkerTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: UserSettingsPreferences
    private lateinit var packManager: OfflinePackManager
    private val recordedRequests = mutableListOf<Pair<String, String>>()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        val wmConfig = Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .setExecutor(Executors.newSingleThreadExecutor())
            .setTaskExecutor(Executors.newSingleThreadExecutor())
            .build()
        runCatching { WorkManager.initialize(context, wmConfig) }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        if (network != null) {
            val caps = ShadowNetworkCapabilities.newInstance()
            val shadowCaps = Shadows.shadowOf(caps)
            shadowCaps.addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            shadowCaps.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            Shadows.shadowOf(cm).setNetworkCapabilities(network, caps)
        }

        val sampleJson = """
            {
              "version": ${OfflinePackManager.REQUIRED_PACK_SCHEMA_VERSION},
              "words": [
                {
                  "word": "because",
                  "lang": "en",
                  "rank": 50,
                  "senses": [{"pos": "conjunction", "definition": "For the reason that.", "ar": "لِأَنَّ"}],
                  "colloquialArabic": [{"dialect": "Egyptian", "arabic": "عَلَشَان", "phonetic": "ʿalashān"}]
                }
              ],
              "idioms": [],
              "reverse_ar": []
            }
        """.trimIndent()
        val gzipped = ByteArrayOutputStream().use { bos ->
            GZIPOutputStream(bos).use { gz -> gz.write(sampleJson.toByteArray(Charsets.UTF_8)) }
            bos.toByteArray()
        }

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                recordedRequests.add(req.method to req.url.toString())
                if (req.method == "HEAD") {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("ETag", "\"v2-etag-1\"")
                        .header("Content-Length", gzipped.size.toString())
                        .body("".toResponseBody("application/octet-stream".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("ETag", "\"v2-etag-1\"")
                        .header("Content-Length", gzipped.size.toString())
                        .body(gzipped.toResponseBody("application/gzip".toMediaType()))
                        .build()
                }
            }
            .build()

        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = UserSettingsPreferences(context)
        prefs.setAutoDownloadPacksOnWifi(true)
        packManager = OfflinePackManager(
            context = context,
            dao = db.lexiconDao(),
            okHttpClient = client,
            networkMonitor = NetworkMonitor(context)
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun syncAutoDownloadSchedule_enqueuesUnmeteredWork_andCancelsWhenDisabled() {
        val wm = WorkManager.getInstance(context)
        packManager.syncAutoDownloadSchedule(true)

        val oneTimeInfos = wm.getWorkInfosForUniqueWork(OfflinePackManager.UNIQUE_AUTO_DOWNLOAD_WORK).get()
        assertEquals(1, oneTimeInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, oneTimeInfos[0].state)
        assertEquals(NetworkType.UNMETERED, oneTimeInfos[0].constraints.requiredNetworkType)

        val periodicInfos = wm.getWorkInfosForUniqueWork(OfflinePackManager.UNIQUE_AUTO_UPDATE_WORK).get()
        assertEquals(1, periodicInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, periodicInfos[0].state)
        assertEquals(NetworkType.UNMETERED, periodicInfos[0].constraints.requiredNetworkType)

        packManager.syncAutoDownloadSchedule(false)
        val afterCancel = wm.getWorkInfosForUniqueWork(OfflinePackManager.UNIQUE_AUTO_DOWNLOAD_WORK).get()
        assertTrue(afterCancel.isEmpty() || afterCancel.all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun workerDownloadsGzipPackAndSkipsWhenUpToDate() = runBlocking {
        assertTrue("Expected online Wi-Fi network in Robolectric", NetworkMonitor(context).isOnline())
        val result1 = ProPackDownloadWorker.executeAutoDownload(prefs, packManager, runAttemptCount = 0)
        if (result1 != ListenableWorker.Result.success()) {
            val probe = packManager.downloadOrUpdateSuspend(forceDownload = false)
            throw AssertionError(
                "Expected Success but got $result1 state=${packManager.state.value} requests=$recordedRequests probe=${probe.exceptionOrNull()?.stackTraceToString()}"
            )
        }
        assertEquals(1, db.lexiconDao().getOfflinePackCount())
        assertEquals("GET", recordedRequests.last().first)

        // Second invocation checks HEAD and skips re-download when ETag & length match
        val result2 = ProPackDownloadWorker.executeAutoDownload(prefs, packManager, runAttemptCount = 0)
        assertEquals(ListenableWorker.Result.success(), result2)
        assertEquals("HEAD", recordedRequests.last().first)
        assertEquals(2, recordedRequests.size)

        // When setting disabled, worker exits without hitting network
        prefs.setAutoDownloadPacksOnWifi(false)
        val result3 = ProPackDownloadWorker.executeAutoDownload(prefs, packManager, runAttemptCount = 0)
        assertEquals(ListenableWorker.Result.success(), result3)
        assertEquals(2, recordedRequests.size)
    }
}
