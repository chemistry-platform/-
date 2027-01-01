package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ArabicTextUtils
import com.example.core.DomainCatalog
import com.example.data.local.AppDatabase
import com.example.data.local.OfflinePackWordEntity
import com.example.domain.model.DictionaryDomain
import com.example.domain.model.ExpressionRow
import com.example.domain.model.PosSenseGroup
import com.example.domain.model.SenseItem
import com.example.domain.model.TatoebaSentence
import com.example.domain.model.WordEntry
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WordPageUpgradeTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun domainCatalog_hidesEmptyDomainsAndCountsRealEntries() {
        val entry = WordEntry(
            word = "crucial",
            displayWord = "crucial",
            isArabicWord = false,
            posGroups = listOf(
                PosSenseGroup(
                    partOfSpeech = "adjective",
                    partOfSpeechArabic = "صفة",
                    senses = listOf(
                        SenseItem(
                            index = 1,
                            partOfSpeech = "adjective",
                            partOfSpeechArabic = "صفة",
                            definition = "Extremely important.",
                            definitionArabic = "حاسم",
                            domains = listOf("general")
                        ),
                        SenseItem(
                            index = 2,
                            partOfSpeech = "adjective",
                            partOfSpeechArabic = "صفة",
                            definition = "Shaped like a cross.",
                            definitionArabic = "صليبي الشكل",
                            domains = listOf("medical")
                        )
                    )
                )
            ),
            tatoebaSentences = listOf(
                TatoebaSentence(
                    english = "The committee cast a crucial vote.",
                    arabic = "أدلت اللجنة بصوت حاسم.",
                    source = "OPUS UN",
                    domain = "political"
                )
            )
        )
        val expressions = listOf(
            ExpressionRow(source = "crucial factor", translation = "عامل حاسم", domain = "general"),
            ExpressionRow(source = "crucial trial", translation = "تجربة حاسمة", domain = "medical"),
            ExpressionRow(source = "crucial vote", translation = "تصويت حاسم", domain = "political")
        )

        val counts = DomainCatalog.computeNonEmptyDomainCounts(entry, expressions)
        val countMap = counts.toMap()

        assertEquals(2, countMap[DictionaryDomain.GENERAL])
        assertEquals(2, countMap[DictionaryDomain.MEDICAL])
        assertEquals(2, countMap[DictionaryDomain.POLITICAL])
        // Empty domains (legal, media, psychology) MUST be hidden
        assertTrue(DictionaryDomain.LEGAL !in countMap)
        assertTrue(DictionaryDomain.MEDIA !in countMap)
        assertTrue(DictionaryDomain.PSYCHOLOGY !in countMap)
    }

    @Test
    fun findReliableTargetHighlight_isConservativeAndNormalizesArabic() {
        val highlighted = DomainCatalog.findReliableTargetHighlight(
            arabicSentence = "هَذَا قَرَارٌ حَاسِمٌ لِلْغَايَةِ.",
            verifiedArabicGlosses = listOf("حاسم؛ فاصل")
        )
        assertEquals("حَاسِمٌ", highlighted)

        val none = DomainCatalog.findReliableTargetHighlight(
            arabicSentence = "هذا أمر مختلف تماماً عن المثال.",
            verifiedArabicGlosses = listOf("حاسم؛ فاصل")
        )
        assertEquals("", none)

        // Very short gloss (<3 letters) must not highlight randomly
        val tooShort = DomainCatalog.findReliableTargetHighlight(
            arabicSentence = "في البيت الكبير",
            verifiedArabicGlosses = listOf("في")
        )
        assertEquals("", tooShort)
    }

    @Test
    fun splitIntoSentences_handlesEnglishAndArabicPunctuation() {
        val enParts = DomainCatalog.splitIntoSentences("First sentence. Second sentence! Is there a third?")
        assertEquals(3, enParts.size)
        assertEquals("First sentence.", enParts[0])

        val arParts = DomainCatalog.splitIntoSentences("الجملة الأولى. الجملة الثانية؟ الجملة الثالثة!")
        assertEquals(3, arParts.size)
        assertTrue(arParts[1].endsWith("؟"))
    }

    @Test
    fun lexiconDao_getNearbyWordsBeforeAndAfter_returnsAlphabeticalNeighbors() = runBlocking {
        val sampleWords = listOf("crucial", "crucially", "crucible", "crucify", "crude", "cruel", "cruise")
        sampleWords.forEachIndexed { idx, w ->
            db.lexiconDao().upsertOfflinePackBatch(
                listOf(
                    OfflinePackWordEntity(
                        word = w,
                        normalizedWord = w,
                        lang = "en",
                        phonetic = "",
                        summaryDefinition = "meaning of $w",
                        previewSummary = "معنى $w",
                        posTagsCsv = "noun",
                        frequencyRank = 1000 + idx,
                        tagsCsv = "",
                        hasAwlTag = false,
                        payloadJson = "{}"
                    )
                )
            )
        }

        val before = db.lexiconDao().getNearbyWordsBefore("en", "crucify", 2)
        val after = db.lexiconDao().getNearbyWordsAfter("en", "crucify", 2)

        assertEquals(listOf("crucible", "crucially"), before.map { it.normalizedWord })
        assertEquals(listOf("crude", "cruel"), after.map { it.normalizedWord })
    }

    @Test
    fun arabicNormalization_ignoresDiacriticsHamzaYaTaMarbuta() {
        assertEquals(
            ArabicTextUtils.normalizeArabicForMatching("مَدْرَسَة"),
            ArabicTextUtils.normalizeArabicForMatching("مدرسه")
        )
        assertEquals(
            ArabicTextUtils.normalizeArabicForMatching("إِيمَان"),
            ArabicTextUtils.normalizeArabicForMatching("ايمان")
        )
        assertEquals(
            ArabicTextUtils.normalizeArabicForMatching("عَلَى"),
            ArabicTextUtils.normalizeArabicForMatching("علي")
        )
    }

    @Test
    fun crucialFixturePack_containsDistinctSensesDomainsAndExpressions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assetStream = javaClass.classLoader?.getResourceAsStream("assets/test_dictionary_pack.json")
            ?: run {
                val file = java.io.File("src/androidTest/assets/test_dictionary_pack.json")
                if (file.exists()) file.inputStream() else null
            }
        // Fallback when running under Gradle test task with Cwd=app
        val jsonText = (assetStream?.bufferedReader()?.use { it.readText() })
            ?: java.io.File("app/src/androidTest/assets/test_dictionary_pack.json").readText()
        assertTrue(context.packageName.isNotBlank())

        val root = JSONObject(jsonText)
        val words = root.getJSONArray("words")
        var crucialObj: JSONObject? = null
        for (i in 0 until words.length()) {
            val w = words.getJSONObject(i)
            if (w.optString("word") == "crucial") {
                crucialObj = w
                break
            }
        }
        assertTrue("Expected crucial entry in test_dictionary_pack.json", crucialObj != null)
        val senses: JSONArray = crucialObj!!.getJSONArray("senses")
        assertTrue(senses.length() >= 3)
        val distinctAr = (0 until senses.length()).map { senses.getJSONObject(it).optString("ar") }.toSet()
        assertEquals(senses.length(), distinctAr.size)

        val exprs: JSONArray = crucialObj.getJSONArray("expressions")
        assertTrue("Expected paginated expressions (>=11 rows)", exprs.length() >= 11)
        val exRich: JSONArray = crucialObj.getJSONArray("examplesRich")
        assertTrue(exRich.length() >= 3)
    }
}
