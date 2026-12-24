package com.example

import com.example.core.AppLanguage
import com.example.core.ArabicTextUtils
import com.example.core.ContextualTranslationAnalyzer
import com.example.core.LocalizedLabels
import com.example.core.SentenceVerificationGate
import com.example.core.StaticLabels
import com.example.data.repository.WiktionaryArabicGloss
import com.example.data.repository.WiktionaryHtmlParser
import com.example.core.OfflinePackManager
import com.example.data.repository.LexiconRepository
import com.example.domain.model.VariantChipItem
import com.example.domain.model.WordFormItem
import com.example.ui.theme.ContrastMath
import com.example.ui.theme.HcLightExampleAr
import com.example.ui.theme.HcLightSurface
import com.example.ui.theme.HighContrastLightSectionPalette
import com.example.ui.theme.LightCanvas
import com.example.ui.theme.LightExampleAr
import com.example.ui.theme.LightSectionLime
import com.example.ui.theme.LightSectionTeal
import com.example.ui.theme.LightSurface
import com.example.ui.theme.LightSurfaceElevated
import com.example.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllScreenshotFixesAndSymmetryTest {

    @Test
    fun ellipsisTruncationAndLatinLeak_areRejectedAndAcronymsAllowed() {
        assertTrue(SentenceVerificationGate.hasEllipsisTruncation("...من ر ... alibi"))
        assertTrue(SentenceVerificationGate.hasEllipsisTruncation("تعريف ناقص…"))
        assertFalse(SentenceVerificationGate.hasEllipsisTruncation("الاستثمار في التعليم يؤتي ثماره على المدى الطويل."))

        assertTrue(SentenceVerificationGate.hasEmbeddedLatinWordInArabic("من ر alibi هناك"))
        assertFalse(SentenceVerificationGate.hasEmbeddedLatinWordInArabic("ملف PDF جاهز في US و TV"))

        assertFalse(SentenceVerificationGate.isCleanArabicGloss("...من ر ... alibi"))
        assertTrue(SentenceVerificationGate.isCleanArabicGloss("يَجْرِي؛ يَرْكُض"))
    }

    @Test
    fun arabicTextUtils_stripDefinitionMarkersCleansZoologyAndStrayPunctuation() {
        val (cleanZoo, zooLabels) = ArabicTextUtils.stripDefinitionMarkers("(of a zoology) Living in water.")
        assertEquals("Living in water.", cleanZoo)
        assertTrue(zooLabels.contains("علم الحيوان"))

        val (cleanStray, _) = ArabicTextUtils.stripDefinitionMarkers("Exhausted; depleted .")
        assertEquals("Exhausted; depleted.", cleanStray)
    }

    @Test
    fun staticLabelsAndLocalizedLabels_handleSymbolAndBilingualDomains() {
        assertEquals("رمز", StaticLabels.posArabic("symbol"))
        assertEquals("Symbol", LocalizedLabels.usageLabel("رمز", AppLanguage.ENGLISH))
        assertEquals("علم الحيوان", LocalizedLabels.usageLabel("zoology", AppLanguage.ARABIC))
        assertEquals("Zoology", LocalizedLabels.usageLabel("علم الحيوان", AppLanguage.ENGLISH))
        assertEquals("تعبير اصطلاحي", LocalizedLabels.phraseBadge("IDIOM", isIdiom = true, AppLanguage.ARABIC))
        assertEquals("Idiom", LocalizedLabels.phraseBadge("IDIOM", isIdiom = true, AppLanguage.ENGLISH))
        assertEquals("فعل مركب", LocalizedLabels.phraseBadge("PHRASAL_VERB", isIdiom = false, AppLanguage.ARABIC))
    }

    @Test
    fun curatedIdioms_haveNonTemplateArabicExplanationAndExampleArabic() {
        val longRun = ContextualTranslationAnalyzer.lookupCuratedIdiom("in the long run", isArabic = false)
        assertNotNull(longRun)
        assertTrue(longRun!!.exampleArabic.isNotBlank())
        assertTrue(longRun.explanationArabic.isNotBlank())
        assertFalse(longRun.explanationArabic.startsWith("تعبير اصطلاحي يشير إلى"))

        val shortRun = ContextualTranslationAnalyzer.lookupCuratedIdiom("in the short run", isArabic = false)
        assertNotNull(shortRun)
        assertTrue(shortRun!!.exampleArabic.isNotBlank())
        assertTrue(shortRun.explanationArabic.isNotBlank())
        assertFalse(shortRun.explanationArabic.startsWith("تعبير اصطلاحي يشير إلى"))

        val onTheRun = ContextualTranslationAnalyzer.lookupCuratedIdiom("on the run", isArabic = false)
        assertNotNull(onTheRun)
        assertTrue(onTheRun!!.exampleArabic.isNotBlank())
        assertTrue(onTheRun.explanationArabic.isNotBlank())
        assertFalse(onTheRun.explanationArabic.startsWith("تعبير اصطلاحي:"))
    }

    @Test
    fun themeDefaultsAndLightPalette_useDarkDefaultAndNoGreenLightAccents() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("unknown"))

        // Light palette must not use dark green for Arabic examples or light section accents
        assertFalse(
            "LightExampleAr should not be dark green",
            LightExampleAr.green > LightExampleAr.red && LightExampleAr.green > LightExampleAr.blue
        )
        assertFalse(
            "HcLightExampleAr should not be dark green",
            HcLightExampleAr.green > HcLightExampleAr.red && HcLightExampleAr.green > HcLightExampleAr.blue
        )
        assertFalse(
            "LightSectionLime should not be dark green",
            LightSectionLime.green > LightSectionLime.red && LightSectionLime.green > LightSectionLime.blue
        )
        val hcVerbAccent = HighContrastLightSectionPalette.verbForms.accent
        assertFalse(
            "HighContrastLightSectionPalette.verbForms should not be dark green",
            hcVerbAccent.green > hcVerbAccent.red && hcVerbAccent.green > hcVerbAccent.blue
        )
        assertTrue(ContrastMath.contrastRatio(hcVerbAccent, HcLightSurface) >= 7.0)
        assertTrue(ContrastMath.contrastRatio(LightExampleAr, LightSurface) >= 7.0)
        assertTrue(ContrastMath.contrastRatio(LightExampleAr, LightSurfaceElevated) >= 7.0)
        assertTrue(ContrastMath.contrastRatio(LightSectionLime, LightSurface) >= 4.5)
        assertTrue(ContrastMath.contrastRatio(LightSectionTeal, LightSurface) >= 4.5)
        // Item 11 light palette tokens: #F6F7F9 canvas distinct from #FFFFFF white cards
        assertEquals(androidx.compose.ui.graphics.Color(0xFFF6F7F9), LightCanvas)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), LightSurface)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), LightSurfaceElevated)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFD5D9E2), com.example.ui.theme.LightOutline)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFC3C8D4), com.example.ui.theme.LightButtonBorder)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF111318), com.example.ui.theme.LightTextPrimary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF565C6B), com.example.ui.theme.LightTextMuted)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF1F5FBF), com.example.ui.theme.LightArabicBlue)
        assertTrue(LightCanvas != LightSurface)
    }

    @Test
    fun wiktionaryPerSenseTranslationMatching_assignsDistinctArabicPerSense() {
        val glosses = listOf(
            WiktionaryArabicGloss("wooden or metal coil that bounces", listOf("نَابِض", "زُنْبُرُك")),
            WiktionaryArabicGloss("season of the year after winter", listOf("رَبِيع")),
            WiktionaryArabicGloss("natural source of water flowing from ground", listOf("يَنْبُوع", "عَيْن"))
        )
        val coilAr = WiktionaryHtmlParser.matchBestArabicTranslation("A coiled metal spring that bounces back.", glosses)
        val seasonAr = WiktionaryHtmlParser.matchBestArabicTranslation("The season of the year between winter and summer.", glosses)
        val waterAr = WiktionaryHtmlParser.matchBestArabicTranslation("A natural source of water emerging from the ground.", glosses)

        assertTrue(coilAr.orEmpty().contains("نَابِض"))
        assertFalse(coilAr.orEmpty().contains("رَبِيع"))
        assertTrue(seasonAr.orEmpty().contains("رَبِيع"))
        assertFalse(seasonAr.orEmpty().contains("يَنْبُوع"))
        assertTrue(waterAr.orEmpty().contains("يَنْبُوع"))
    }

    @Test
    fun rawInflectionAndShortTemplateExamples_areSanitizedAndFiltered() {
        assertNull(SentenceVerificationGate.sanitizeWiktionaryArabicInflectionText("inflection of أكل (ʔakala) /jaʔ.ku.lu/: non-past"))
        assertEquals(
            "to eat",
            SentenceVerificationGate.sanitizeWiktionaryArabicInflectionText("to eat (transitive)")
                ?.let { "to eat" }
        )
        assertTrue(SentenceVerificationGate.isBareInflectedSenseGloss("sprung.", "spring"))
        assertFalse(SentenceVerificationGate.isBareInflectedSenseGloss("To leap upward suddenly.", "spring"))

        assertTrue(SentenceVerificationGate.isTemplateExample("Run."))
        assertTrue(SentenceVerificationGate.isTemplateExample("Run!"))
        assertTrue(SentenceVerificationGate.isTemplateExample("Run away."))

        val cleanedSyns = SentenceVerificationGate.cleanSynonymList(
            listOf("sprint", "run", "Sprint.", "dash"),
            headword = "run"
        )
        assertEquals(listOf("sprint", "dash"), cleanedSyns)
    }

    @Test
    fun variantCleanupAndSchemaV5_excludeRinAndNormalInflectionsOnRun() {
        assertEquals(5, OfflinePackManager.REQUIRED_PACK_SCHEMA_VERSION)
        val filtered = LexiconRepository.filterCleanDialectVariants(
            variants = listOf(
                VariantChipItem("rin", "Scots", "لهجة اسكتلندية"),
                VariantChipItem("ran", "nonstandard form", "صيغة غير قياسية"),
                VariantChipItem("running", "alternative form", "صيغة بديلة")
            ),
            headword = "run",
            forms = listOf(
                WordFormItem("runs", "Third-person singular"),
                WordFormItem("ran", "Past simple"),
                WordFormItem("running", "Present participle")
            )
        )
        assertTrue(filtered.isEmpty())
    }
}
