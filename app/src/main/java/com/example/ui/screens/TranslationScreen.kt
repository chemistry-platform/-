package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.AppLanguage
import com.example.core.ArabicDiacritizer
import com.example.core.ArabicTextUtils
import com.example.core.AudioPlayerManager
import com.example.core.ChunkSlice
import com.example.core.LanguagePackInfo
import com.example.core.LocalAppLanguage
import com.example.core.LocalizedLabels
import com.example.core.tr
import com.example.ui.components.AppIcons
import com.example.ui.components.AudioSpeedSelector
import com.example.ui.components.HighlightableSentencesText
import com.example.ui.components.LongTextAudioBar
import com.example.ui.components.PerSentenceAudioList
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveInputTextStyle
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.theme.adaptiveTextStyle
import com.example.ui.theme.containsArabicScript
import com.example.ui.viewmodel.TranslationViewModel
import kotlinx.coroutines.launch

@Composable
fun TranslationScreen(
    viewModel: TranslationViewModel,
    audioManager: AudioPlayerManager,
    onBack: () -> Unit,
    onOpenLanguages: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val lang = LocalAppLanguage.current
    val isAr = lang == AppLanguage.ARABIC
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val languages by viewModel.languages.collectAsStateWithLifecycle()
    val playingKey by audioManager.playingKey.collectAsStateWithLifecycle()
    val ttsProgress by audioManager.ttsProgress.collectAsStateWithLifecycle()
    val readerState by audioManager.readerState.collectAsStateWithLifecycle()
    val audioSpeed by audioManager.audioSpeed.collectAsStateWithLifecycle()

    var selectingSource by remember { mutableStateOf(false) }
    var selectingTarget by remember { mutableStateOf(false) }

    val openTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveFileName(context, uri)
            viewModel.importDocumentForContextual(uri, fileName, com.example.core.InputDocumentType.TXT)
        }
    }

    val openDocxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveFileName(context, uri)
            viewModel.importDocumentForContextual(uri, fileName, com.example.core.InputDocumentType.DOCX)
        }
    }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveFileName(context, uri)
            viewModel.importDocumentForContextual(uri, fileName, com.example.core.InputDocumentType.PDF)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshGeminiKeyStatus()
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportToTxtUri(uri)
        }
    }

    val sourceInfo = languages.firstOrNull { it.code == state.sourceCode }
    val targetInfo = languages.firstOrNull { it.code == state.targetCode }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("translation_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = colors.onBackground
                        )
                    }
                    Text(
                        text = tr("Translation", "الترجمة"),
                        style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.headlineMedium,
                        color = if (isAr) semantic.arabicText else colors.onBackground
                    )
                }

                TextButton(
                    onClick = onOpenLanguages,
                    modifier = Modifier.testTag("open_languages_from_translation")
                ) {
                    Icon(
                        imageVector = AppIcons.Language,
                        contentDescription = null,
                        tint = colors.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        tr("Languages", "اللغات"),
                        style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge,
                        color = if (isAr) semantic.arabicText else colors.secondary
                    )
                }
            }

            // Language selector card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                color = colors.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LanguageChipSelector(
                        label = sourceInfo?.let { LocalizedLabels.languageDisplayName(it, lang) } ?: state.sourceCode,
                        onClick = { selectingSource = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("source_language_selector")
                    )

                    IconButton(
                        onClick = { viewModel.swapLanguages() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("translation_swap_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.SwapHoriz,
                            contentDescription = stringResource(R.string.cd_swap_languages),
                            tint = colors.secondary
                        )
                    }

                    LanguageChipSelector(
                        label = targetInfo?.let { LocalizedLabels.languageDisplayName(it, lang) } ?: state.targetCode,
                        onClick = { selectingTarget = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("target_language_selector")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Missing language pack banner
            if (state.missingPacks) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    color = colors.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.error)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("Language pack not downloaded", "حزمة اللغة غير محمّلة"),
                            style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodySmall,
                            color = if (isAr) semantic.arabicText else colors.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { viewModel.requestDownloadMissingPacks() },
                            enabled = !state.isDownloadingPacks,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            modifier = Modifier.testTag("download_missing_pair_button")
                        ) {
                            if (state.isDownloadingPacks) {
                                CircularProgressIndicator(
                                    color = colors.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text(
                                    tr("Download", "تحميل"),
                                    style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = state.inputText,
                        onValueChange = { viewModel.onInputTextChange(it) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 220.dp)
                            .testTag("translation_input_field"),
                        placeholder = {
                            Text(
                                text = tr("Enter text to translate or import a long .txt file...", "أدخل نصاً للترجمة أو استورد ملف .txt طويل..."),
                                style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (state.inputText.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.onInputTextChange("") },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = tr("Clear", "مسح"),
                                        tint = colors.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        textStyle = adaptiveInputTextStyle(
                            text = state.inputText,
                            color = colors.onSurface,
                            englishStyle = MaterialTheme.typography.bodyLarge,
                            arabicStyle = ArabicBodyStyle
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = colors.surface,
                            unfocusedContainerColor = colors.surface,
                            focusedBorderColor = colors.secondary,
                            unfocusedBorderColor = colors.outline,
                            cursorColor = colors.secondary
                        ),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                // Action Row: Translate + Import .txt
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (state.isTranslating) {
                            Button(
                                onClick = { viewModel.cancelTranslation() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.error,
                                    contentColor = colors.onError
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("cancel_translation_button")
                            ) {
                                Text(
                                    tr("Cancel (${state.progressPercent}%)", "إلغاء الترجمة (${state.progressPercent}%)"),
                                    style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                                )
                            }
                        } else {
                            Button(
                                onClick = { viewModel.translateInputText() },
                                enabled = state.inputText.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("translate_action_button")
                            ) {
                                Text(
                                    tr("Translate", "ترجمة"),
                                    style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { openTxtLauncher.launch(arrayOf("text/plain")) },
                            enabled = !state.isTranslating,
                            border = BorderStroke(1.dp, colors.outline),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("import_txt_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.UploadFile,
                                contentDescription = null,
                                tint = colors.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                tr("TXT", "TXT"),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurface
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                openDocxLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "application/octet-stream"
                                    )
                                )
                            },
                            enabled = !state.isTranslating,
                            border = BorderStroke(1.dp, colors.outline),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("import_docx_contextual_button")
                        ) {
                            Text(tr("Import DOCX", "DOCX"), style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                        }
                        OutlinedButton(
                            onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                            enabled = !state.isTranslating,
                            border = BorderStroke(1.dp, colors.outline),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("import_pdf_contextual_button")
                        ) {
                            Text(tr("Import PDF", "PDF"), style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "${state.wordCount} / 8,000",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.wordCount > 8000) colors.error else colors.onSurfaceVariant,
                            modifier = Modifier.testTag("contextual_word_count")
                        )
                    }
                    if (!state.hasGeminiKey) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = tr(
                                "Tip: Add your own Gemini API key in Settings for contextual idiom translation (otherwise offline literal ML Kit is used).",
                                "ملاحظة: أضف مفتاح Gemini الخاص بك في الإعدادات للترجمة السياقية والأمثال (وإلا تُستخدم الترجمة الحرفية عبر ML Kit)."
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                if (state.inputText.isNotBlank()) {
                    item(key = "input_audio_controls") {
                        val isEnglishInput = !ArabicTextUtils.containsArabicLetters(state.inputText)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                LongTextAudioBar(
                                    title = tr("Read input text", "قراءة النص المدخل"),
                                    isPlaying = playingKey == "tr_input_text",
                                    ttsProgress = ttsProgress,
                                    onPlayClick = {
                                        audioManager.startLongReading(
                                            key = "tr_input_text",
                                            text = state.inputText
                                        )
                                    },
                                    onStopClick = { audioManager.stopPlayback() },
                                    playTag = "tr_input_audio_play",
                                    stopTag = "tr_input_audio_stop",
                                    readerState = readerState,
                                    onPauseClick = { audioManager.pauseLongReading() },
                                    onResumeClick = { audioManager.resumeLongReading() },
                                    onSkipPreviousClick = { audioManager.skipPrevious() },
                                    onSkipNextClick = { audioManager.skipNext() },
                                    onSelectAccent = { audioManager.switchReaderAccent(it) },
                                    isEnglishContent = isEnglishInput
                                )
                            }
                            AudioSpeedSelector(
                                currentSpeed = audioSpeed,
                                onSelectSpeed = { audioManager.setAudioSpeed(it) }
                            )
                        }
                    }
                }

                if (state.isTranslating && (state.progressPercent > 0 || state.importedFileName != null)) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { state.progressPercent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.secondary,
                                trackColor = colors.outline
                            )
                            Text(
                                text = tr("Translating: ${state.progressPercent}%", "جاري الترجمة: ${state.progressPercent}%"),
                                style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.labelMedium,
                                color = if (isAr) semantic.arabicText else colors.onSurfaceVariant
                            )
                        }
                    }
                }

                if (!state.statusMessage.isNullOrBlank()) {
                    val statusMsg = state.statusMessage.orEmpty()
                    item {
                        Text(
                            text = statusMsg,
                            style = adaptiveTextStyle(statusMsg, MaterialTheme.typography.bodySmall, ArabicBodyStyle),
                            color = if (containsArabicScript(statusMsg)) semantic.arabicText else colors.secondary
                        )
                    }
                }

                // Literal translation fallback warning banner
                if (state.usedLiteralFallback && (state.shortOutput.isNotBlank() || state.slices.isNotEmpty())) {
                    item(key = "literal_fallback_warning") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("literal_fallback_warning_banner"),
                            color = colors.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.error)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = tr("Literal Translation (ML Kit Fallback)", "تحذير: ترجمة حرفية (ML Kit)"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onErrorContainer
                                )
                                Text(
                                    text = state.literalFallbackReason ?: tr(
                                        "Without internet or a Gemini API key in Settings, idioms and proverbs are translated literally.",
                                        "بدون إنترنت أو مفتاح Gemini في الإعدادات، تُترجم الأمثال والتعبيرات حرفياً."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onErrorContainer
                                )
                            }
                        }
                    }
                }

                // Short output card
                if (state.shortOutput.isNotBlank()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = tr("Translation", "الترجمة"),
                                        style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.labelMedium,
                                        color = if (isAr) semantic.arabicText else colors.secondary
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AudioSpeedSelector(
                                            currentSpeed = audioSpeed,
                                            onSelectSpeed = { audioManager.setAudioSpeed(it) }
                                        )
                                        IconButton(
                                            onClick = { clipboard.setText(AnnotatedString(state.shortOutput)) },
                                            modifier = Modifier.size(48.dp).testTag("copy_translation_button")
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.ContentCopy,
                                                contentDescription = tr("Copy", "نسخ"),
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { exportTxtLauncher.launch("contextual_translation.txt") },
                                            modifier = Modifier.size(48.dp).testTag("save_translation_button")
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.SaveAlt,
                                                contentDescription = tr("Save .txt", "حفظ .txt"),
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                val isOutputArabic = ArabicTextUtils.containsArabicLetters(state.shortOutput)
                                val displayShortOut = remember(state.shortOutput, isOutputArabic) {
                                    if (isOutputArabic) ArabicDiacritizer.diacritizeSelective(state.shortOutput) else state.shortOutput
                                }
                                val isOutputReading = playingKey == "tr_short_output" && readerState.isActive
                                HighlightableSentencesText(
                                    text = displayShortOut,
                                    isArabic = isOutputArabic,
                                    isActiveReader = isOutputReading,
                                    activeSentenceIndex = readerState.currentIndex,
                                    style = if (isOutputArabic) ArabicBodyStyle else MaterialTheme.typography.bodyLarge,
                                    color = if (isOutputArabic) semantic.arabicText else colors.onSurface,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                LongTextAudioBar(
                                    title = tr("Listen to translation", "استماع للترجمة"),
                                    isPlaying = playingKey == "tr_short_output",
                                    ttsProgress = ttsProgress,
                                    onPlayClick = {
                                        audioManager.startLongReading(
                                            key = "tr_short_output",
                                            text = state.shortOutput
                                        )
                                    },
                                    onStopClick = { audioManager.stopPlayback() },
                                    playTag = "tr_short_audio_play",
                                    stopTag = "tr_short_audio_stop",
                                    readerState = readerState,
                                    onPauseClick = { audioManager.pauseLongReading() },
                                    onResumeClick = { audioManager.resumeLongReading() },
                                    onSkipPreviousClick = { audioManager.skipPrevious() },
                                    onSkipNextClick = { audioManager.skipNext() },
                                    onSelectAccent = { audioManager.switchReaderAccent(it) },
                                    isEnglishContent = !isOutputArabic
                                )
                                PerSentenceAudioList(
                                    text = state.shortOutput,
                                    keyPrefix = "tr_short_out",
                                    playingKey = playingKey,
                                    onSpeakSentence = { sent, key, accent ->
                                        audioManager.playSentenceAudio(sent, null, key, accent)
                                    },
                                    onStopAudio = { audioManager.stopPlayback() }
                                )
                            }
                        }
                    }
                }

                // Idioms & Proverbs Explained (contextual Gemini translation)
                if (state.idiomNotes.isNotEmpty()) {
                    item(key = "contextual_idiom_notes") {
                        var idiomsExpanded by remember(state.idiomNotes) { mutableStateOf(true) }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contextual_idiom_notes_card"),
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.outline)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clickable { idiomsExpanded = !idiomsExpanded }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = tr(
                                            "Idioms & Proverbs Explained (${state.idiomNotes.size})",
                                            "شرح التعبيرات والأمثال (${state.idiomNotes.size})"
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary
                                    )
                                    Text(
                                        text = if (idiomsExpanded) tr("Hide", "إخفاء") else tr("Show", "عرض"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.secondary
                                    )
                                }
                                if (idiomsExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        state.idiomNotes.forEach { note ->
                                            Surface(
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp),
                                                color = colors.surfaceVariant
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = note.phrase,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.onSurface
                                                    )
                                                    if (note.equivalent.isNotBlank()) {
                                                        Text(
                                                            text = "→ ${note.equivalent}",
                                                            style = adaptiveTextStyle(
                                                                note.equivalent,
                                                                MaterialTheme.typography.bodySmall,
                                                                ArabicBodyStyle
                                                            ),
                                                            color = semantic.arabicText
                                                        )
                                                    }
                                                    if (note.explanation.isNotBlank()) {
                                                        Text(
                                                            text = note.explanation,
                                                            style = adaptiveTextStyle(
                                                                note.explanation,
                                                                MaterialTheme.typography.bodySmall,
                                                                ArabicSublineStyle
                                                            ),
                                                            color = colors.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Streamed chunk output header + Long Text Audio + Export .txt (BUG 7)
                if (state.slices.isNotEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = tr(
                                            "Streamed Translation (${state.slices.size} parts)",
                                            "الترجمة المتدفقة (${state.slices.size} مقاطع)"
                                        ),
                                        style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.headlineSmall,
                                        color = if (isAr) semantic.arabicText else colors.onBackground,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = { exportTxtLauncher.launch("translated_output.txt") },
                                        border = BorderStroke(1.dp, colors.outline),
                                        modifier = Modifier.testTag("export_txt_button")
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.SaveAlt,
                                            contentDescription = null,
                                            tint = colors.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            tr("Export .txt", "تصدير .txt"),
                                            style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge,
                                            color = colors.onSurface
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        LongTextAudioBar(
                                            title = tr("Read all translated text", "قراءة كل النص المترجم"),
                                            isPlaying = playingKey == "tr_streamed_out",
                                            ttsProgress = ttsProgress,
                                            onPlayClick = {
                                                coroutineScope.launch {
                                                    val fullText = viewModel.readAllTranslatedText()
                                                    if (fullText.isNotBlank()) {
                                                        audioManager.startLongReading(
                                                            key = "tr_streamed_out",
                                                            text = fullText
                                                        )
                                                    }
                                                }
                                            },
                                            onStopClick = { audioManager.stopPlayback() },
                                            playTag = "tr_streamed_audio_play",
                                            stopTag = "tr_streamed_audio_stop",
                                            readerState = readerState,
                                            onPauseClick = { audioManager.pauseLongReading() },
                                            onResumeClick = { audioManager.resumeLongReading() },
                                            onSkipPreviousClick = { audioManager.skipPrevious() },
                                            onSkipNextClick = { audioManager.skipNext() },
                                            onSelectAccent = { audioManager.switchReaderAccent(it) },
                                            isEnglishContent = state.targetCode.equals("en", ignoreCase = true)
                                        )
                                    }
                                    AudioSpeedSelector(
                                        currentSpeed = audioSpeed,
                                        onSelectSpeed = { audioManager.setAudioSpeed(it) }
                                    )
                                }
                            }
                        }
                    }

                    items(
                        items = state.slices,
                        key = { it.index }
                    ) { slice ->
                        StreamedSliceRow(
                            slice = slice,
                            loadText = { viewModel.loadSliceText(slice) }
                        )
                    }
                }
            }
        }
    }

    if (selectingSource) {
        LanguagePickerDialog(
            title = tr("Select Source Language", "اختر لغة المصدر"),
            languages = languages,
            selectedCode = state.sourceCode,
            onSelect = {
                viewModel.selectSource(it)
                selectingSource = false
            },
            onDismiss = { selectingSource = false }
        )
    }

    if (selectingTarget) {
        LanguagePickerDialog(
            title = tr("Select Target Language", "اختر لغة الهدف"),
            languages = languages,
            selectedCode = state.targetCode,
            onSelect = {
                viewModel.selectTarget(it)
                selectingTarget = false
            },
            onDismiss = { selectingTarget = false }
        )
    }

    if (state.showCellularConfirm) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissCellularDownload() },
            containerColor = colors.surface,
            title = {
                Text(
                    tr("Download over mobile data?", "التحميل عبر بيانات الهاتف؟"),
                    style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.headlineSmall,
                    color = if (isAr) semantic.arabicText else colors.onSurface
                )
            },
            text = {
                Text(
                    tr(
                        "You are currently using mobile data. Continue downloading translation packs?",
                        "أنت تستخدم بيانات الهاتف المحمول حالياً. هل تريد المتابعة لتحميل حزم الترجمة؟"
                    ),
                    style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodyMedium,
                    color = if (isAr) semantic.arabicText else colors.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmCellularDownload() }) {
                    Text(
                        tr("Continue", "متابعة"),
                        style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCellularDownload() }) {
                    Text(
                        tr("Cancel", "إلغاء"),
                        style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                    )
                }
            }
        )
    }
}

