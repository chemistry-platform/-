package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.ChunkSlice
import com.example.core.FileTranslationManager
import com.example.core.GeminiContextualTranslator
import com.example.core.IdiomExplanationNote
import com.example.core.InputDocumentType
import com.example.core.LanguagePackInfo
import com.example.core.MissingLanguagePackException
import com.example.core.SecureApiKeyStore
import com.example.core.TranslationManager
import com.google.mlkit.nl.translate.TranslateLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter

data class TranslationUiState(
    val sourceCode: String = TranslateLanguage.ENGLISH,
    val targetCode: String = TranslateLanguage.ARABIC,
    val inputText: String = "",
    val wordCount: Int = 0,
    val shortOutput: String = "",
    val slices: List<ChunkSlice> = emptyList(),
    val isTranslating: Boolean = false,
    val progressPercent: Int = 0,
    val missingPacks: Boolean = false,
    val isDownloadingPacks: Boolean = false,
    val showCellularConfirm: Boolean = false,
    val statusMessage: String? = null,
    val importedFileName: String? = null,
    // Contextual Gemini translation state
    val hasGeminiKey: Boolean = false,
    val isContextualResult: Boolean = false,
    val modelUsed: String = "",
    val idiomNotes: List<IdiomExplanationNote> = emptyList(),
    val glossarySummary: String = "",
    val usedLiteralFallback: Boolean = false,
    val literalFallbackReason: String? = null
)

