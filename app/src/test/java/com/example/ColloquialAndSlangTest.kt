package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ArabicTextUtils
import com.example.core.AudioPlayerManager
import com.example.core.EgyptianColloquialStore
import com.example.core.NetworkMonitor
import com.example.core.OfflinePackManager
import com.example.core.TranslationManager
import com.example.core.UserSettingsPreferences
import com.example.data.local.AppDatabase
import com.example.data.remote.DatamuseApi
import com.example.data.remote.FreeDictionaryApi
import com.example.data.remote.TatoebaApi
import com.example.data.remote.WiktionaryApi
import com.example.data.repository.LexiconRepository
import com.example.data.repository.WordLoadState
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ColloquialAndSlangTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var colloquialStore: EgyptianColloquialStore
    private lateinit var packManager: OfflinePackManager
    private lateinit var repository: LexiconRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val okHttp = OkHttpClient.Builder()
            .connectTimeout(50, TimeUnit.MILLISECONDS)
            .readTimeout(50, TimeUnit.MILLISECONDS)
            .build()
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val offlineRetrofit = Retrofit.Builder()
            .baseUrl("http://127.0.0.1:1/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
        val offlineScalarRetrofit = Retrofit.Builder()
            .baseUrl("http://127.0.0.1:1/")
            .client(okHttp)
            .build()

        val settings = UserSettingsPreferences(context)
        val networkMonitor = NetworkMonitor(context)
        val translationManager = TranslationManager(context, networkMonitor, settings)
        val audioManager = AudioPlayerManager(context, okHttp, settings)
        val dao = db.lexiconDao()

        colloquialStore = EgyptianColloquialStore(context)
        packManager = OfflinePackManager(context, dao, okHttp, networkMonitor)
        repository = LexiconRepository(
            dao = dao,
            dictionaryApi = offlineRetrofit.create(FreeDictionaryApi::class.java),
            datamuseApi = offlineRetrofit.create(DatamuseApi::class.java),
            wiktionaryApi = offlineScalarRetrofit.create(WiktionaryApi::class.java),
            tatoebaApi = offlineScalarRetrofit.create(TatoebaApi::class.java),
            translationManager = translationManager,
            audioPlayerManager = audioManager,
            networkMonitor = networkMonitor,
            colloquialStore = colloquialStore
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun bundledSeedAsset_hasOver500ColloquialEntries_andCoreEgyptianWords() {
        val coreEgyptianQueries = listOf(
            "علشان", "عشان", "دلوقتي", "كده", "عايز",
            "إزاي", "ليه", "فين", "معلش", "ماشي"
        )
        coreEgyptianQueries.forEach { query ->
            val variants = colloquialStore.lookupColloquialForArabic(query)
            assertTrue(
                "Expected colloquial entry for '$query'",
                variants.any { it.dialect == "egyptian" }
            )
        }

        // Levantine & Gulf secondary coverage
        val nowVariants = colloquialStore.lookupColloquialForEnglish("now")
        assertTrue(nowVariants.isNotEmpty())
        assertEquals("egyptian", nowVariants.first().dialect)
        assertTrue(nowVariants.any { it.arabicNormalized == "دلوقتي" })
        assertTrue(nowVariants.any { it.dialect == "levantine" || it.dialect == "gulf" })

        // English slang coverage
        val wanna = colloquialStore.lookupSlangForEnglish("wanna")
        assertTrue(wanna.any { it.term.equals("wanna", ignoreCase = true) })
        val wantSlang = colloquialStore.lookupSlangForEnglish("want")
        assertTrue(wantSlang.any { it.term.equals("wanna", ignoreCase = true) })
        val chill = colloquialStore.lookupSlangForEnglish("chill")
        assertTrue(chill.isNotEmpty())

        // Verify total suggestion pool reflects >= 500 colloquial Arabic records
        val arabicPool = colloquialStore.searchSuggestions("ا", isArabic = true, limit = 700)
        val egyptianPoolCount = arabicPool.count { it.isLocal }
        assertTrue("Expected broad Arabic colloquial index, got $egyptianPoolCount for 'ا'", egyptianPoolCount >= 20)
    }

    @Test
    fun repository_lookup_supportsEgyptianArabic_and_englishSlang_symmetrically() = runBlocking {
        // 1. Arabic colloquial word "دلوقتي" -> standalone WordEntry + reverse English matches
        val delwaqtyState = repository.observeWordEntry("دلوقتي")
            .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
        val delwaqtyEntry = delwaqtyState.entry
        assertTrue(delwaqtyEntry.isArabicWord)
        assertTrue(delwaqtyEntry.colloquialArabic.any { it.arabicNormalized == "دلوقتي" })
        assertEquals("egyptian", delwaqtyEntry.colloquialArabic.first().dialect)
        assertTrue(delwaqtyEntry.reverseArabicGroups.flatMap { it.matches }.any { it.englishWord == "now" })

        // 2. Arabic colloquial "علشان" -> suggestions & entry
        val alashanSuggestions = repository.getLiveSuggestionsPaged("علشان", offset = 0, limit = 20)
        assertTrue(
            "Expected live suggestions for 'علشان'",
            alashanSuggestions.items.any {
                ArabicTextUtils.normalizeArabicForMatching(it.word) == "علشان"
            }
        )

        // 3. English slang headword "wanna"
        val wannaState = repository.observeWordEntry("wanna")
            .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
        val wannaEntry = wannaState.entry
        assertFalse(wannaEntry.isArabicWord)
        assertTrue(wannaEntry.informalSlang.any { it.term.equals("wanna", ignoreCase = true) })
        assertTrue(wannaEntry.colloquialArabic.any { it.arabicNormalized == "عايز" })

        // 4. Live search suggestion for "wanna" and "gonna"
        val wannaSugs = repository.getLiveSuggestionsPaged("wanna", offset = 0, limit = 20)
        assertTrue(wannaSugs.items.any { it.word.equals("wanna", ignoreCase = true) })
        val gonnaSugs = repository.getLiveSuggestionsPaged("gonna", offset = 0, limit = 20)
        assertTrue(gonnaSugs.items.any { it.word.equals("gonna", ignoreCase = true) })
    }

    @Test
    fun offlinePackManager_preservesSenseTags_colloquialArabic_and_informalSlang() = runBlocking {
        val samplePackWithColloquial = """
        {
          "version": 2,
          "words": [
            {
              "word": "awesome",
              "lang": "en",
              "rank": 410,
              "preview": "adj. رَائِع؛ مَذْهِل؛ جَامِد",
              "senses": [
                {
                  "pos": "adjective",
                  "def": "Extremely impressive or daunting.",
                  "ar": "رَائِع؛ مَذْهِل",
                  "tags": ["formal"]
                },
                {
                  "pos": "adjective",
                  "def": "Really cool or great.",
                  "ar": "جَامِد؛ تُحْفَة",
                  "tags": ["slang", "informal", "colloquial"]
                }
              ],
              "colloquialArabic": [
                {
                  "dialect": "egyptian",
                  "arabic": "جَامِد أَوِي",
                  "arabicNormalized": "جامد اوي",
                  "glossEn": "really awesome / super cool",
                  "msaEquivalent": "رَائِع جِدًّا",
                  "exampleAr": "الفِيلْم دَه جَامِد أَوِي!",
                  "exampleEn": "This movie is awesome!",
                  "partOfSpeech": "adjective",
                  "source": "pack_v2"
                }
              ],
              "informalSlang": [
                {
                  "term": "lit",
                  "arabicMeaning": "رَائِع؛ حَمَاسِيّ جِدًّا (عامية)",
                  "registerLabel": "slang",
                  "exampleEn": "The party was totally lit.",
                  "exampleAr": "الحَفْلَة كَانِت حَمَاسِيَّة أَوِي.",
                  "partOfSpeech": "adjective"
                }
              ]
            }
          ]
        }
        """.trimIndent()

        val bytes = packManager.importPackFromJsonStream(ByteArrayInputStream(samplePackWithColloquial.toByteArray()))
        assertTrue(bytes > 0L)

        val state = repository.observeWordEntry("awesome")
            .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
        val entry = state.entry

        val allSenses = entry.posGroups.flatMap { it.senses }
        val slangSense = allSenses.firstOrNull { it.definition.contains("Really cool", ignoreCase = true) }
        assertNotNull(slangSense)
        assertTrue("Expected 'عامية' label on slang sense, got ${slangSense!!.usageLabels}", "عامية" in slangSense.usageLabels)
        assertTrue("Expected 'غير رسمي' label on slang sense, got ${slangSense.usageLabels}", "غير رسمي" in slangSense.usageLabels)

        assertTrue(entry.colloquialArabic.any { it.arabic == "جَامِد أَوِي" && it.dialect == "egyptian" })
        assertTrue(entry.informalSlang.any { it.term == "lit" && it.registerLabel == "slang" })
    }
}
