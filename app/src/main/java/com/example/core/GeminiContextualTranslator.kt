package com.example.core

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

@Immutable
data class IdiomExplanationNote(
    val phrase: String,
    val equivalent: String,
    val explanation: String
)

@Immutable
data class ContextualTranslationResult(
    val fullTranslation: String,
    val idiomNotes: List<IdiomExplanationNote> = emptyList(),
    val glossarySummary: String = "",
    val chunkCount: Int = 1,
    val wordCount: Int = 0,
    val modelUsed: String = ""
)

class GeminiRateLimitException(message: String) : IOException(message)
class GeminiApiException(val code: Int, message: String) : IOException(message)

/**
 * Contextual translator powered by the Gemini API free tier using the user's own API key.
 * - Supports up to 8,000 words via paragraph-aware chunking.
 * - Pass 1 reads the full text context (when multi-chunk) to build a consistent glossary & tone guide.
 * - Pass 2 translates each chunk using that glossary, translating idioms/proverbs by meaning
 *   (preferring natural Egyptian Arabic equivalents when translating into Arabic) and explaining them.
 * - Sends the API key strictly in the HTTPS `x-goog-api-key` header (never in URL or logs).
 * - Handles HTTP 429 / 503 rate limits with Retry-After and exponential backoff.
 */
