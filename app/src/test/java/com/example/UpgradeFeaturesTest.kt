package com.example

import com.example.core.DocxTextExtractor
import com.example.core.GeminiContextualTranslator
import com.example.core.PhoneticSimilarityEngine
import com.example.core.VerbPatternCatalog
import com.example.core.VerbPatternType
import com.example.domain.model.ConfusableCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UpgradeFeaturesTest {

    @Test
    fun verbPatternCatalog_attestsPassiveAndNeverGuesses() {
        val makePatterns = VerbPatternCatalog.lookup("make")
        assertTrue(makePatterns.isNotEmpty())
        assertEquals(VerbPatternType.OBJECT_INFINITIVE, makePatterns.first().type)
        assertNotNull(makePatterns.first().passiveFormulaEn)
        assertTrue(makePatterns.first().passiveFormulaEn!!.contains("be made"))

        val stopPatterns = VerbPatternCatalog.lookup("stop")
        assertEquals(2, stopPatterns.size)

        val enjoyPatterns = VerbPatternCatalog.lookup("enjoy")
        assertEquals(VerbPatternType.VERB_ING, enjoyPatterns.first().type)

        val decidePatterns = VerbPatternCatalog.lookup("decide")
        assertEquals(VerbPatternType.TO_INFINITIVE, decidePatterns.first().type)

        val arrivePatterns = VerbPatternCatalog.lookup("arrive")
        assertEquals(VerbPatternType.NONE, arrivePatterns.first().type)

        // Never guess patterns for unattested verbs
        assertTrue(VerbPatternCatalog.lookup("quixotify").isEmpty())
        assertFalse(VerbPatternCatalog.hasPatterns("nonexistentverbxyz"))
    }

    @Test
    fun phoneticSimilarityEngine_classifiesSoundSpellingAndBoth() {
        assertEquals(PhoneticSimilarityEngine.soundex("smith"), PhoneticSimilarityEngine.soundex("smyth"))
        assertEquals(PhoneticSimilarityEngine.phoneticSkeleton("knight"), PhoneticSimilarityEngine.phoneticSkeleton("night"))
        assertEquals(1, PhoneticSimilarityEngine.editDistance("knight", "night"))
        assertEquals(2, PhoneticSimilarityEngine.editDistance("kitten", "sittin"))

        val enriched = PhoneticSimilarityEngine.mergeWithOfflineSimilarity(
            headword = "night",
            existing = listOf(ConfusableCandidate("knight", listOf(PhoneticSimilarityEngine.LABEL_HOMOPHONE))),
            localVocabulary = listOf("knight", "light", "right", "zebra")
        )
        val knight = enriched.first { it.word == "knight" }
        assertEquals(PhoneticSimilarityEngine.MatchKind.BOTH, PhoneticSimilarityEngine.classifyLabels(knight.labels))

        val light = enriched.first { it.word == "light" }
        assertEquals(PhoneticSimilarityEngine.MatchKind.SPELLING_ONLY, PhoneticSimilarityEngine.classifyLabels(light.labels))

        assertTrue(enriched.none { it.word == "zebra" })
    }

    @Test
    fun geminiTranslator_wordCountingChunkingAndJsonParsing() {
        assertEquals(0, GeminiContextualTranslator.countWords("   "))
        assertEquals(5, GeminiContextualTranslator.countWords("one  two\nthree\tfour five"))

        val longText = (1..2500).joinToString(" ") { "word$it" }
        val chunks = GeminiContextualTranslator.chunkByParagraphs(longText, targetWords = 1000)
        assertEquals(3, chunks.size)
        assertEquals(2500, chunks.sumOf { GeminiContextualTranslator.countWords(it) })

        val sampleJson = """
            ```json
            {
              "translation": "مش كل اللي بيلمع دهب.",
              "idioms": [
                {
                  "phrase": "All that glitters is not gold",
                  "equivalent": "مش كل اللي بيلمع دهب",
                  "explanation": "Appearances can be deceiving."
                }
              ]
            }
            ```
        """.trimIndent()
        val (translated, notes) = GeminiContextualTranslator().parseChunkJsonResponse(sampleJson)
        assertEquals("مش كل اللي بيلمع دهب.", translated)
        assertEquals(1, notes.size)
        assertEquals("All that glitters is not gold", notes[0].phrase)
    }

    @Test
    fun docxExtractor_readsOnlyWordDocumentXmlAndEnforcesSizeLimit() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            val xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:body>
                    <w:p><w:r><w:t>Hello world.</w:t></w:r></w:p>
                    <w:p><w:r><w:t>Break a leg!</w:t></w:r></w:p>
                  </w:body>
                </w:document>
            """.trimIndent()
            zos.write(xml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("../evil.txt"))
            zos.write("ignored".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val extracted = DocxTextExtractor.extractText(ByteArrayInputStream(baos.toByteArray()))
        assertTrue(extracted.contains("Hello world."))
        assertTrue(extracted.contains("Break a leg!"))
        assertFalse(extracted.contains("ignored"))

        var threw = false
        try {
            DocxTextExtractor.extractText(ByteArrayInputStream(baos.toByteArray()), maxBytes = 20)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue("Expected zip-bomb size cap to throw", threw)
    }
}
