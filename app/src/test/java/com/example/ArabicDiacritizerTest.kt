package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ArabicDiacritizer
import com.example.core.ArabicTextUtils
import com.example.core.AudioPlayerManager
import com.example.core.NetworkMonitor
import com.example.core.TranslationManager
import com.example.core.UserSettingsPreferences
import com.example.data.local.AppDatabase
import com.example.data.remote.DatamuseApi
import com.example.data.remote.FreeDictionaryApi
import com.example.data.remote.TatoebaApi
import com.example.data.remote.WiktionaryApi
import com.example.data.repository.LexiconRepository
import com.example.data.repository.WordLoadState
import com.example.ui.theme.ARABIC_BLUE
import com.example.ui.theme.DarkSemanticColors
import com.example.ui.theme.LightSemanticColors
import com.example.ui.theme.NotoNaskhArabicFontFamily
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
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArabicDiacritizerTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: LexiconRepository

    @Before
    fun setUp() {
        ArabicDiacritizer.clearCacheForTest()
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(50, TimeUnit.MILLISECONDS)
            .readTimeout(50, TimeUnit.MILLISECONDS)
            .build()
        val offlineRetrofit = Retrofit.Builder()
            .baseUrl("http://127.0.0.1:1/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
        val offlineScalar = Retrofit.Builder()
            .baseUrl("http://127.0.0.1:1/")
            .client(okHttp)
            .build()
        val settings = UserSettingsPreferences(context)
        val networkMonitor = NetworkMonitor(context)
        val translationManager = TranslationManager(context, networkMonitor, settings)
        val audioManager = AudioPlayerManager(context, okHttp, settings)
        repository = LexiconRepository(
            dao = db.lexiconDao(),
            dictionaryApi = offlineRetrofit.create(FreeDictionaryApi::class.java),
            datamuseApi = offlineRetrofit.create(DatamuseApi::class.java),
            wiktionaryApi = offlineScalar.create(WiktionaryApi::class.java),
            tatoebaApi = offlineScalar.create(TatoebaApi::class.java),
            translationManager = translationManager,
            audioPlayerManager = audioManager,
            networkMonitor = networkMonitor
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun diacritizeSelective_preservesExistingHarakatVerbatim() {
        val input1 = "مُرّ"
        val input2 = "مَرَّ"
        val input3 = "كَتَبَ الطَّالِبُ الدَّرْسَ"
        assertEquals(input1, ArabicDiacritizer.diacritizeSelective(input1))
        assertEquals(input2, ArabicDiacritizer.diacritizeSelective(input2))
        assertEquals(input3, ArabicDiacritizer.diacritizeSelective(input3))
    }

    @Test
    fun diacritizeSelective_vocalizesUnambiguousWordsAndProclitics() {
        val phrase = ArabicDiacritizer.diacritizeSelective("انا في المدرسة")
        assertTrue(phrase.contains("أَنَا"))
        assertTrue(phrase.contains("فِي"))
        assertTrue(phrase.contains("الْمَدْرَسَة"))

        val withProclitics = ArabicDiacritizer.diacritizeSelective("والكتاب بالجامعة كالمدرسة")
        assertTrue(withProclitics.contains("وَالْكِتَاب"))
        assertTrue(withProclitics.contains("بِالْجَامِعَة"))
        assertTrue(withProclitics.contains("كَالْمَدْرَسَة"))
    }

    @Test
    fun diacritizeSelective_neverGuessesOnAmbiguousSkeletons() {
        val ambiguousInputs = listOf("مر", "علم", "كتب", "ذهب", "ملك", "شعر", "حمل", "عقد")
        ambiguousInputs.forEach { token ->
            val out = ArabicDiacritizer.diacritizeSelective(token)
            assertEquals("Expected ambiguous '$token' to remain unvocalized, got '$out'", token, out)
            assertFalse(ArabicTextUtils.hasArabicDiacritics(out))
        }
    }

    @Test
    fun diacritizeSelective_cacheIsBoundedAt512Entries() {
        ArabicDiacritizer.clearCacheForTest()
        for (i in 0 until 600) {
            ArabicDiacritizer.diacritizeSelective("مثال رقم $i كتاب")
        }
        assertTrue(ArabicDiacritizer.cacheSizeForTest() <= 512)
    }

    @Test
    fun ambiguousBuiltinLookup_and_diacriticSensitiveRanking() = runBlocking {
        // Offline built-in lookup for unvocalized "مر" must return separate groups for مُرّ / مَرَّ / مِرّ
        val groups = ArabicDiacritizer.lookupAmbiguousGroups("مر")
        val forms = groups.map { it.vocalizedForm }
        assertTrue("مُرّ" in forms)
        assertTrue(ArabicTextUtils.canonicalizeArabicWithDiacritics("مَرَّ") in forms)
        assertTrue("مِرّ" in forms)

        // Repository word entry also surfaces all ambiguous vocalized groups cleanly
        val state = repository.observeWordEntry("مر")
            .first { it is WordLoadState.Success && !it.isUpdating } as WordLoadState.Success
        assertTrue(state.entry.reverseArabicGroups.size >= 3)

        // Searching with explicit harakat "مُرّ" ranks "مُرّ" first before "مَرَّ"
        val exactSug = repository.getLiveSuggestionsPaged("مُرّ", offset = 0, limit = 20)
        assertTrue(exactSug.items.isNotEmpty())
        assertEquals("مُرّ", exactSug.items.first().word)
        assertTrue(exactSug.items.first().posPreview.contains("bitter"))

        // Searching without harakat "مر" returns both مُرّ and مَرَّ
        val unvocSug = repository.getLiveSuggestionsPaged("مر", offset = 0, limit = 20)
        val unvocWords = unvocSug.items.map { it.word }
        assertTrue("مُرّ" in unvocWords)
        assertTrue(ArabicTextUtils.canonicalizeArabicWithDiacritics("مَرَّ") in unvocWords)
    }

    @Test
    fun themeUsesBlueAndNotoNaskhArabic() {
        assertEquals(0xFF6CB4FFUL, ARABIC_BLUE.value shr 32)
        assertEquals(ARABIC_BLUE, DarkSemanticColors.arabicText)
        assertTrue(com.example.ui.theme.ContrastMath.contrastRatio(LightSemanticColors.arabicText, com.example.ui.theme.LightSurface) >= 7.0)
        assertEquals(ARABIC_BLUE, DarkSemanticColors.wordSubline)
        assertEquals(ARABIC_BLUE, DarkSemanticColors.definitionTranslation)
        assertEquals(com.example.ui.theme.EXAMPLE_AR, DarkSemanticColors.exampleTranslation)
        assertTrue(DarkSemanticColors.exampleTranslation != DarkSemanticColors.definitionTranslation)
        assertTrue(com.example.ui.theme.ContrastMath.contrastRatio(DarkSemanticColors.exampleTranslation, com.example.ui.theme.DarkSurface) >= 4.5)
        assertTrue(com.example.ui.theme.ContrastMath.contrastRatio(LightSemanticColors.exampleTranslation, com.example.ui.theme.LightSurface) >= 4.5)
        assertNotNull(NotoNaskhArabicFontFamily)
    }
}