class GeminiContextualTranslator(
    private val client: OkHttpClient = defaultClient()
) {

    suspend fun translateContextually(
        text: String,
        sourceLangLabel: String,
        targetLangLabel: String,
        isTargetArabic: Boolean,
        apiKey: String,
        onProgress: (percent: Int, status: String) -> Unit = { _, _ -> }
    ): Result<ContextualTranslationResult> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Missing Gemini API key"))
        }
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Empty input text"))
        }
        val totalWords = countWords(cleanText)
        if (totalWords > MAX_WORDS) {
            return@withContext Result.failure(
                IllegalArgumentException("Text exceeds the $MAX_WORDS-word limit ($totalWords words).")
            )
        }

        val chunks = chunkByParagraphs(cleanText, CHUNK_TARGET_WORDS)
        var modelUsed = MODELS.first()

        try {
            // Pass 1: Build compact whole-context glossary & tone guide when translating multi-chunk documents
            val glossary = if (chunks.size > 1) {
                onProgress(8, "Reading full context & building consistent glossary…")
                val sampleContext = buildContextSample(cleanText, MAX_CONTEXT_SAMPLE_CHARS)
                val glossaryPrompt = buildString {
                    appendLine("You are a senior literary $sourceLangLabel-to-$targetLangLabel translator.")
                    appendLine("Read the full text excerpt below and return ONLY a compact JSON object with:")
                    appendLine("{\"tone\":\"short tone/register note\",\"glossary\":{\"term\":\"consistent $targetLangLabel translation\"}}")
                    appendLine("Include up to 25 key recurring terms, names, or technical concepts so all chunks stay consistent.")
                    if (isTargetArabic) {
                        appendLine("When an idiom or proverb appears, prefer natural Egyptian Arabic or clear Modern Standard Arabic by meaning rather than literal translation.")
                    }
                    appendLine()
                    appendLine("TEXT:")
                    append(sampleContext)
                }
                val (rawGlossary, used) = callGeminiWithFallback(glossaryPrompt, cleanKey, expectJson = true, onProgress = onProgress)
                modelUsed = used
                extractGlossarySummary(rawGlossary)
            } else {
                ""
            }

            // Pass 2: Translate each chunk with full glossary consistency + idiom/proverb explanations
            val translatedParts = ArrayList<String>(chunks.size)
            val allIdioms = ArrayList<IdiomExplanationNote>()
            val seenIdioms = HashSet<String>()

            chunks.forEachIndexed { idx, chunk ->
                coroutineContext.ensureActive()
                val basePct = if (chunks.size > 1) 15 else 10
                val span = if (chunks.size > 1) 80 else 85
                val pct = basePct + ((idx * span) / chunks.size.coerceAtLeast(1))
                onProgress(pct, "Translating part ${idx + 1} of ${chunks.size}…")

                val prompt = buildChunkPrompt(
                    chunk = chunk,
                    chunkIndex = idx + 1,
                    totalChunks = chunks.size,
                    sourceLangLabel = sourceLangLabel,
                    targetLangLabel = targetLangLabel,
                    isTargetArabic = isTargetArabic,
                    glossary = glossary
                )
                val (rawResponse, used) = callGeminiWithFallback(prompt, cleanKey, expectJson = true, onProgress = onProgress)
                modelUsed = used
                val parsed = parseChunkJsonResponse(rawResponse)
                translatedParts.add(parsed.first)
                for (note in parsed.second) {
                    val key = note.phrase.trim().lowercase()
                    if (key.isNotEmpty() && seenIdioms.add(key)) {
                        allIdioms.add(note)
                    }
                }
            }

            onProgress(100, "Contextual translation complete")
            Result.success(
                ContextualTranslationResult(
                    fullTranslation = translatedParts.joinToString("\n\n").trim(),
                    idiomNotes = allIdioms,
                    glossarySummary = glossary,
                    chunkCount = chunks.size,
                    wordCount = totalWords,
                    modelUsed = modelUsed
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private suspend fun callGeminiWithFallback(
        prompt: String,
        apiKey: String,
        expectJson: Boolean,
        onProgress: (Int, String) -> Unit
    ): Pair<String, String> {
        var lastError: Throwable? = null
        for (model in MODELS) {
            try {
                val text = callGeminiModelWithRetry(model, prompt, apiKey, expectJson, onProgress)
                return text to model
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: GeminiApiException) {
                lastError = err
                // Only fall back to next model if model unavailable/not-found/rate-limited
                if (err.code !in setOf(404, 429, 503)) throw err
            } catch (err: GeminiRateLimitException) {
                lastError = err
            }
        }
        throw lastError ?: IOException("Gemini API request failed")
    }

    private suspend fun callGeminiModelWithRetry(
        model: String,
        prompt: String,
        apiKey: String,
        expectJson: Boolean,
        onProgress: (Int, String) -> Unit
    ): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val bodyJson = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", 0.2)
                    if (expectJson) {
                        put("responseMimeType", "application/json")
                    }
                }
            )
        }
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val reqBody = bodyJson.toString().toRequestBody(mediaType)

        var backoffMs = INITIAL_BACKOFF_MS
        for (attempt in 0..MAX_RETRIES) {
            coroutineContext.ensureActive()
            val req = Request.Builder()
                .url(url)
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json")
                .post(reqBody)
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val root = JSONObject(raw)
                    val text = root
                        .optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        .orEmpty()
                        .trim()
                    if (text.isEmpty()) {
                        throw IOException("Empty response from Gemini")
                    }
                    return text
                }
                if (resp.code == 429 || resp.code == 503) {
                    if (attempt == MAX_RETRIES) {
                        throw GeminiRateLimitException("Rate limited (${resp.code}). Please wait and try again.")
                    }
                    val retryAfterSec = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 30L)
                    val waitMs = if (retryAfterSec != null) retryAfterSec * 1000L else backoffMs
                    onProgress(-1, "Rate limit reached — retrying in ${waitMs / 1000L}s…")
                    delay(waitMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(MAX_BACKOFF_MS)
                } else {
                    val errMsg = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty().ifBlank { "HTTP ${resp.code}" }
                    // Never include apiKey in error messages
                    throw GeminiApiException(resp.code, errMsg.replace(apiKey, "[redacted]"))
                }
            }
        }
        throw GeminiRateLimitException("Rate limit retries exhausted")
    }

    private fun buildChunkPrompt(
        chunk: String,
        chunkIndex: Int,
        totalChunks: Int,
        sourceLangLabel: String,
        targetLangLabel: String,
        isTargetArabic: Boolean,
        glossary: String
    ): String = buildString {
        appendLine("You are an expert $sourceLangLabel-to-$targetLangLabel contextual translator.")
        appendLine("Translate part $chunkIndex of $totalChunks accurately and naturally, preserving paragraph breaks.")
        appendLine("Do NOT translate idioms or proverbs literally — translate them by meaning.")
        if (isTargetArabic) {
            appendLine("When natural, use idiomatic Egyptian Arabic equivalents for proverbs/idioms and clearly note them in the 'idioms' array; keep the main prose clear and readable.")
        }
        if (glossary.isNotBlank()) {
            appendLine("Keep terminology strictly consistent with this context glossary:")
            appendLine(glossary)
        }
        appendLine("Return ONLY valid JSON in this exact shape:")
        appendLine("""{"translation":"...","idioms":[{"phrase":"original idiom/proverb","equivalent":"idiomatic equivalent","explanation":"short meaning explanation"}]}""")
        appendLine()
        appendLine("TEXT:")
        append(chunk)
    }

    private fun extractGlossarySummary(rawJson: String): String {
        val cleaned = stripCodeFences(rawJson)
        return runCatching {
            val obj = kotlinx.serialization.json.Json.parseToJsonElement(cleaned) as? kotlinx.serialization.json.JsonObject
                ?: return@runCatching ""
            val tone = (obj["tone"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty().trim()
            val glossaryObj = obj["glossary"] as? kotlinx.serialization.json.JsonObject
            val pairs = mutableListOf<String>()
            if (glossaryObj != null) {
                for ((k, v) in glossaryObj) {
                    if (pairs.size >= 25) break
                    val key = k.trim()
                    val valStr = (v as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty().trim()
                    if (key.isNotEmpty() && valStr.isNotEmpty()) {
                        pairs.add("$key → $valStr")
                    }
                }
            }
            buildString {
                if (tone.isNotEmpty()) appendLine("Tone: $tone")
                if (pairs.isNotEmpty()) append(pairs.joinToString("; "))
            }.trim()
        }.getOrDefault("")
    }

    internal fun parseChunkJsonResponse(raw: String): Pair<String, List<IdiomExplanationNote>> {
        val cleaned = stripCodeFences(raw)
        return runCatching {
            val obj = kotlinx.serialization.json.Json.parseToJsonElement(cleaned) as? kotlinx.serialization.json.JsonObject
                ?: return@runCatching cleaned to emptyList<IdiomExplanationNote>()
            val translation = (obj["translation"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty().trim()
            val arr = obj["idioms"] as? kotlinx.serialization.json.JsonArray
            val notes = ArrayList<IdiomExplanationNote>()
            if (arr != null) {
                for (el in arr) {
                    val item = el as? kotlinx.serialization.json.JsonObject ?: continue
                    val phrase = (item["phrase"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty().trim()
                    val eq = (item["equivalent"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty().trim()
                    val exp = (item["explanation"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty().trim()
                    if (phrase.isNotEmpty() && (eq.isNotEmpty() || exp.isNotEmpty())) {
                        notes.add(IdiomExplanationNote(phrase = phrase, equivalent = eq, explanation = exp))
                    }
                }
            }
            (if (translation.isNotEmpty()) translation else cleaned) to notes
        }.getOrElse {
            cleaned to emptyList()
        }
    }

    private fun stripCodeFences(raw: String): String {
        val s = raw.trim()
        if (!s.startsWith("```")) return s
        val firstNewline = s.indexOf('\n')
        val withoutOpen = if (firstNewline >= 0) s.substring(firstNewline + 1) else s.drop(3)
        return withoutOpen.removeSuffix("```").trim()
    }

    companion object {
        const val MAX_WORDS = 8_000
        const val CHUNK_TARGET_WORDS = 1_200
        private const val MAX_CONTEXT_SAMPLE_CHARS = 18_000
        private const val MAX_RETRIES = 3
        private const val INITIAL_BACKOFF_MS = 2_000L
        private const val MAX_BACKOFF_MS = 20_000L
        private val MODELS = listOf("gemini-2.5-flash", "gemini-2.0-flash")

        fun countWords(text: String): Int {
            val t = text.trim()
            if (t.isEmpty()) return 0
            return t.split(Regex("\\s+")).count { it.isNotEmpty() }
        }

        fun chunkByParagraphs(text: String, targetWords: Int = CHUNK_TARGET_WORDS): List<String> {
            val clean = text.trim()
            if (clean.isEmpty()) return emptyList()
            if (countWords(clean) <= targetWords) return listOf(clean)

            val paragraphs = clean.split(Regex("\\n\\s*\\n"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val out = ArrayList<String>()
            val current = StringBuilder()
            var currentWords = 0

            for (para in paragraphs) {
                val pWords = countWords(para)
                if (pWords > targetWords) {
                    if (current.isNotEmpty()) {
                        out.add(current.toString().trim())
                        current.clear()
                        currentWords = 0
                    }
                    // Split oversized single paragraph by sentence boundaries
                    val words = para.split(Regex("\\s+"))
                    var i = 0
                    while (i < words.size) {
                        val end = (i + targetWords).coerceAtMost(words.size)
                        out.add(words.subList(i, end).joinToString(" "))
                        i = end
                    }
                } else {
                    if (currentWords > 0 && currentWords + pWords > targetWords) {
                        out.add(current.toString().trim())
                        current.clear()
                        currentWords = 0
                    }
                    if (current.isNotEmpty()) current.append("\n\n")
                    current.append(para)
                    currentWords += pWords
                }
            }
            if (current.isNotEmpty()) out.add(current.toString().trim())
            return out
        }

        private fun buildContextSample(text: String, maxChars: Int): String {
            if (text.length <= maxChars) return text
            val head = maxChars / 2
            val tail = maxChars / 4
            val midStart = (text.length / 2 - maxChars / 8).coerceAtLeast(head)
            val midEnd = (midStart + maxChars / 4).coerceAtMost(text.length - tail)
            return buildString {
                append(text.substring(0, head))
                append("\n\n[...]\n\n")
                append(text.substring(midStart, midEnd))
                append("\n\n[...]\n\n")
                append(text.substring(text.length - tail))
            }
        }

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
