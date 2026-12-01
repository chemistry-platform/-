package com.example.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AudioPlayerManager
import com.example.domain.model.GrammarLesson
import com.example.ui.components.SectionHeaderWithArabic
import com.example.ui.components.SentenceSpeakerButton
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors

@Composable
fun GrammarLessonScreen(
    lesson: GrammarLesson,
    audioManager: AudioPlayerManager,
    questionCount: Int,
    onBack: () -> Unit,
    onOpenQuestions: () -> Unit,
    onOpenWord: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val playingKey by audioManager.playingKey.collectAsStateWithLifecycle()
    var displayMode by remember { mutableIntStateOf(2) } // 0 = English, 1 = Arabic, 2 = Both

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("grammar_lesson_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.onBackground
                    )
                }
                TabRow(
                    selectedTabIndex = displayMode,
                    containerColor = colors.surface,
                    contentColor = colors.primary,
                    modifier = Modifier.weight(1f)
                ) {
                    Tab(
                        selected = displayMode == 0,
                        onClick = { displayMode = 0 },
                        text = { Text("EN") },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("tab_mode_en")
                    )
                    Tab(
                        selected = displayMode == 1,
                        onClick = { displayMode = 1 },
                        text = { Text("AR") },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("tab_mode_ar")
                    )
                    Tab(
                        selected = displayMode == 2,
                        onClick = { displayMode = 2 },
                        text = { Text("Both") },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("tab_mode_both")
                    )
                }
                FilledTonalButton(
                    onClick = onOpenQuestions,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("grammar_open_quiz"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (questionCount > 0) "Quiz ($questionCount)" else "Quiz",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("grammar_lesson_content"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Title Header + Metadata Badges
                item(key = "lesson_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = colors.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = lesson.level,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Surface(color = colors.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = lesson.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.secondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (lesson.curriculum != "General") {
                                Surface(color = colors.tertiaryContainer, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = lesson.curriculum,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        if (displayMode != 1) {
                            Text(
                                text = lesson.titleEn,
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.onBackground
                            )
                        }
                        if (displayMode != 0) {
                            Text(
                                text = lesson.titleAr,
                                style = ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                                color = semantic.arabicText
                            )
                        }
                    }
                }

                // Overview
                item(key = "lesson_overview") {
                    GrammarSectionCard(titleEn = "Overview", titleAr = "نظرة عامة") {
                        if (displayMode != 1) {
                            Text(text = lesson.overviewEn, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                        }
                        if (displayMode == 2) Spacer(modifier = Modifier.height(4.dp))
                        if (displayMode != 0) {
                            Text(
                                text = lesson.overviewAr,
                                style = ArabicBodyStyle,
                                color = semantic.arabicText
                            )
                        }
                    }
                }

                // Form / Formula (Purple formula accent, Arabic text stays ARABIC_BLUE)
                item(key = "lesson_form") {
                    GrammarSectionCard(
                        titleEn = "Form",
                        titleAr = "الصيغة والقاعدة",
                        accentBorderColor = semantic.formulaPurple.copy(alpha = 0.65f),
                        titleAccentColor = semantic.formulaPurple
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = semantic.formulaPurpleContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, semantic.formulaPurple.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (displayMode != 1) {
                                    Text(
                                        text = lesson.formEn,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = semantic.formulaPurple
                                    )
                                }
                                if (displayMode != 0) {
                                    Text(
                                        text = lesson.formAr,
                                        style = ArabicBodyStyle,
                                        color = semantic.arabicText
                                    )
                                }
                            }
                        }
                    }
                }

                // Rules & Uses
                if (lesson.rules.isNotEmpty()) {
                    item(key = "lesson_rules") {
                        GrammarSectionCard(titleEn = "Rules and Uses", titleAr = "القواعد والاستخدامات") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                lesson.rules.forEach { rule ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                        Text(
                                            text = "${rule.number}.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = semantic.tipTeal,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (displayMode != 1) {
                                                Text(text = rule.descriptionEn, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                                            }
                                            if (displayMode != 0) {
                                                Text(
                                                    text = rule.descriptionAr,
                                                    style = ArabicBodyStyle,
                                                    color = semantic.arabicText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Examples (Correct = green checkmark/border, Wrong = red X/border, Arabic text = ARABIC_BLUE)
                if (lesson.examples.isNotEmpty()) {
                    item(key = "lesson_examples") {
                        GrammarSectionCard(titleEn = "Examples", titleAr = "أمثلة توضيحية") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                lesson.examples.forEachIndexed { idx, ex ->
                                    val exKey = "g_ex_${lesson.id}_$idx"
                                    val statusColor = if (ex.isCorrect) semantic.correctGreen else semantic.wrongRed
                                    val containerBg = if (ex.isCorrect) {
                                        semantic.correctGreenContainer.copy(alpha = 0.55f)
                                    } else {
                                        semantic.wrongRedContainer.copy(alpha = 0.55f)
                                    }
                                    Surface(
                                        color = containerBg,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = if (ex.isCorrect) Icons.Rounded.Check else Icons.Rounded.Close,
                                                    contentDescription = if (ex.isCorrect) "Correct example" else "Incorrect example",
                                                    tint = statusColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                if (displayMode != 1) {
                                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                        Text(
                                                            text = ex.sentenceEn,
                                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                                            color = colors.onSurface,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                } else {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                                SentenceSpeakerButton(
                                                    isPlaying = playingKey == exKey,
                                                    onClick = {
                                                        if (playingKey == exKey) {
                                                            audioManager.stopPlayback()
                                                        } else {
                                                            audioManager.playSentenceAudio(
                                                                sentence = ex.sentenceEn,
                                                                audioUrl = ex.audioUrl,
                                                                key = exKey
                                                            )
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("grammar_ex_speak_$idx")
                                                )
                                            }
                                            if (displayMode != 0) {
                                                Text(
                                                    text = ex.sentenceAr,
                                                    style = ArabicBodyStyle,
                                                    color = semantic.arabicText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Comparison Notes (Teal accent)
                if (lesson.comparisonNotesEn.isNotBlank() || lesson.comparisonNotesAr.isNotBlank()) {
                    item(key = "lesson_comparison") {
                        GrammarSectionCard(
                            titleEn = "Comparison & Nuances",
                            titleAr = "فروق ومقارنات دقيقة",
                            accentBorderColor = semantic.tipTeal.copy(alpha = 0.55f),
                            titleAccentColor = semantic.tipTeal
                        ) {
                            if (displayMode != 1 && lesson.comparisonNotesEn.isNotBlank()) {
                                Text(text = lesson.comparisonNotesEn, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                            }
                            if (displayMode != 0 && lesson.comparisonNotesAr.isNotBlank()) {
                                Text(
                                    text = lesson.comparisonNotesAr,
                                    style = ArabicBodyStyle,
                                    color = semantic.arabicText
                                )
                            }
                        }
                    }
                }

                // Common Mistakes (WrongRed accent, Arabic text stays ARABIC_BLUE)
                if (lesson.commonMistakesEn.isNotEmpty() || lesson.commonMistakesAr.isNotEmpty()) {
                    item(key = "lesson_mistakes") {
                        GrammarSectionCard(
                            titleEn = "Common Mistakes",
                            titleAr = "أخطاء شائعة",
                            accentBorderColor = semantic.wrongRed.copy(alpha = 0.55f),
                            titleAccentColor = semantic.wrongRed
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val count = maxOf(lesson.commonMistakesEn.size, lesson.commonMistakesAr.size)
                                for (i in 0 until count) {
                                    val en = lesson.commonMistakesEn.getOrNull(i).orEmpty()
                                    val ar = lesson.commonMistakesAr.getOrNull(i).orEmpty()
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Common mistake",
                                            tint = semantic.wrongRed,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (displayMode != 1 && en.isNotBlank()) {
                                                Text(text = en, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                                            }
                                            if (displayMode != 0 && ar.isNotBlank()) {
                                                Text(
                                                    text = ar,
                                                    style = ArabicBodyStyle,
                                                    color = semantic.arabicText
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Watch Out (LIGHT_YELLOW caution highlight accent, Arabic text stays ARABIC_BLUE)
                if (lesson.watchOutEn.isNotBlank() || lesson.watchOutAr.isNotBlank()) {
                    item(key = "lesson_watch_out") {
                        GrammarSectionCard(
                            titleEn = "Watch Out",
                            titleAr = "انتبه جيداً",
                            accentBorderColor = semantic.cautionHighlight.copy(alpha = 0.7f),
                            titleAccentColor = semantic.cautionHighlight
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = "Caution",
                                    tint = semantic.cautionHighlight,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(20.dp)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (displayMode != 1 && lesson.watchOutEn.isNotBlank()) {
                                        Text(
                                            text = lesson.watchOutEn,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.onSurface
                                        )
                                    }
                                    if (displayMode != 0 && lesson.watchOutAr.isNotBlank()) {
                                        Text(
                                            text = lesson.watchOutAr,
                                            style = ArabicBodyStyle,
                                            color = semantic.arabicText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Arabic vs English (Teal accent)
                if (lesson.arabicVsEnglishEn.isNotBlank() || lesson.arabicVsEnglishAr.isNotBlank()) {
                    item(key = "lesson_ar_vs_en") {
                        GrammarSectionCard(
                            titleEn = "Arabic vs English",
                            titleAr = "المقارنة بين العربية والإنجليزية",
                            accentBorderColor = semantic.tipTeal.copy(alpha = 0.55f),
                            titleAccentColor = semantic.tipTeal
                        ) {
                            if (displayMode != 1 && lesson.arabicVsEnglishEn.isNotBlank()) {
                                Text(text = lesson.arabicVsEnglishEn, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                            }
                            if (displayMode != 0 && lesson.arabicVsEnglishAr.isNotBlank()) {
                                Text(
                                    text = lesson.arabicVsEnglishAr,
                                    style = ArabicBodyStyle,
                                    color = semantic.arabicText
                                )
                            }
                        }
                    }
                }

                // Word / Verb Lists inside lesson
                if (lesson.wordList.isNotEmpty()) {
                    item(key = "lesson_word_list") {
                        GrammarSectionCard(titleEn = "Common Words & Patterns", titleAr = "الكلمات والأنماط الأكثر شيوعاً") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                lesson.wordList.forEach { wp ->
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onOpenWord(wp.wordEn) }
                                            .testTag("grammar_word_${wp.wordEn}"),
                                        color = colors.surface,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, semantic.divider)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = wp.wordEn,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = colors.secondary
                                                )
                                                Text(
                                                    text = wp.wordAr,
                                                    style = ArabicSublineStyle,
                                                    color = semantic.arabicText
                                                )
                                            }
                                            if (displayMode != 1 && wp.patternEn.isNotBlank()) {
                                                Text(text = wp.patternEn, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                            }
                                            if (displayMode != 0 && wp.patternAr.isNotBlank()) {
                                                Text(
                                                    text = wp.patternAr,
                                                    style = ArabicBodyStyle,
                                                    color = semantic.arabicText
                                                )
                                            }
                                            if (displayMode != 1 && wp.exampleEn.isNotBlank()) {
                                                Text(text = wp.exampleEn, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                                            }
                                            if (displayMode != 0 && wp.exampleAr.isNotBlank()) {
                                                Text(
                                                    text = wp.exampleAr,
                                                    style = ArabicBodyStyle,
                                                    color = semantic.arabicText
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
    }
}

@Composable
internal fun GrammarSectionCard(
    titleEn: String,
    titleAr: String,
    accentBorderColor: Color? = null,
    titleAccentColor: Color? = null,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accentBorderColor ?: semantic.divider)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeaderWithArabic(
                englishTitle = titleEn,
                arabicSublineOverride = titleAr,
                titleColor = titleAccentColor ?: colors.onSurface
            )
            HorizontalDivider(color = semantic.divider, thickness = 1.dp)
            content()
        }
    }
}
