package com.example

import com.example.core.InflectionFormHelper
import com.example.core.LinguisticRanker
import com.example.domain.model.SenseItem
import com.example.domain.model.SenseSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinguisticRankerPerformanceTest {

    @Test
    fun performanceStress2000EntriesRankAndDedupCompletesFast() {
        val sample = (1..2000).map { idx ->
            SenseItem(
                index = idx,
                partOfSpeech = if (idx % 3 == 0) "verb" else "noun",
                partOfSpeechArabic = if (idx % 3 == 0) "فعل" else "اسم",
                definition = if (idx % 10 == 0) {
                    "third-person singular simple present indicative of eat"
                } else {
                    "Unique stress definition number $idx for lexicon quality benchmarking."
                },
                definitionArabic = "معنى رقم $idx",
                source = SenseSource.OFFLINE_PACK
            )
        }
        // Warm up static tables outside the timed ranking pass
        InflectionFormHelper.isFormOfGloss("third-person singular simple present indicative of eat")
        LinguisticRanker.dedupAndRankSenses(sample.take(11))

        val startNs = System.nanoTime()
        val deduped = LinguisticRanker.dedupAndRankSenses(sample)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

        println("LinguisticRanker 2000-entry dedup+rank elapsed=${elapsedMs}ms out=${deduped.size}")
        assertTrue("2000 entries dedup took ${elapsedMs}ms (> 1500ms)", elapsedMs < 1500L)
        assertEquals(1800, deduped.size)
        assertEquals("verb", deduped.first().partOfSpeech)
    }
}