class TranslationViewModel(
    private val translationManager: TranslationManager,
    private val apiKeyStore: SecureApiKeyStore? = null,
    private val fileTranslationManager: FileTranslationManager? = null,
    private val appContext: Context? = null,
    private val geminiTranslator: GeminiContextualTranslator = GeminiContextualTranslator()
) : ViewModel() {

    val languages: StateFlow<List<LanguagePackInfo>> = translationManager.languages

    private val _uiState = MutableStateFlow(TranslationUiState())
    val uiState: StateFlow<TranslationUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    init {
        viewModelScope.launch {
            translationManager.refreshDownloadedLanguages()
            refreshGeminiKeyStatus()
            checkCurrentPairStatus()
        }
    }

    fun refreshGeminiKeyStatus() {
        val hasKey = apiKeyStore?.hasGeminiApiKey() == true
        _uiState.value = _uiState.value.copy(hasGeminiKey = hasKey)
    }

    fun selectSource(code: String) {
        _uiState.value = _uiState.value.copy(sourceCode = code, statusMessage = null)
        viewModelScope.launch { checkCurrentPairStatus() }
    }

    fun selectTarget(code: String) {
        _uiState.value = _uiState.value.copy(targetCode = code, statusMessage = null)
        viewModelScope.launch { checkCurrentPairStatus() }
    }

    fun swapLanguages() {
        val current = _uiState.value
        _uiState.value = current.copy(
            sourceCode = current.targetCode,
            targetCode = current.sourceCode,
            shortOutput = "",
            slices = emptyList(),
            idiomNotes = emptyList(),
            glossarySummary = "",
            isContextualResult = false,
            usedLiteralFallback = false,
            literalFallbackReason = null,
            statusMessage = null
        )
        viewModelScope.launch { checkCurrentPairStatus() }
    }

    fun onInputTextChange(text: String) {
        _uiState.value = _uiState.value.copy(
            inputText = text,
            wordCount = GeminiContextualTranslator.countWords(text),
            importedFileName = null,
            statusMessage = null
        )
    }

    suspend fun checkCurrentPairStatus() {
        val st = _uiState.value
        val ok = translationManager.isPairDownloaded(st.sourceCode, st.targetCode)
        _uiState.value = _uiState.value.copy(missingPacks = !ok)
    }

    fun requestDownloadMissingPacks() {
        if (!translationManager.isOnline()) {
            _uiState.value = _uiState.value.copy(statusMessage = "لا يوجد اتصال بالإنترنت")
            return
        }
        if (translationManager.isOnCellularOnly()) {
            _uiState.value = _uiState.value.copy(showCellularConfirm = true)
        } else {
            performDownloadMissingPacks()
        }
    }

    fun confirmCellularDownload() {
        _uiState.value = _uiState.value.copy(showCellularConfirm = false)
        performDownloadMissingPacks()
    }

    fun dismissCellularDownload() {
        _uiState.value = _uiState.value.copy(showCellularConfirm = false)
    }

    private fun performDownloadMissingPacks() {
        val st = _uiState.value
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isDownloadingPacks = true, statusMessage = null)
            val result = translationManager.downloadPair(st.sourceCode, st.targetCode)
            _uiState.value = _uiState.value.copy(
                isDownloadingPacks = false,
                missingPacks = result.isFailure,
                statusMessage = if (result.isFailure) "تعذر تحميل حزمة اللغة حالياً" else null
            )
        }
    }

    /**
     * Translates up to 8,000 words:
     * - Uses Gemini free-tier contextual translation when online AND the user has saved their own API key.
     * - Falls back cleanly to offline ML Kit with a prominent literal-translation warning when offline or no key is set.
     */
    fun translateInputText() {
        val st = _uiState.value
        val text = st.inputText.trim()
        if (text.isBlank()) return

        val words = GeminiContextualTranslator.countWords(text)
        if (words > GeminiContextualTranslator.MAX_WORDS) {
            _uiState.value = _uiState.value.copy(
                wordCount = words,
                statusMessage = "Text exceeds ${GeminiContextualTranslator.MAX_WORDS} words ($words). Please shorten it."
            )
            return
        }

        val apiKey = apiKeyStore?.getGeminiApiKey()
        val online = translationManager.isOnline()
        val hasKey = !apiKey.isNullOrBlank()

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            if (online && hasKey) {
                val srcLabel = langLabel(st.sourceCode)
                val tgtLabel = langLabel(st.targetCode)
                _uiState.value = _uiState.value.copy(
                    isTranslating = true,
                    shortOutput = "",
                    slices = emptyList(),
                    idiomNotes = emptyList(),
                    glossarySummary = "",
                    isContextualResult = false,
                    usedLiteralFallback = false,
                    literalFallbackReason = null,
                    progressPercent = 5,
                    statusMessage = "Starting contextual translation…"
                )
                try {
                    val res = geminiTranslator.translateContextually(
                        text = text,
                        sourceLangLabel = srcLabel,
                        targetLangLabel = tgtLabel,
                        isTargetArabic = st.targetCode == TranslateLanguage.ARABIC,
                        apiKey = apiKey.orEmpty(),
                        onProgress = { pct, msg ->
                            val cur = _uiState.value
                            _uiState.value = cur.copy(
                                progressPercent = if (pct >= 0) pct else cur.progressPercent,
                                statusMessage = msg
                            )
                        }
                    )
                    res.onSuccess { ctx ->
                        _uiState.value = _uiState.value.copy(
                            isTranslating = false,
                            shortOutput = ctx.fullTranslation,
                            idiomNotes = ctx.idiomNotes,
                            glossarySummary = ctx.glossarySummary,
                            isContextualResult = true,
                            modelUsed = ctx.modelUsed,
                            progressPercent = 100,
                            usedLiteralFallback = false,
                            literalFallbackReason = null,
                            statusMessage = "Contextual translation ready (${ctx.wordCount} words)"
                        )
                    }.onFailure { err ->
                        // Fall back to ML Kit literal translation if offline pack is available
                        fallbackToMlKit(
                            text = text,
                            sourceCode = st.sourceCode,
                            targetCode = st.targetCode,
                            reason = "Gemini unavailable (${err.message?.take(80) ?: "error"}). Showing literal offline translation."
                        )
                    }
                } catch (_: CancellationException) {
                    _uiState.value = _uiState.value.copy(
                        isTranslating = false,
                        statusMessage = "تم إلغاء الترجمة"
                    )
                }
            } else {
                val reason = when {
                    !hasKey -> "No Gemini API key set in Settings — using literal ML Kit translation."
                    else -> "Offline — using literal ML Kit translation."
                }
                fallbackToMlKit(text, st.sourceCode, st.targetCode, reason)
            }
        }
    }

    private suspend fun fallbackToMlKit(
        text: String,
        sourceCode: String,
        targetCode: String,
        reason: String
    ) {
        if (!translationManager.isPairDownloaded(sourceCode, targetCode)) {
            _uiState.value = _uiState.value.copy(
                isTranslating = false,
                missingPacks = true,
                usedLiteralFallback = true,
                literalFallbackReason = reason,
                statusMessage = reason
            )
            return
        }
        if (text.length <= 500) {
            _uiState.value = _uiState.value.copy(
                isTranslating = true,
                slices = emptyList(),
                shortOutput = "",
                idiomNotes = emptyList(),
                glossarySummary = "",
                isContextualResult = false,
                usedLiteralFallback = true,
                literalFallbackReason = reason,
                progressPercent = 0,
                statusMessage = null
            )
            val res = translationManager.translateShortIfReady(text, sourceCode, targetCode)
            _uiState.value = _uiState.value.copy(
                isTranslating = false,
                shortOutput = res.getOrNull().orEmpty(),
                missingPacks = res.exceptionOrNull() is MissingLanguagePackException,
                usedLiteralFallback = true,
                literalFallbackReason = reason,
                statusMessage = if (res.isFailure && res.exceptionOrNull() !is MissingLanguagePackException) {
                    "تعذر إتمام الترجمة"
                } else null
            )
        } else {
            val sliceAccumulator = ArrayList<ChunkSlice>()
            _uiState.value = _uiState.value.copy(
                isTranslating = true,
                shortOutput = "",
                slices = emptyList(),
                idiomNotes = emptyList(),
                glossarySummary = "",
                isContextualResult = false,
                usedLiteralFallback = true,
                literalFallbackReason = reason,
                progressPercent = 0,
                statusMessage = null
            )
            try {
                val res = translationManager.streamTranslateText(
                    text = text,
                    sourceCode = sourceCode,
                    targetCode = targetCode,
                    onProgress = { done, total ->
                        val pct = if (total > 0) (done * 100 / total).coerceIn(0, 100) else 0
                        _uiState.value = _uiState.value.copy(progressPercent = pct)
                    },
                    onNewSliceWritten = { slice ->
                        sliceAccumulator.add(slice)
                        _uiState.value = _uiState.value.copy(slices = sliceAccumulator.toList())
                    }
                )
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    missingPacks = res.exceptionOrNull() is MissingLanguagePackException,
                    usedLiteralFallback = true,
                    literalFallbackReason = reason,
                    statusMessage = if (res.isFailure && res.exceptionOrNull() !is MissingLanguagePackException) {
                        "تعذر إتمام ترجمة النص"
                    } else null
                )
            } catch (_: CancellationException) {
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    statusMessage = "تم إلغاء الترجمة"
                )
            }
        }
    }

    /** Loads TXT, DOCX, or text-based PDF directly into the input box (up to 8,000 words) for contextual translation. */
    fun importDocumentForContextual(uri: Uri, fileName: String?, inputType: InputDocumentType) {
        val mgr = fileTranslationManager
        if (mgr == null && inputType == InputDocumentType.TXT) {
            translateImportedFile(uri, fileName)
            return
        }
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isTranslating = true,
                statusMessage = "Reading ${fileName ?: inputType.labelEn}…"
            )
            val res = if (mgr != null) {
                mgr.extractDocumentPlainText(uri, inputType)
            } else {
                Result.failure(IllegalStateException("File reader unavailable"))
            }
            res.onSuccess { extracted ->
                val count = GeminiContextualTranslator.countWords(extracted)
                val trimmed = if (count > GeminiContextualTranslator.MAX_WORDS) {
                    extracted.split(Regex("\\s+")).take(GeminiContextualTranslator.MAX_WORDS).joinToString(" ")
                } else {
                    extracted
                }
                val finalCount = GeminiContextualTranslator.countWords(trimmed)
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    inputText = trimmed,
                    wordCount = finalCount,
                    importedFileName = fileName,
                    statusMessage = if (count > GeminiContextualTranslator.MAX_WORDS) {
                        "Loaded first ${GeminiContextualTranslator.MAX_WORDS} words from $fileName."
                    } else {
                        "Loaded $finalCount words from ${fileName ?: "file"}."
                    }
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    statusMessage = err.message ?: "Could not read file."
                )
            }
        }
    }

    fun translateImportedFile(uri: Uri, fileName: String?) {
        val st = _uiState.value
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            if (!translationManager.isPairDownloaded(st.sourceCode, st.targetCode)) {
                _uiState.value = _uiState.value.copy(missingPacks = true)
                return@launch
            }
            val sliceAccumulator = ArrayList<ChunkSlice>()
            _uiState.value = _uiState.value.copy(
                isTranslating = true,
                shortOutput = "",
                slices = emptyList(),
                idiomNotes = emptyList(),
                glossarySummary = "",
                isContextualResult = false,
                usedLiteralFallback = true,
                literalFallbackReason = "File stream uses offline ML Kit literal translation.",
                progressPercent = 0,
                importedFileName = fileName,
                statusMessage = null
            )
            try {
                val res = translationManager.streamTranslateTxtUri(
                    uri = uri,
                    sourceCode = st.sourceCode,
                    targetCode = st.targetCode,
                    onProgress = { done, total ->
                        val pct = if (total > 0) (done * 100 / total).coerceIn(0, 100) else 0
                        _uiState.value = _uiState.value.copy(progressPercent = pct)
                    },
                    onNewSliceWritten = { slice ->
                        sliceAccumulator.add(slice)
                        _uiState.value = _uiState.value.copy(slices = sliceAccumulator.toList())
                    }
                )
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    statusMessage = if (res.isSuccess) "اكتملت ترجمة الملف" else "تعذر ترجمة الملف"
                )
            } catch (_: CancellationException) {
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    statusMessage = "تم إلغاء ترجمة الملف"
                )
            }
        }
    }

    fun cancelTranslation() {
        activeJob?.cancel()
        activeJob = null
        _uiState.value = _uiState.value.copy(isTranslating = false, statusMessage = "تم الإلغاء")
    }

    suspend fun loadSliceText(slice: ChunkSlice): String = translationManager.readSliceText(slice)

    suspend fun readAllTranslatedText(): String {
        val current = _uiState.value
        if (current.shortOutput.isNotBlank()) return current.shortOutput
        if (current.slices.isEmpty()) return ""
        return buildString {
            for (slice in current.slices) {
                val txt = translationManager.readSliceText(slice)
                if (txt.isNotBlank()) {
                    if (isNotEmpty()) append('\n')
                    append(txt.trimEnd())
                }
            }
        }
    }

    fun exportToTxtUri(uri: Uri) {
        val current = _uiState.value
        val ctx = appContext
        viewModelScope.launch {
            if (current.shortOutput.isNotBlank() && ctx != null) {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val content = buildString {
                            append(current.shortOutput)
                            if (current.idiomNotes.isNotEmpty()) {
                                append("\n\n--- Idioms & Proverbs Explained ---\n")
                                current.idiomNotes.forEach { n ->
                                    append("• ${n.phrase} → ${n.equivalent}\n")
                                    if (n.explanation.isNotBlank()) append("  ${n.explanation}\n")
                                }
                            }
                        }
                        ctx.contentResolver.openOutputStream(uri, "w")?.use { os ->
                            OutputStreamWriter(os, Charsets.UTF_8).use { w -> w.write(content) }
                        } ?: throw IllegalStateException("Could not open destination file")
                    }
                }
                _uiState.value = _uiState.value.copy(
                    statusMessage = if (res.isSuccess) "تم تصدير الترجمة بنجاح" else "تعذر حفظ الملف"
                )
            } else {
                val res = translationManager.exportStreamedTranslationToUri(uri)
                _uiState.value = _uiState.value.copy(
                    statusMessage = if (res.isSuccess) "تم تصدير الترجمة بنجاح" else "تعذر حفظ الملف"
                )
            }
        }
    }

    private fun langLabel(code: String): String = when (code) {
        TranslateLanguage.ARABIC -> "Arabic"
        TranslateLanguage.ENGLISH -> "English"
        TranslateLanguage.FRENCH -> "French"
        TranslateLanguage.SPANISH -> "Spanish"
        TranslateLanguage.GERMAN -> "German"
        TranslateLanguage.ITALIAN -> "Italian"
        TranslateLanguage.TURKISH -> "Turkish"
        else -> code.uppercase()
    }

    class Factory(
        private val translationManager: TranslationManager,
        private val apiKeyStore: SecureApiKeyStore? = null,
        private val fileTranslationManager: FileTranslationManager? = null,
        private val appContext: Context? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TranslationViewModel(
                translationManager = translationManager,
                apiKeyStore = apiKeyStore,
                fileTranslationManager = fileTranslationManager,
                appContext = appContext
            ) as T
        }
    }
}
