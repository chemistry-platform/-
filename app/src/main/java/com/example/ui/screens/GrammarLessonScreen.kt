package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.example.ui.components.CollapsingHeaderContainer
import com.example.ui.components.SectionHeaderWithArabic
import com.example.ui.components.SentenceSpeakerButton
import com.example.ui.components.rememberEnterAlwaysHeaderState
import com.example.ui.theme.AppSectionTypographyKind
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.pressableScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.sectionTypographyFor
import com.example.ui.theme.staggeredFadeSlideIn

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
    val animationsEnabled = rememberAnimationsEnabled()
    val typo = remember { sectionTypographyFor(AppSectionTypographyKind.GRAMMAR_LESSONS) }
    val catAccent = remember(lesson.category, semantic) {
        semantic.categoryColorFor(lesson.category)
    }

    val playingKey by audioManager.playingKey.collectAsStateWithLifecycle()
    var displayMode by remember { mutableIntStateOf(2) } // 0 = English, 1 = Arabic, 2 = Both
    val listState = rememberLazyListState()
    val headerState = rememberEnterAlwaysHeaderState()

    fun speakToggle(key: String, text: String, audioUrl: String? = null) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        if (playingKey == key) {
            audioManager.stopPlayback()
        } else {
            audioManager.playSentenceAudio(sentence = cleaned, audioUrl = audioUrl, key = key)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        CollapsingHeaderContainer(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            headerState = headerState,
            listState = listState,
            topTag = "grammar_lesson_floating_top",
            header = {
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
                        contentColor = catAccent,
                        modifier = Modifier.weight(1f)
                    ) {
                        Tab(
                            selected = displayMode == 0,
                            onClick = { displayMode = 0 },
                            text = { Text("EN", style = typo.chipEn) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("tab_mode_en")
                        )
                        Tab(
                            selected = displayMode == 1,
                            onClick = { displayMode = 1 },
                            text = { Text("AR", style = typo.chipEn) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("tab_mode_ar")
                        )
                        Tab(
                            selected = displayMode == 2,
                            onClick = { displayMode = 2 },
                            text = { Text("Both", style = typo.chipEn) },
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
                            style = typo.chipEn,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        ) { contentModifier ->
            LazyColumn(
                state = listState,
                modifier = contentModifier.testTag("grammar_lesson_content"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Title Header + Metadata Badges
                item(key = "lesson_header") {
                    Column(
                        modifier = Modifier.staggeredFadeSlideIn(0, animationsEnabled),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = catAccent, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = lesson.level,
                                    style = typo.chipEn,
                                    color = semantic.onSectionAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Surface(
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, catAccent)
                            ) {
                                Text(
                                    text = lesson.category,
                                    style = typo.chipEn,
                                    color = catAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (lesson.curriculum != "General") {
                                Surface(color = colors.tertiaryContainer, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = lesson.curriculum,
                                        style = typo.chipEn,
                                        color = colors.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (displayMode != 1) {
                                    Text(
                                        text = lesson.titleEn,
                                        style = typo.sectionTitleEn,
                                        color = catAccent
                                    )
                                }
                                if (displayMode != 0) {
                                    Text(
                                        text = lesson.titleAr,
                                        style = ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                                        color = catAccent
                                    )
                                }
                            }
                            val titleKey = "g_title_${lesson.id}"
                            val titleSpoken = if (displayMode == 1) lesson.titleAr else lesson.titleEn
                            SentenceSpeakerButton(
                                isPlaying = playingKey == titleKey,
                                onClick = { speakToggle(titleKey, titleSpoken) },
                                contentDescription = "Listen to lesson title",
                                modifier = Modifier.testTag("grammar_title_speak")
                            )
                        }
                    }
                }

                // Overview
                item(key = "lesson_overview") {
                    val ovKey = "g_ov_${lesson.id}"
                    val ovSpoken = if (displayMode == 1) lesson.overviewAr else lesson.overviewEn
                    GrammarSectionCard(
                        titleEn = "Overview",
                        titleAr = "نظرة عامة",
                        accentBorderColor = catAccent,
                        titleAccentColor = catAccent,
                        titleStyle = typo.sectionTitleEn,
                        modifier = Modifier.staggeredFadeSlideIn(1, animationsEnabled),
                        headerAction = {
                            SentenceSpeakerButton(
                                isPlaying = playingKey == ovKey,
                                onClick = { speakToggle(ovKey, ovSpoken) },
                                contentDescription = "Listen to overview",
                                modifier = Modifier.testTag("grammar_overview_speak")
                            )
                        }
                    ) {
                        if (displayMode != 1) {
                            Text(text = lesson.overviewEn, style = typo.explanationEn, color = colors.onSurface)
                        }
                        if (displayMode == 2) Spacer(modifier = Modifier.height(4.dp))
                        if (displayMode != 0) {
                            Text(
                                text = lesson.overviewAr,
                                style = typo.arabicPrimary,
                                color = catAccent
                            )
                        }
                    }
                }

                // Form / Formula (Purple formula accent + JetBrainsMono for formula)
                item(key = "lesson_form") {
                    val formKey = "g_form_${lesson.id}"
                    val formSpoken = if (displayMode == 1) lesson.formAr else lesson.formEn
                    GrammarSectionCard(
                        titleEn = "Form",
                        titleAr = "الصيغة والقاعدة",
                        accentBorderColor = semantic.formulaPurple,
                        titleAccentColor = semantic.formulaPurple,
                        titleStyle = typo.sectionTitleEn,
                        modifier = Modifier.staggeredFadeSlideIn(2, animationsEnabled),
                        headerAction = {
                            SentenceSpeakerButton(
                                isPlaying = playingKey == formKey,
                                onClick = { speakToggle(formKey, formSpoken) },
                                contentDescription = "Listen to formula",
                                modifier = Modifier.testTag("grammar_form_speak")
                            )
                        }
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = semantic.formulaPurpleContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, semantic.formulaPurple)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (displayMode != 1) {
                                    Text(
                                        text = lesson.formEn,
                                        style = typo.formulaOrIpa.copy(fontWeight = FontWeight.Bold),
                                        color = semantic.formulaPurple
                                    )
                                }
                                if (displayMode != 0) {
                                    Text(
                                        text = lesson.formAr,
                                        style = typo.arabicPrimary,
                                        color = semantic.formulaPurple
                                    )
                                }
                            }
                        }
                    }
                }

                // Rules & Uses
                if (lesson.rules.isNotEmpty()) {
                    item(key = "lesson_rules") {
                        GrammarSectionCard(
                            titleEn = "Rules and Uses",
                            titleAr = "القواعد والاستخدامات",
                            accentBorderColor = catAccent,
                            titleAccentColor = catAccent,
                            titleStyle = typo.sectionTitleEn,
                            modifier = Modifier.staggeredFadeSlideIn(3, animationsEnabled)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                lesson.rules.forEachIndexed { ruleIdx, rule ->
                                    val ruleKey = "g_rule_${lesson.id}_$ruleIdx"
                                    val ruleSpoken = if (displayMode == 1) rule.descriptionAr else rule.descriptionEn
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                        Text(
                                            text = "${rule.number}.",
                                            style = typo.termEn,
                                            color = catAccent
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (displayMode != 1) {
                                                Text(text = rule.descriptionEn, style = typo.explanationEn, color = colors.onSurface)
                                            }
                                            if (displayMode != 0) {
                                                Text(
                                                    text = rule.descriptionAr,
                                                    style = typo.arabicPrimary,
                                                    color = catAccent
                                                )
                                            }
                                        }
                                        SentenceSpeakerButton(
                                            isPlaying = playingKey == ruleKey,
                                            onClick = { speakToggle(ruleKey, ruleSpoken) },
                                            contentDescription = "Listen to rule ${rule.number}",
                                            modifier = Modifier.testTag("grammar_rule_speak_$ruleIdx")
                                        )
                                    }
                                    if (ruleIdx < lesson.rules.lastIndex) {
                                        HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Examples (Correct = green checkmark/border, Wrong = red X/border)
                if (lesson.examples.isNotEmpty()) {
                    item(key = "lesson_examples") {
                        GrammarSectionCard(
                            titleEn = "Examples",
                            titleAr = "أمثلة توضيحية",
                            accentBorderColor = catAccent,
                            titleAccentColor = catAccent,
                            titleStyle = typo.sectionTitleEn,
                            modifier = Modifier.staggeredFadeSlideIn(4, animationsEnabled)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                lesson.examples.forEachIndexed { idx, ex ->
                                    val exKey = "g_ex_${lesson.id}_$idx"
                                    val statusColor = if (ex.isCorrect) semantic.correctGreen else semantic.wrongRed
                                    val containerBg = if (ex.isCorrect) {
                                        semantic.correctGreenContainer
                                    } else {
                                        semantic.wrongRedContainer
                                    }
                                    Surface(
                                        color = containerBg,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, statusColor)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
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
                                                        Text(
                                                            text = ex.sentenceEn,
                                                            style = typo.exampleEn.copy(fontWeight = FontWeight.SemiBold),
                                                            color = colors.onSurface,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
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
                                            }
                                            if (displayMode != 0) {
                                                Text(
                                                    text = ex.sentenceAr,
                                                    style = typo.arabicPrimary,
                                                    color = catAccent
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
                        val compKey = "g_comp_${lesson.id}"
                        val compSpoken = if (displayMode == 1 || lesson.comparisonNotesEn.isBlank()) {
                            lesson.comparisonNotesAr
                        } else {
                            lesson.comparisonNotesEn
                        }
                        GrammarSectionCard(
                            titleEn = "Comparison & Nuances",
                            titleAr = "فروق ومقارنات دقيقة",
                            accentBorderColor = semantic.tipTeal,
                            titleAccentColor = semantic.tipTeal,
                            titleStyle = typo.sectionTitleEn,
                            modifier = Modifier.staggeredFadeSlideIn(5, animationsEnabled),
                            headerAction = {
                                SentenceSpeakerButton(
                                    isPlaying = playingKey == compKey,
                                    onClick = { speakToggle(compKey, compSpoken) },
                                    contentDescription = "Listen to comparison notes",
                                    modifier = Modifier.testTag("grammar_comparison_speak")
                                )
                            }
                        ) {
                            if (displayMode != 1 && lesson.comparisonNotesEn.isNotBlank()) {
                                Text(text = lesson.comparisonNotesEn, style = typo.explanationEn, color = colors.onSurface)
                            }
                            if (displayMode != 0 && lesson.comparisonNotesAr.isNotBlank()) {
                                Text(
                                    text = lesson.comparisonNotesAr,
                                    style = typo.arabicPrimary,
                                    color = semantic.tipTeal
                                )
                            }
                        }
                    }
                }

                // Common Mistakes (WrongRed accent)
                if (lesson.commonMistakesEn.isNotEmpty() || lesson.commonMistakesAr.isNotEmpty()) {
                    item(key = "lesson_mistakes") {
                        GrammarSectionCard(
                            titleEn = "Common Mistakes",
                            titleAr = "أخطاء شائعة",
                            accentBorderColor = semantic.wrongRed,
                            titleAccentColor = semantic.wrongRed,
                            titleStyle = typo.sectionTitleEn,
                            modifier = Modifier.staggeredFadeSlideIn(6, animationsEnabled)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val count = maxOf(lesson.commonMistakesEn.size, lesson.commonMistakesAr.size)
                                for (i in 0 until count) {
                                    val en = lesson.commonMistakesEn.getOrNull(i).orEmpty()
                                    val ar = lesson.commonMistakesAr.getOrNull(i).orEmpty()
                                    val mKey = "g_mistake_${lesson.id}_$i"
                                    val mSpoken = if (displayMode == 1 || en.isBlank()) ar else en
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
                                                Text(text = en, style = typo.explanationEn, color = colors.onSurface)
                                            }
                                            if (displayMode != 0 && ar.isNotBlank()) {
                                                Text(
                                                    text = ar,
                                                    style = typo.arabicPrimary,
                                                    color = semantic.wrongRed
                                                )
                                            }
                                        }
                                        if (mSpoken.isNotBlank()) {
                                            SentenceSpeakerButton(
                                                isPlaying = playingKey == mKey,
                                                onClick = { speakToggle(mKey, mSpoken) },
                                                contentDescription = "Listen to common mistake",
                                                modifier = Modifier.testTag("grammar_mistake_speak_$i")
                                            )
                                        }
                                    }
                                    if (i < count - 1) {
                                        HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Watch Out (cautionHighlight accent)
                if (lesson.watchOutEn.isNotBlank() || lesson.watchOutAr.isNotBlank()) {
                    item(key = "lesson_watch_out") {
                        val watchKey = "g_watch_${lesson.id}"
                        val watchSpoken = if (displayMode == 1 || lesson.watchOutEn.isBlank()) {
                            lesson.watchOutAr
                        } else {
                            lesson.watchOutEn
                        }
                        GrammarSectionCard(
                            titleEn = "Watch Out",
                            titleAr = "انتبه جيداً",
                            accentBorderColor = semantic.cautionHighlight,
                            titleAccentColor = semantic.cautionHighlight,
                            titleStyle = typo.sectionTitleEn,
                            modifier = Modifier.staggeredFadeSlideIn(7, animationsEnabled),
                            headerAction = {
                                SentenceSpeakerButton(
                                    isPlaying = playingKey == watchKey,
                                    onClick = { speakToggle(watchKey, watchSpoken) },
                                    contentDescription = "Listen to watch out note",
                                    modifier = Modifier.testTag("grammar_watch_speak")
                                )
                            }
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
                                            style = typo.explanationEn,
                                            color = colors.onSurface
                                        )
                                    }
                                    if (displayMode != 0 && lesson.watchOutAr.isNotBlank()) {
                                        Text(
                                            text = lesson.watchOutAr,
                                            style = typo.arabicPrimary,
                                            color = semantic.cautionHighlight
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
                        val arEnKey = "g_ar_en_${lesson.id}"
                        val arEnSpoken = if (displayMode == 1 || lesson.arabicVsEnglishEn.isBlank()) {
                            lesson.arabicVsEnglishAr
                        } else {
                            lesson.arabicVsEnglishEn
                        }
                        GrammarSectionCard(
                            titleEn = "Arabic vs English",
                            titleAr = "المقارنة بين العربية والإنجليزية",
                            accentBorderColor = semantic.tipTeal,
                            titleAccentColor = semantic.tipTeal,
                            titleStyle = typo.sectionTitleEn,
                            modifier = Modifier.staggeredFadeSlideIn(8, animationsEnabled),
                            headerAction = {
                                SentenceSpeakerButton(
                                    isPlaying = playingKey == arEnKey,
                                    onClick = { speakToggle(arEnKey, arEnSpoken) },
                                    contentDescription = "Listen to Arabic vs English note",
                                    modifier = Modifier.testTag("grammar_ar_vs_en_speak")
                                )
                            }
                        ) {
                            if (displayMode != 1 && lesson.arabicVsEnglishEn.isNotBlank()) {
                                Text(text = lesson.arabicVsEnglishEn, style = typo.explanationEn, color = colors.onSurface)
                            }
                            if (displayMode != 0 && lesson.arabicVsEnglishAr.isNotBlank()) {
                                Text(
                                    text = lesson.arabicVsEnglishAr,
                                    style = typo.arabicPrimary,
                                    color = semantic.tipTeal
                                )
                            }
                        }
                    }
                }

                // Word / Verb Lists inside lesson
                if (lesson.wordList.isNotEmpty()) {
                    item(key = "lesson_word_list") {
                        GrammarSectionCard(
                            titleEn = "Common Words & Patterns",
                            titleAr = "الكلمات والأنماط الأكثر شيوعاً",
                            accentBorderColor = catAccent,
                            titleAccentColor = catAccent,
                            titleStyle = typo.sectionTitleEn
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                lesson.wordList.forEachIndexed { wpIdx, wp ->
                                    val wpWordKey = "g_wp_w_${lesson.id}_$wpIdx"
                                    val wpExKey = "g_wp_ex_${lesson.id}_$wpIdx"
                                    val itemInteraction = remember { MutableInteractionSource() }
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .pressableScale(itemInteraction, animationsEnabled)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(
                                                interactionSource = itemInteraction,
                                                indication = null
                                            ) { onOpenWord(wp.wordEn) }
                                            .testTag("grammar_word_${wp.wordEn}"),
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, if (semantic.isHighContrast) semantic.divider else catAccent)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = wp.wordEn,
                                                    style = typo.termEn,
                                                    color = catAccent,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = wp.wordAr,
                                                    style = typo.arabicSubline,
                                                    color = catAccent
                                                )
                                                SentenceSpeakerButton(
                                                    isPlaying = playingKey == wpWordKey,
                                                    onClick = { speakToggle(wpWordKey, wp.wordEn) },
                                                    contentDescription = "Listen to ${wp.wordEn}",
                                                    modifier = Modifier.testTag("grammar_word_speak_$wpIdx")
                                                )
                                            }
                                            if (displayMode != 1 && wp.patternEn.isNotBlank()) {
                                                Text(text = wp.patternEn, style = typo.formulaOrIpa, color = colors.onSurfaceVariant)
                                            }
                                            if (displayMode != 0 && wp.patternAr.isNotBlank()) {
                                                Text(
                                                    text = wp.patternAr,
                                                    style = typo.arabicPrimary,
                                                    color = catAccent
                                                )
                                            }
                                            if (displayMode != 1 && wp.exampleEn.isNotBlank()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = wp.exampleEn,
                                                        style = typo.exampleEn,
                                                        color = colors.onSurface,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    SentenceSpeakerButton(
                                                        isPlaying = playingKey == wpExKey,
                                                        onClick = { speakToggle(wpExKey, wp.exampleEn) },
                                                        contentDescription = "Listen to example",
                                                        modifier = Modifier.testTag("grammar_word_ex_speak_$wpIdx")
                                                    )
                                                }
                                            }
                                            if (displayMode != 0 && wp.exampleAr.isNotBlank()) {
                                                Text(
                                                    text = wp.exampleAr,
                                                    style = typo.arabicPrimary,
                                                    color = catAccent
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
    titleStyle: androidx.compose.ui.text.TextStyle? = null,
    modifier: Modifier = Modifier,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(semantic.borderWidth, accentBorderColor ?: semantic.divider)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SectionHeaderWithArabic(
                        englishTitle = titleEn,
                        arabicSublineOverride = titleAr,
                        titleColor = titleAccentColor ?: colors.onSurface,
                        arabicColorOverride = titleAccentColor ?: accentBorderColor,
                        typographyKind = if (titleStyle != null) AppSectionTypographyKind.GRAMMAR_LESSONS else null
                    )
                }
                if (headerAction != null) {
                    headerAction()
                }
            }
            HorizontalDivider(color = semantic.divider, thickness = 1.dp)
            content()
        }
    }
}