@Composable
private fun StreamedSliceRow(
    slice: ChunkSlice,
    loadText: suspend () -> String
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    var text by remember(slice.index) { mutableStateOf("") }

    LaunchedEffect(slice.index, slice.byteLength) {
        text = loadText()
    }

    val sliceIsAr = containsArabicScript(text)
    val displaySlice = remember(text, sliceIsAr) {
        val trimmed = text.trimEnd()
        if (sliceIsAr) ArabicDiacritizer.diacritizeSelective(trimmed) else trimmed
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.outline)
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides if (sliceIsAr) LayoutDirection.Rtl else LayoutDirection.Ltr
        ) {
            Text(
                text = displaySlice,
                style = if (sliceIsAr) ArabicBodyStyle else MaterialTheme.typography.bodyMedium,
                color = if (sliceIsAr) semantic.arabicText else colors.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun LanguageChipSelector(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val labelIsAr = containsArabicScript(label)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            style = if (labelIsAr) ArabicSublineStyle else MaterialTheme.typography.labelLarge,
            color = if (labelIsAr) semantic.arabicText else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun LanguagePickerDialog(
    title: String,
    languages: List<LanguagePackInfo>,
    selectedCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val lang = LocalAppLanguage.current
    val isAr = lang == AppLanguage.ARABIC
    var filter by remember { mutableStateOf("") }
    val filtered = remember(languages, filter, lang) {
        val q = filter.trim()
        if (q.isEmpty()) languages
        else languages.filter {
            LocalizedLabels.languageDisplayName(it, lang).contains(q, ignoreCase = true) ||
                it.arabicName.contains(q, ignoreCase = true) ||
                it.nativeName.contains(q, ignoreCase = true) ||
                it.code.contains(q, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                title,
                style = adaptiveTextStyle(title, MaterialTheme.typography.headlineSmall, ArabicSublineStyle),
                color = if (containsArabicScript(title)) semantic.arabicText else colors.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = {
                        Text(
                            tr("Search for a language...", "ابحث عن لغة..."),
                            style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodyMedium
                        )
                    },
                    textStyle = adaptiveInputTextStyle(
                        text = filter,
                        color = colors.onSurface,
                        englishStyle = MaterialTheme.typography.bodyMedium,
                        arabicStyle = ArabicBodyStyle
                    ),
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    items(filtered, key = { it.code }) { item ->
                        val isSelected = item.code == selectedCode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(item.code) }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val dispName = LocalizedLabels.languageDisplayName(item, lang)
                                Text(
                                    text = dispName,
                                    style = adaptiveTextStyle(dispName, MaterialTheme.typography.bodyMedium, ArabicSublineStyle),
                                    color = when {
                                        isSelected -> colors.primary
                                        containsArabicScript(dispName) -> semantic.arabicText
                                        else -> colors.onSurface
                                    }
                                )
                                Text(
                                    text = item.nativeName,
                                    style = adaptiveTextStyle(item.nativeName, MaterialTheme.typography.bodySmall, ArabicSublineStyle),
                                    color = if (containsArabicScript(item.nativeName)) semantic.arabicText else colors.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (item.isDownloaded) {
                                    tr(lang, "Downloaded", "محمّلة")
                                } else {
                                    tr(lang, "Not downloaded", "غير محمّلة")
                                },
                                style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.labelSmall,
                                color = when {
                                    isAr -> semantic.arabicText
                                    item.isDownloaded -> colors.secondary
                                    else -> colors.onSurfaceVariant
                                }
                            )
                        }
                        HorizontalDivider(color = colors.outline)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    tr("Close", "إغلاق"),
                    style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                )
            }
        }
    )
}

private fun resolveFileName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
}
