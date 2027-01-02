package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.Accent
import com.example.core.AppLanguage
import com.example.core.ArabicTextUtils
import com.example.core.AudioPlayerManager
import com.example.core.LinguisticRanker
import com.example.core.LocalAppLanguage
import com.example.core.LocalizedLabels
import com.example.core.StaticLabels
import com.example.core.WordFormTagMapper
import com.example.core.tr
import com.example.domain.model.ArabicVocalizedGroup
import com.example.domain.model.ColloquialArabicVariant
import com.example.domain.model.CompoundPart
import com.example.domain.model.CompoundSummaryItem
import com.example.domain.model.CompoundWordInfo
import com.example.domain.model.ConfusableCandidate
import com.example.domain.model.ConfusableWordDetail
import com.example.domain.model.InflectedFormHeader
import com.example.domain.model.InformalSlangItem
import com.example.domain.model.PhraseDetailItem
import com.example.domain.model.PosSenseGroup
import com.example.domain.model.RelatedTermItem
import com.example.domain.model.ReverseEnglishMatch
import com.example.domain.model.SenseItem
import com.example.domain.model.WordEntry
import com.example.domain.model.WordFormItem
import com.example.ui.theme.AppSectionTypographyKind
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicHeadingStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.SectionKind
import com.example.ui.theme.adaptiveTextStyle
import com.example.ui.theme.containsArabicScript
import com.example.ui.theme.pressableScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.respectfulAnimateContentSize
import com.example.ui.theme.sectionTypographyFor
import com.example.ui.theme.staggeredFadeSlideIn
import java.util.Locale

internal const val WORD_DETAIL_INITIAL_VISIBLE = 8

@Composable
internal fun InflectedFormHeaderCard(
    header: InflectedFormHeader,
    onOpenBaseWord: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(SectionKind.VERB_FORMS)
    val verbTypo = sectionTypographyFor(AppSectionTypographyKind.VERB_FORMS)
    val linkInteraction = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("inflected_form_header_card"),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            semantic.borderWidth,
            if (semantic.isHighContrast) semantic.divider else sectionStyle.accent
        )
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .testTag("form_card"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = sectionStyle.accent,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "Inflected form • صيغة صرفية",
                        style = verbTypo.chipEn,
                        color = semantic.onSectionAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "${header.inflectedWord} — ${header.grammaticalLabelEn}",
                    style = verbTypo.termEn,
                    color = sectionStyle.accent,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val arLine = listOfNotNull(
                header.grammaticalLabelAr.takeIf { it.isNotBlank() },
                header.arabicMeaning.takeIf { it.isNotBlank() }
            ).joinToString(" — ")
            if (arLine.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = ArabicTextUtils.isolateBidiTokens(arLine),
                        style = ArabicBodyStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = sectionStyle.accent,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .pressableScale(linkInteraction, animationsEnabled)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        interactionSource = linkInteraction,
                        indication = null,
                        onClick = { onOpenBaseWord(header.baseWord) }
                    )
                    .testTag("inflected_base_link"),
                color = colors.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(semantic.borderWidth, sectionStyle.accent)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "See full entry for \"${header.baseWord}\"",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = sectionStyle.accent
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = "عرض المادة الأصلية",
                            style = ArabicButtonStyle,
                            color = sectionStyle.accent
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PosBadgeWithArabic(
    partOfSpeech: String,
    partOfSpeechArabic: String = "",
    accentColor: androidx.compose.ui.graphics.Color? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val isArabicUi = LocalAppLanguage.current == AppLanguage.ARABIC
    val enLabel = LinguisticRanker.formatPosBadgeLabel(
        partOfSpeech = partOfSpeech,
        partOfSpeechArabic = partOfSpeechArabic,
        language = AppLanguage.ENGLISH
    )
    val arLabel = StaticLabels.posArabic(partOfSpeech).ifBlank { partOfSpeechArabic }
    Surface(
        modifier = modifier,
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accentColor ?: semantic.divider)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isArabicUi && arLabel.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = arLabel,
                        style = ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                        color = accentColor ?: colors.onSurface
                    )
                }
                Text(
                    text = enLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            } else {
                Text(
                    text = enLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor ?: colors.onSurface
                )
                if (arLabel.isNotBlank()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = arLabel,
                            style = ArabicSublineStyle,
                            color = accentColor ?: semantic.arabicText
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeadwordCard(
    entry: WordEntry,
    isFavorite: Boolean,
    audioManager: AudioPlayerManager,
    audioSpeed: Float,
    showArabicTranslations: Boolean,
    chipMeanings: Map<String, String>,
    onSelectSpeed: (Float) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenAwlInfo: () -> Unit,
    onOpenWord: (String) -> Unit,
    onSpeak: (String) -> Unit,
    onSelectVocalizedForm: (String) -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val hasAwlTag = entry.tags.any { it.equals("AWL", ignoreCase = true) }
    val freqTag = when {
        entry.frequencyRank in 1..500 -> ArabicTextUtils.formatTopRankBadge(500)
        entry.frequencyRank in 501..1000 -> ArabicTextUtils.formatTopRankBadge(1000)
        entry.frequencyRank in 1001..3000 -> ArabicTextUtils.formatTopRankBadge(3000)
        entry.frequencyRank in 3001..5000 -> ArabicTextUtils.formatTopRankBadge(5000)
        entry.frequencyRank in 5001..10000 -> ArabicTextUtils.formatTopRankBadge(10000)
        else -> null
    }
    val displayTags = remember(entry.tags, freqTag) {
        buildList {
            entry.tags.filter { !it.equals("AWL", ignoreCase = true) && it.isNotBlank() }
                .forEach { t -> add(if (t.startsWith("#")) t else "#$t") }
            if (freqTag != null && none { it.equals(freqTag, ignoreCase = true) }) {
                add(freqTag)
            }
        }
    }

    var wordFormsExpanded by remember(entry.word) { mutableStateOf(false) }
    var summaryMeaningsExpanded by remember(entry.word, entry.isArabicWord) { mutableStateOf(false) }
    val appLang = LocalAppLanguage.current
    val initialMeaningsCap = if (entry.isArabicWord) 6 else 8

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("entry_card"),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(semantic.borderWidth, semantic.divider)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (entry.isArabicWord) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Text(
                        text = entry.displayWord.ifBlank { entry.word },
                        style = if (entry.isArabicWord) ArabicHeadingStyle else MaterialTheme.typography.displayLarge,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("favorite_star_button")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else AppIcons.StarOutline,
                        contentDescription = "Favorite",
                        tint = if (isFavorite) semantic.cautionHighlight else colors.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            if (entry.isArabicWord && entry.transliteration.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = entry.transliteration,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            if (entry.isArabicWord) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        SentenceSpeakerButton(
                            isPlaying = false,
                            onClick = {
                                audioManager.playSentenceAudio(
                                    sentence = entry.displayWord.ifBlank { entry.word },
                                    audioUrl = null,
                                    key = "head_ar_${entry.word}"
                                )
                            },
                            contentDescription = "Pronounce Arabic word",
                            modifier = Modifier.testTag("pronounce_ar_button")
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PronunciationPillButton(
                        regionLabel = "US",
                        ipa = ArabicTextUtils.cleanIpaPhonemic(entry.usIpa),
                        hasAudio = true,
                        onClick = {
                            audioManager.playHumanPronunciation(
                                word = entry.word,
                                accent = Accent.US,
                                audioUrl = entry.usAudioUrl,
                                key = "head_us_${entry.word}"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pronounce_us_button")
                    )
                    PronunciationPillButton(
                        regionLabel = "UK",
                        ipa = ArabicTextUtils.cleanIpaPhonemic(entry.ukIpa),
                        hasAudio = true,
                        onClick = {
                            audioManager.playHumanPronunciation(
                                word = entry.word,
                                accent = Accent.UK,
                                audioUrl = entry.ukAudioUrl,
                                key = "head_uk_${entry.word}"
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pronounce_uk_button")
                    )
                }
            }

            if (entry.isArabicWord && entry.vocalizedForms.size > 1) {
                val activeCanonical = ArabicTextUtils.canonicalizeArabicWithDiacritics(entry.displayWord)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = tr("Vocalized forms", "الصيغ المشكولة"),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        entry.vocalizedForms.forEach { vocalized ->
                            val isSelected = ArabicTextUtils.canonicalizeArabicWithDiacritics(vocalized) == activeCanonical
                            Surface(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onSelectVocalizedForm(vocalized) },
                                color = if (isSelected) semantic.elevatedSurface else colors.surfaceVariant,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) semantic.arabicText else semantic.divider
                                )
                            ) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = vocalized,
                                        style = ArabicSublineStyle.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = colors.onSurface,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // POS-grouped quick translations (EN -> AR and AR -> EN symmetrically)
            val posSummaries = remember(entry) {
                LinguisticRanker.extractPosHeadwordMeanings(
                    entry = entry,
                    maxPerPos = Int.MAX_VALUE,
                    language = AppLanguage.ENGLISH
                )
            }
            val distinctPosNames = remember(entry.posGroups, posSummaries) {
                (posSummaries.map { it.partOfSpeech } + entry.posGroups.map { it.partOfSpeech })
                    .map { it.trim().lowercase(Locale.US) }
                    .filter { it.isNotEmpty() }
                    .distinct()
            }
            val mergedArabicMeanings = remember(entry, posSummaries) {
                if (entry.isArabicWord) {
                    emptyList()
                } else {
                    val keyToVal = LinkedHashMap<String, String>()
                    fun pushCandidate(raw: String) {
                        raw.split(Regex("[؛;]")).forEach { part ->
                            val clean = part.trim()
                            if (clean.isEmpty()) return@forEach
                            if (!ArabicTextUtils.containsArabicLetters(clean)) return@forEach
                            if (ArabicTextUtils.isBareGrammarLabelAr(clean)) return@forEach
                            val key = ArabicTextUtils.normalizeArabicForMatching(clean)
                            if (key.isEmpty()) return@forEach
                            val existing = keyToVal[key]
                            if (existing == null) {
                                keyToVal[key] = ArabicTextUtils.isolateBidiTokens(clean)
                            } else if (!ArabicTextUtils.hasArabicDiacritics(existing) && ArabicTextUtils.hasArabicDiacritics(clean)) {
                                keyToVal[key] = ArabicTextUtils.isolateBidiTokens(clean)
                            }
                        }
                    }
                    entry.shortArabicMeanings.forEach(::pushCandidate)
                    posSummaries.forEach { it.meanings.forEach(::pushCandidate) }
                    entry.machineTranslations.forEach(::pushCandidate)
                    keyToVal.values.toList()
                }
            }
            val meaningsStyle = semantic.sections.styleFor(SectionKind.MEANINGS)
            val meaningsTypo = sectionTypographyFor(AppSectionTypographyKind.MEANINGS)

            // Part of speech badges right below headword/audio for English entries
            if (!entry.isArabicWord && distinctPosNames.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    distinctPosNames.take(5).forEach { posName ->
                        PosBadgeWithArabic(
                            partOfSpeech = posName,
                            partOfSpeechArabic = StaticLabels.posArabic(posName),
                            accentColor = meaningsStyle.accent,
                            modifier = Modifier.testTag("headword_pos_$posName")
                        )
                    }
                }
            }

            // Quick Synonyms & Antonyms preview BEFORE Arabic meanings list for English entries
            if (!entry.isArabicWord && (entry.synonyms.isNotEmpty() || entry.antonyms.isNotEmpty())) {
                val synStyle = semantic.sections.styleFor(SectionKind.SYNONYMS)
                val antStyle = semantic.sections.styleFor(SectionKind.ANTONYMS)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("headword_syn_ant_preview"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (entry.synonyms.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = tr(appLang, "Synonyms", "المترادفات"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = synStyle.accent
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                entry.synonyms.take(6).forEach { syn ->
                                    Surface(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { onOpenWord(syn) },
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, synStyle.accent)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = syn,
                                                style = adaptiveTextStyle(syn, MaterialTheme.typography.labelMedium, ArabicSublineStyle),
                                                color = synStyle.accent,
                                                maxLines = 1
                                            )
                                            IconButton(
                                                onClick = { onSpeak(syn) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.VolumeUp,
                                                    contentDescription = "Pronounce $syn",
                                                    tint = synStyle.accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (entry.antonyms.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = tr(appLang, "Antonyms", "المتضادات"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = antStyle.accent
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                entry.antonyms.take(5).forEach { ant ->
                                    Surface(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { onOpenWord(ant) },
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, antStyle.accent)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = ant,
                                                style = adaptiveTextStyle(ant, MaterialTheme.typography.labelMedium, ArabicSublineStyle),
                                                color = antStyle.accent,
                                                maxLines = 1
                                            )
                                            IconButton(
                                                onClick = { onSpeak(ant) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.VolumeUp,
                                                    contentDescription = "Pronounce $ant",
                                                    tint = antStyle.accent,
                                                    modifier = Modifier.size(16.dp)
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

            if (!entry.isArabicWord && showArabicTranslations && mergedArabicMeanings.isNotEmpty()) {
                val visibleMeanings = if (summaryMeaningsExpanded || mergedArabicMeanings.size <= initialMeaningsCap) {
                    mergedArabicMeanings
                } else {
                    mergedArabicMeanings.take(initialMeaningsCap)
                }
                val joinedMeanings = remember(visibleMeanings) {
                    visibleMeanings.joinToString("؛ ")
                }
                val showMeaningsToggle = mergedArabicMeanings.size > initialMeaningsCap

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("headword_translations_box"),
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        semantic.borderWidth,
                        if (semantic.isHighContrast) semantic.divider else meaningsStyle.accent
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                SectionHeaderWithArabic(
                                    englishTitle = "Meanings",
                                    titleColor = meaningsStyle.accent,
                                    sectionKind = SectionKind.MEANINGS
                                )
                            }
                            SentenceSpeakerButton(
                                isPlaying = false,
                                onClick = {
                                    audioManager.playSentenceAudio(
                                        sentence = joinedMeanings,
                                        audioUrl = null,
                                        key = "head_meanings_ar_${entry.word}"
                                    )
                                },
                                contentDescription = tr(appLang, "Listen to Arabic meanings", "استمع إلى المعاني العربية"),
                                modifier = Modifier.testTag("headword_meanings_speaker")
                            )
                        }

                        if (entry.shortArabicIsAi) {
                            val badgeLabel = if (entry.shortArabicSource == "ai_merged") {
                                tr(appLang, "Dictionary + AI-generated", "قاموس + مُوَلَّد بالذكاء الاصطناعي")
                            } else {
                                tr(appLang, "AI-generated", "مُوَلَّد بالذكاء الاصطناعي")
                            }
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, semantic.divider),
                                modifier = Modifier.testTag("headword_ai_generated_badge")
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = joinedMeanings,
                                style = ArabicBodyStyle.copy(
                                    fontWeight = FontWeight.Medium,
                                    lineHeight = ArabicBodyStyle.lineHeight * 1.15f
                                ),
                                color = meaningsStyle.accent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("headword_meanings_text")
                            )
                        }

                        if (showMeaningsToggle) {
                            FullWidthSeeMoreFooter(
                                isExpanded = summaryMeaningsExpanded,
                                remainingCount = (mergedArabicMeanings.size - initialMeaningsCap).coerceAtLeast(1),
                                onClick = { summaryMeaningsExpanded = !summaryMeaningsExpanded },
                                testTag = "summary_meanings_toggle"
                            )
                            if (summaryMeaningsExpanded) {
                                Text(
                                    text = tr(
                                        appLang,
                                        "Showing all ${mergedArabicMeanings.size} meanings",
                                        "عرض جميع المعاني (${mergedArabicMeanings.size})"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else if (entry.isArabicWord) {
                val totalPosMeanings = remember(posSummaries) {
                    posSummaries.sumOf { it.meanings.size }
                }
                val cappedPosSummaries = remember(posSummaries, summaryMeaningsExpanded) {
                    if (summaryMeaningsExpanded) {
                        posSummaries.map { it.partOfSpeech to it.meanings }
                    } else {
                        val out = ArrayList<Pair<String, List<String>>>()
                        var budget = initialMeaningsCap
                        for (posSummary in posSummaries) {
                            if (budget <= 0) break
                            val taken = posSummary.meanings.take(budget)
                            if (taken.isNotEmpty()) {
                                out.add(posSummary.partOfSpeech to taken)
                                budget -= taken.size
                            }
                        }
                        out
                    }
                }
                val showSummaryMeaningsToggle = totalPosMeanings > initialMeaningsCap
                if (cappedPosSummaries.isNotEmpty() || entry.machineTranslations.isNotEmpty()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("headword_translations_box"),
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            semantic.borderWidth,
                            if (semantic.isHighContrast) semantic.divider else meaningsStyle.accent
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SectionHeaderWithArabic(
                                englishTitle = "Translation",
                                titleColor = meaningsStyle.accent,
                                sectionKind = SectionKind.MEANINGS
                            )

                            if (cappedPosSummaries.isNotEmpty()) {
                                cappedPosSummaries.forEachIndexed { idx, (posName, posMeanings) ->
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        PosBadgeWithArabic(
                                            partOfSpeech = posName,
                                            partOfSpeechArabic = StaticLabels.posArabic(posName),
                                            accentColor = meaningsStyle.accent,
                                            modifier = Modifier.testTag("headword_pos_$posName")
                                        )

                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                posMeanings.forEach { meaning ->
                                                    Surface(
                                                        modifier = Modifier
                                                            .defaultMinSize(minHeight = 40.dp)
                                                            .clip(RoundedCornerShape(999.dp))
                                                            .clickable { onOpenWord(meaning) },
                                                        color = colors.surface,
                                                        shape = RoundedCornerShape(999.dp),
                                                        border = BorderStroke(1.dp, meaningsStyle.accent)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(
                                                                text = meaning,
                                                                style = meaningsTypo.termEn,
                                                                color = meaningsStyle.accent,
                                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (idx < cappedPosSummaries.lastIndex) {
                                        HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                                    }
                                }
                                if (showSummaryMeaningsToggle) {
                                    FullWidthSeeMoreFooter(
                                        isExpanded = summaryMeaningsExpanded,
                                        remainingCount = (totalPosMeanings - initialMeaningsCap).coerceAtLeast(1),
                                        onClick = { summaryMeaningsExpanded = !summaryMeaningsExpanded },
                                        testTag = "summary_meanings_toggle"
                                    )
                                    if (summaryMeaningsExpanded) {
                                        Text(
                                            text = tr(
                                                appLang,
                                                "Showing all $totalPosMeanings meanings",
                                                "عرض جميع المعاني ($totalPosMeanings)"
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                ChipWrapRow(
                                    items = entry.machineTranslations.take(6),
                                    chipMeanings = chipMeanings,
                                    onChipClick = onOpenWord,
                                    onSpeak = onSpeak,
                                    accentColor = meaningsStyle.accent,
                                    termStyle = meaningsTypo.termEn
                                )
                            }
                        }
                    }
                }
            }

            // Synonyms & Antonyms preview for Arabic entries (kept below translations box)
            if (entry.isArabicWord && (entry.synonyms.isNotEmpty() || entry.antonyms.isNotEmpty())) {
                val synStyle = semantic.sections.styleFor(SectionKind.SYNONYMS)
                val antStyle = semantic.sections.styleFor(SectionKind.ANTONYMS)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("headword_syn_ant_preview"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (entry.synonyms.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = tr(appLang, "Synonyms", "المترادفات"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = synStyle.accent
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                entry.synonyms.take(5).forEach { syn ->
                                    Surface(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { onOpenWord(syn) },
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, synStyle.accent)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = syn,
                                                style = adaptiveTextStyle(syn, MaterialTheme.typography.labelMedium, ArabicSublineStyle),
                                                color = synStyle.accent,
                                                maxLines = 1
                                            )
                                            IconButton(
                                                onClick = { onSpeak(syn) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.VolumeUp,
                                                    contentDescription = "Pronounce $syn",
                                                    tint = synStyle.accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (entry.antonyms.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = tr(appLang, "Antonyms", "المتضادات"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = antStyle.accent
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                entry.antonyms.take(5).forEach { ant ->
                                    Surface(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { onOpenWord(ant) },
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, antStyle.accent)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = ant,
                                                style = adaptiveTextStyle(ant, MaterialTheme.typography.labelMedium, ArabicSublineStyle),
                                                color = antStyle.accent,
                                                maxLines = 1
                                            )
                                            IconButton(
                                                onClick = { onSpeak(ant) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.VolumeUp,
                                                    contentDescription = "Pronounce $ant",
                                                    tint = antStyle.accent,
                                                    modifier = Modifier.size(16.dp)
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

            // Word forms (only when VerbFormsSection is absent, so we never duplicate inflection boxes)
            val normalizedWordForms = remember(entry.wordForms, entry.posGroups) {
                WordFormTagMapper.normalizeForms(
                    entry.wordForms,
                    entry.posGroups.map { it.partOfSpeech }
                )
            }
            if (entry.verbForms.isEmpty() && normalizedWordForms.isNotEmpty()) {
                val verbStyle = semantic.sections.styleFor(SectionKind.VERB_FORMS)
                val verbTypo = sectionTypographyFor(AppSectionTypographyKind.VERB_FORMS)
                val visibleForms = if (wordFormsExpanded) {
                    normalizedWordForms
                } else {
                    normalizedWordForms.take(WORD_DETAIL_INITIAL_VISIBLE)
                }
                SectionHeaderWithArabic(
                    englishTitle = "Word Forms",
                    count = normalizedWordForms.size,
                    titleColor = verbStyle.accent,
                    sectionKind = SectionKind.VERB_FORMS
                )
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("headword_word_forms"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    visibleForms.forEach { formItem ->
                        val labelAr = formItem.labelArabic.ifBlank { StaticLabels.arabicFor(formItem.label) }
                        val formIsArabic = ArabicTextUtils.containsArabicLetters(formItem.form)
                        Surface(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, verbStyle.accent)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .clickable { onOpenWord(formItem.form) }
                                        .padding(vertical = 6.dp, horizontal = 2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = formItem.form,
                                            style = if (formIsArabic) {
                                                ArabicBodyStyle.copy(fontWeight = FontWeight.Bold)
                                            } else {
                                                verbTypo.termEn
                                            },
                                            color = verbStyle.accent
                                        )
                                        if (formItem.label.isNotBlank()) {
                                            Text(
                                                text = formItem.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (labelAr.isNotBlank()) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                            Text(
                                                text = labelAr,
                                                style = ArabicSublineStyle,
                                                color = verbStyle.accent
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        if (formIsArabic) {
                                            audioManager.playSentenceAudio(
                                                sentence = formItem.form,
                                                audioUrl = null,
                                                key = "form_${formItem.form}"
                                            )
                                        } else {
                                            audioManager.playHumanPronunciation(
                                                word = formItem.form,
                                                accent = Accent.US,
                                                audioUrl = null,
                                                key = "form_${formItem.form}"
                                            )
                                        }
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.VolumeUp,
                                        contentDescription = "Pronounce ${formItem.form}",
                                        tint = verbStyle.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (normalizedWordForms.size > WORD_DETAIL_INITIAL_VISIBLE) {
                    FullWidthSeeMoreFooter(
                        isExpanded = wordFormsExpanded,
                        remainingCount = normalizedWordForms.size - WORD_DETAIL_INITIAL_VISIBLE,
                        onClick = { wordFormsExpanded = !wordFormsExpanded },
                        onDoubleTapCollapse = if (wordFormsExpanded) {
                            { wordFormsExpanded = false }
                        } else null,
                        testTag = "word_forms_see_more"
                    )
                }
            }

            if (entry.dialectVariants.isNotEmpty()) {
                val variantStyle = semantic.sections.styleFor(SectionKind.WORD_FAMILY)
                val variantTypo = sectionTypographyFor(AppSectionTypographyKind.WORD_FAMILY)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("headword_dialect_variants"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SectionHeaderWithArabic(
                        englishTitle = "Dialect variants",
                        count = entry.dialectVariants.size,
                        titleColor = variantStyle.accent,
                        sectionKind = SectionKind.WORD_FAMILY
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        entry.dialectVariants.forEach { variant ->
                            val variantArLabel = variant.labelArabic.ifBlank { StaticLabels.arabicFor(variant.label) }
                            val variantIsArabic = ArabicTextUtils.containsArabicLetters(variant.word)
                            Surface(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenWord(variant.word) }
                                    .testTag("dialect_variant_${variant.word.lowercase(Locale.US)}"),
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, variantStyle.accent)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = variant.word,
                                            style = if (variantIsArabic) ArabicBodyStyle.copy(fontWeight = FontWeight.Bold) else variantTypo.termEn,
                                            color = variantStyle.accent
                                        )
                                        if (variant.label.isNotBlank()) {
                                            Text(
                                                text = LocalizedLabels.usageLabel(variant.label, LocalAppLanguage.current),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (variantArLabel.isNotBlank()) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                            Text(
                                                text = variantArLabel,
                                                style = ArabicSublineStyle,
                                                color = semantic.definitionTranslation
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (hasAwlTag || displayTags.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("headword_frequency_tags"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasAwlTag) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenAwlInfo)
                                .testTag("awl_badge_chip"),
                            color = colors.secondaryContainer,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, colors.secondary)
                        ) {
                            Text(
                                text = "#AWL",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = colors.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    displayTags.forEach { tagText ->
                        Surface(
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, semantic.divider)
                        ) {
                            Text(
                                text = tagText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tr("Speech speed", "سرعة النطق"),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
                AudioSpeedSelector(
                    currentSpeed = audioSpeed,
                    onSelectSpeed = onSelectSpeed
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PosGroupCard(
    word: String,
    group: PosSenseGroup,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    onCollapseToTen: () -> Unit,
    showArabicTranslations: Boolean,
    playingKey: String?,
    chipMeanings: Map<String, String>,
    onSpeakSentence: (sentence: String, audioUrl: String?, key: String, accentOverride: Accent?) -> Unit,
    onStopAudio: () -> Unit,
    onChipClick: (String) -> Unit,
    onOpenWord: (String) -> Unit,
    onSpeakChip: ((String) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(SectionKind.MEANINGS)
    val isEnglishEntry = remember(word) { !ArabicTextUtils.containsArabicLetters(word) }
    val nonRareSenses = remember(group.senses) { group.senses.filter { !it.isRareOrArchaic } }
    val rareSenses = remember(group.senses) { group.senses.filter { it.isRareOrArchaic } }
    val verifiedSenses = remember(nonRareSenses, isEnglishEntry) {
        if (isEnglishEntry) nonRareSenses.filter { it.isVerifiedArabic } else nonRareSenses
    }
    val unverifiedSenses = remember(nonRareSenses, isEnglishEntry) {
        if (isEnglishEntry) nonRareSenses.filter { !it.isVerifiedArabic } else emptyList()
    }
    val orderedNonRare = remember(verifiedSenses, unverifiedSenses) {
        verifiedSenses + unverifiedSenses
    }
    val orderedAll = remember(orderedNonRare, rareSenses) {
        orderedNonRare + rareSenses
    }
    val visibleSenses = remember(orderedNonRare, rareSenses, orderedAll, showAll) {
        if (showAll) {
            orderedAll
        } else if (orderedNonRare.isNotEmpty()) {
            orderedNonRare.take(WORD_DETAIL_INITIAL_VISIBLE)
        } else {
            rareSenses.take(WORD_DETAIL_INITIAL_VISIBLE)
        }
    }
    val remainingCount = (orderedAll.size - visibleSenses.size).coerceAtLeast(0)
    val showSeeMoreFooter = showAll || remainingCount > 0
    val onDoubleCollapse: (() -> Unit)? = if (showAll && visibleSenses.size > WORD_DETAIL_INITIAL_VISIBLE) {
        onCollapseToTen
    } else {
        null
    }
    val interaction = remember { MutableInteractionSource() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .respectfulAnimateContentSize(animationsEnabled),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            semantic.borderWidth,
            if (semantic.isHighContrast) semantic.divider else sectionStyle.accent
        )
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (onDoubleCollapse != null) {
                        Modifier.combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {},
                            onDoubleClick = onDoubleCollapse
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PosBadgeWithArabic(
                        partOfSpeech = group.partOfSpeech,
                        partOfSpeechArabic = group.partOfSpeechArabic,
                        accentColor = sectionStyle.accent
                    )
                    SectionHeaderWithArabic(
                        englishTitle = "Meanings",
                        count = group.senses.size,
                        titleColor = sectionStyle.accent,
                        sectionKind = SectionKind.MEANINGS
                    )
                }
            }

            HorizontalDivider(
                color = if (semantic.isHighContrast) semantic.divider else sectionStyle.accent,
                thickness = semantic.borderWidth
            )

            val showUsageNoteFlags = remember(visibleSenses) {
                val seenNotes = HashSet<String>()
                visibleSenses.map { sense ->
                    val note = sense.usageNote?.trim().orEmpty()
                    note.isNotEmpty() && seenNotes.add(note)
                }
            }

            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .testTag("sense_list"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                var shownMoreMeaningsHeader = false
                var shownRareHeader = false
                val hasVerifiedAndUnverified = isEnglishEntry && verifiedSenses.isNotEmpty() && unverifiedSenses.isNotEmpty()

                visibleSenses.forEachIndexed { idx, sense ->
                    if (!shownMoreMeaningsHeader && hasVerifiedAndUnverified && !sense.isRareOrArchaic && !sense.isVerifiedArabic) {
                        shownMoreMeaningsHeader = true
                        Text(
                            text = tr("More meanings • ${StaticLabels.arabicFor("more meanings")}", StaticLabels.arabicFor("more meanings")),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = semantic.definitionTranslation,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .testTag("pos_more_meanings_${group.partOfSpeech}")
                        )
                    }
                    if (!shownRareHeader && sense.isRareOrArchaic && orderedNonRare.isNotEmpty()) {
                        shownRareHeader = true
                        Text(
                            text = tr("Rare / Archaic • ${StaticLabels.arabicFor("rare / archaic")}", StaticLabels.arabicFor("rare / archaic")),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurfaceVariant,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .testTag("pos_rare_archaic_${group.partOfSpeech}")
                        )
                    }
                    SenseCardContent(
                        word = word,
                        sense = sense,
                        index = idx,
                        showUsageNote = showUsageNoteFlags.getOrElse(idx) { false },
                        showArabicTranslations = showArabicTranslations,
                        playingKey = playingKey,
                        chipMeanings = chipMeanings,
                        onSpeakSentence = onSpeakSentence,
                        onStopAudio = onStopAudio,
                        onChipClick = onChipClick,
                        onOpenWord = onOpenWord,
                        onSpeakChip = onSpeakChip,
                        onDoubleCollapse = onDoubleCollapse
                    )
                    if (idx < visibleSenses.lastIndex) {
                        HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                    }
                }

                if (showSeeMoreFooter) {
                    FullWidthSeeMoreFooter(
                        isExpanded = showAll,
                        remainingCount = remainingCount,
                        onClick = onToggleShowAll,
                        onDoubleTapCollapse = onDoubleCollapse,
                        testTag = "pos_see_more_${group.partOfSpeech}"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SenseCardContent(
    word: String,
    sense: SenseItem,
    index: Int,
    showUsageNote: Boolean = true,
    showArabicTranslations: Boolean,
    playingKey: String?,
    chipMeanings: Map<String, String>,
    onSpeakSentence: (sentence: String, audioUrl: String?, key: String, accentOverride: Accent?) -> Unit,
    onStopAudio: () -> Unit,
    onChipClick: (String) -> Unit,
    onOpenWord: (String) -> Unit,
    onSpeakChip: ((String) -> Unit)? = null,
    onDoubleCollapse: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(SectionKind.MEANINGS)
    val typo = sectionTypographyFor(AppSectionTypographyKind.MEANINGS)
    val synStyle = semantic.sections.styleFor(SectionKind.SYNONYMS)
    val synTypo = sectionTypographyFor(AppSectionTypographyKind.SYNONYMS)
    val antStyle = semantic.sections.styleFor(SectionKind.ANTONYMS)
    val antTypo = sectionTypographyFor(AppSectionTypographyKind.ANTONYMS)
    val cleanDef = remember(sense.definition) {
        ArabicTextUtils.stripDefinitionMarkers(sense.definition).first.ifBlank { sense.definition }
    }
    val defIsArabic = ArabicTextUtils.containsArabicLetters(cleanDef)
    val rawTranslatedMeaning = sense.definitionArabic?.takeIf { it.isNotBlank() }
    val bareGrammarLabel = rawTranslatedMeaning?.takeIf { ArabicTextUtils.isBareGrammarLabelAr(it) }
    val translatedMeaning = if (bareGrammarLabel != null) null else rawTranslatedMeaning
    val displayUsageLabels = remember(sense.usageLabels, bareGrammarLabel) {
        if (bareGrammarLabel != null && sense.usageLabels.none { it.trim() == bareGrammarLabel.trim() }) {
            sense.usageLabels + bareGrammarLabel.trim()
        } else {
            sense.usageLabels
        }
    }
    val explanationColor = semantic.definitionTranslation
    val appLanguage = LocalAppLanguage.current
    val defPrefix = "def_${sense.partOfSpeech}_${sense.index}"

    Column(
        modifier = Modifier.staggeredFadeSlideIn(index, animationsEnabled),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (displayUsageLabels.isNotEmpty() || sense.spellingVariantLabel != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                displayUsageLabels.forEach { label ->
                    UsageLabelChip(
                        text = LocalizedLabels.usageLabel(label, appLanguage),
                        accentColor = sectionStyle.accent,
                        textStyle = typo.chipEn
                    )
                }
                sense.spellingVariantLabel?.let { variantLabel ->
                    UsageLabelChip(
                        text = LocalizedLabels.usageLabel(variantLabel, appLanguage),
                        accentColor = sectionStyle.accent,
                        textStyle = typo.chipEn
                    )
                }
                sense.otherSpellingWord?.let { otherWord ->
                    InteractiveWordChip(
                        word = otherWord,
                        arabicSubtext = chipMeanings[otherWord.trim().lowercase(Locale.US)],
                        onClick = { onOpenWord(otherWord) },
                        onSpeak = onSpeakChip,
                        onDoubleClick = onDoubleCollapse,
                        accentColor = sectionStyle.accent,
                        termStyle = typo.termEn
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(24.dp),
                shape = CircleShape,
                color = colors.surfaceVariant,
                border = BorderStroke(1.dp, sectionStyle.accent)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${index + 1}",
                        style = typo.chipEn,
                        color = sectionStyle.accent
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!defIsArabic) {
                    if (showArabicTranslations && translatedMeaning != null) {
                        val arDefKey = "${defPrefix}_ar"
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ArabicTranslatedText(
                                    text = translatedMeaning,
                                    isMachineTranslated = sense.definitionArabicIsMachine,
                                    style = typo.arabicPrimary.copy(fontWeight = FontWeight.SemiBold),
                                    color = sectionStyle.accent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sense_arabic_def_${sense.partOfSpeech}_${sense.index}")
                                )
                                SentenceSpeakerButton(
                                    isPlaying = playingKey == arDefKey,
                                    onClick = {
                                        if (playingKey == arDefKey) onStopAudio()
                                        else onSpeakSentence(translatedMeaning, null, arDefKey, Accent.AR)
                                    },
                                    contentDescription = "Pronounce Arabic meaning",
                                    modifier = Modifier.testTag("sense_arabic_def_speaker_${sense.partOfSpeech}_${sense.index}")
                                )
                            }
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = cleanDef,
                                style = typo.explanationEn,
                                color = colors.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            SentenceDualSpeakerButtons(
                                playingKey = playingKey,
                                keyPrefix = defPrefix,
                                onPlayUs = { onSpeakSentence(cleanDef, null, "${defPrefix}_us", Accent.US) },
                                onPlayUk = { onSpeakSentence(cleanDef, null, "${defPrefix}_uk", Accent.UK) },
                                onStop = onStopAudio,
                                onDoubleClick = onDoubleCollapse
                            )
                        }
                    }
                    val expAr = sense.explanationArabic?.takeIf { it.isNotBlank() && it != translatedMeaning }
                    if (showArabicTranslations && expAr != null) {
                        ArabicTranslatedText(
                            text = expAr,
                            isMachineTranslated = true,
                            style = ArabicBodyStyle,
                            color = explanationColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sense_arabic_exp_${sense.partOfSpeech}_${sense.index}")
                        )
                    }
                } else {
                    val arCleanDefKey = "${defPrefix}_ar_def"
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = ArabicTextUtils.isolateBidiTokens(cleanDef),
                                style = typo.arabicPrimary.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            SentenceSpeakerButton(
                                isPlaying = playingKey == arCleanDefKey,
                                onClick = {
                                    if (playingKey == arCleanDefKey) onStopAudio()
                                    else onSpeakSentence(cleanDef, null, arCleanDefKey, Accent.AR)
                                },
                                contentDescription = "Pronounce Arabic definition",
                                modifier = Modifier.testTag("sense_arabic_clean_speaker_${sense.partOfSpeech}_${sense.index}")
                            )
                        }
                    }
                    if (translatedMeaning != null) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = translatedMeaning,
                                    style = typo.termEn,
                                    color = sectionStyle.accent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sense_english_def_${sense.partOfSpeech}_${sense.index}")
                                )
                                SentenceDualSpeakerButtons(
                                    playingKey = playingKey,
                                    keyPrefix = defPrefix,
                                    onPlayUs = { onSpeakSentence(translatedMeaning, null, "${defPrefix}_us", Accent.US) },
                                    onPlayUk = { onSpeakSentence(translatedMeaning, null, "${defPrefix}_uk", Accent.UK) },
                                    onStop = onStopAudio,
                                    onDoubleClick = onDoubleCollapse
                                )
                            }
                        }
                    }
                    val expAr = sense.explanationArabic?.takeIf { it.isNotBlank() && it != cleanDef }
                    if (showArabicTranslations && expAr != null) {
                        ArabicTranslatedText(
                            text = expAr,
                            isMachineTranslated = true,
                            style = ArabicBodyStyle,
                            color = explanationColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sense_arabic_exp_${sense.partOfSpeech}_${sense.index}")
                        )
                    }
                }
                if (showUsageNote && !sense.usageNote.isNullOrBlank()) {
                    Text(
                        text = LocalizedLabels.usageNote(sense.usageNote, appLanguage),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        sense.examples.take(1).forEachIndexed { exIdx, example ->
            val exPrefix = "ex_${sense.partOfSpeech}_${sense.index}_$exIdx"
            val exIsArabic = ArabicTextUtils.containsArabicLetters(example)
            val exTranslation = sense.exampleTranslations[example]?.takeIf { it.isNotBlank() }
            val exAudioUrl = sense.exampleAudioUrls[example]

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, semantic.divider)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (exIsArabic) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = ArabicTextUtils.isolateBidiTokens(example),
                                    style = ArabicBodyStyle,
                                    color = colors.onSurface,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                SentenceSpeakerButton(
                                    isPlaying = playingKey == exPrefix,
                                    onClick = {
                                        if (playingKey == exPrefix) onStopAudio()
                                        else onSpeakSentence(example, exAudioUrl, exPrefix, null)
                                    },
                                    onDoubleClick = onDoubleCollapse,
                                    modifier = Modifier.testTag("speaker_$exPrefix")
                                )
                            }
                        }
                        if (exTranslation != null) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = exTranslation,
                                    style = typo.exampleEn,
                                    color = sectionStyle.accent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("arabic_$exPrefix")
                                )
                            }
                        }
                    } else {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HighlightedEnglishText(
                                    sentence = example,
                                    targetWord = word,
                                    highlightColor = sectionStyle.accent,
                                    textStyle = typo.exampleEn,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                SentenceDualSpeakerButtons(
                                    playingKey = playingKey,
                                    keyPrefix = exPrefix,
                                    onPlayUs = { onSpeakSentence(example, exAudioUrl, "${exPrefix}_us", Accent.US) },
                                    onPlayUk = { onSpeakSentence(example, exAudioUrl, "${exPrefix}_uk", Accent.UK) },
                                    onStop = onStopAudio,
                                    onDoubleClick = onDoubleCollapse
                                )
                            }
                        }

                        if (showArabicTranslations && exTranslation != null) {
                            ArabicTranslatedText(
                                text = exTranslation,
                                isMachineTranslated = sense.exampleIsMachine[example] ?: true,
                                style = ArabicBodyStyle,
                                color = semantic.exampleTranslation,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("arabic_$exPrefix")
                            )
                        }
                    }
                }
            }
        }

        if (sense.synonyms.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = tr("Synonyms", "المترادفات"),
                    style = synTypo.chipEn,
                    color = synStyle.accent
                )
                ChipWrapRow(
                    items = sense.synonyms,
                    chipMeanings = chipMeanings,
                    onChipClick = onChipClick,
                    onSpeak = onSpeakChip,
                    onDoubleClick = onDoubleCollapse,
                    accentColor = synStyle.accent,
                    termStyle = synTypo.termEn
                )
            }
        }
        if (sense.antonyms.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = tr("Antonyms", "الأضداد"),
                    style = antTypo.chipEn,
                    color = antStyle.accent
                )
                ChipWrapRow(
                    items = sense.antonyms,
                    chipMeanings = chipMeanings,
                    onChipClick = onChipClick,
                    onSpeak = onSpeakChip,
                    onDoubleClick = onDoubleCollapse,
                    accentColor = antStyle.accent,
                    termStyle = antTypo.termEn
                )
            }
        }
    }
}

@Composable
internal fun PhrasalIdiomDetailCard(
    item: PhraseDetailItem,
    showArabicTranslations: Boolean,
    playingKey: String?,
    onTapPhrase: () -> Unit,
    onSpeak: (text: String, audioUrl: String?, key: String, accentOverride: Accent?) -> Unit,
    onStop: () -> Unit,
    onDoubleCollapse: (() -> Unit)? = null,
    sectionKind: SectionKind = if (item.isIdiom || item.category == "IDIOM") SectionKind.IDIOMS else SectionKind.PHRASAL_VERBS,
    index: Int = 0
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(sectionKind)
    val typo = sectionTypographyFor(defaultTypographyKindFor(sectionKind))
    val phrasePrefix = "phrasal_${item.phrase.hashCode()}"
    val phraseIsArabic = ArabicTextUtils.containsArabicLetters(item.phrase)
    val appLanguage = LocalAppLanguage.current
    val badgeText = LocalizedLabels.phraseBadge(item.category, item.isIdiom, appLanguage)

    Column(
        modifier = Modifier
            .staggeredFadeSlideIn(index, animationsEnabled)
            .testTag("phrase_detail_${item.phrase.lowercase(Locale.US)}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Idiom / Phrasal term + chip + US/UK speakers beside it
        CompositionLocalProvider(
            LocalLayoutDirection provides if (phraseIsArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(6.dp))
                        .clickableOrDoubleTap(onClick = onTapPhrase, onDoubleClick = onDoubleCollapse)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (phraseIsArabic) ArabicTextUtils.isolateBidiTokens(item.phrase) else item.phrase,
                        style = if (phraseIsArabic) {
                            typo.arabicPrimary.copy(fontWeight = FontWeight.Bold)
                        } else {
                            typo.termEn
                        },
                        color = if (phraseIsArabic) colors.onSurface else sectionStyle.accent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    UsageLabelChip(
                        text = badgeText,
                        accentColor = sectionStyle.accent,
                        textStyle = typo.chipEn
                    )
                }

                if (phraseIsArabic) {
                    SentenceSpeakerButton(
                        isPlaying = playingKey == "${phrasePrefix}_ar",
                        onClick = { onSpeak(item.phrase, null, "${phrasePrefix}_ar", null) },
                        onDoubleClick = onDoubleCollapse
                    )
                } else {
                    SentenceDualSpeakerButtons(
                        playingKey = playingKey,
                        keyPrefix = phrasePrefix,
                        onPlayUs = { onSpeak(item.phrase, null, "${phrasePrefix}_us", Accent.US) },
                        onPlayUk = { onSpeak(item.phrase, null, "${phrasePrefix}_uk", Accent.UK) },
                        onStop = onStop,
                        onDoubleClick = onDoubleCollapse
                    )
                }
            }
        }

        if (!item.grammarStructure.isNullOrBlank()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = LocalizedLabels.formatGrammarStructure(item.grammarStructure, appLanguage),
                    style = typo.formulaOrIpa,
                    color = sectionStyle.accent,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 2. Large Arabic meaning (NotoNaskhArabic, section color) + 3. English explanation (onSurface)
        if (!phraseIsArabic) {
            if (showArabicTranslations && !item.arabicMeaning.isNullOrBlank()) {
                ArabicTranslatedText(
                    text = item.arabicMeaning,
                    isMachineTranslated = item.isArabicMachine,
                    style = typo.arabicPrimary,
                    color = sectionStyle.accent,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (item.englishMeaning.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = item.englishMeaning,
                        style = typo.explanationEn,
                        color = colors.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            if (item.englishMeaning.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = item.englishMeaning,
                        style = typo.termEn,
                        color = sectionStyle.accent,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (showArabicTranslations && !item.arabicMeaning.isNullOrBlank()) {
                ArabicTranslatedText(
                    text = item.arabicMeaning,
                    isMachineTranslated = item.isArabicMachine,
                    style = typo.arabicPrimary,
                    color = sectionStyle.accent,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 4. Real Arabic explanation (ArabicBodyStyle, definitionTranslation)
        if (!item.usageExplanation.isNullOrBlank()) {
            val expIsArabic = ArabicTextUtils.containsArabicLetters(item.usageExplanation)
            if (expIsArabic) {
                ArabicTranslatedText(
                    text = item.usageExplanation,
                    isMachineTranslated = false,
                    style = ArabicBodyStyle,
                    color = semantic.definitionTranslation,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = item.usageExplanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 5. English example with idiom highlighted in section color + US/UK speakers + Arabic example translation underneath
        if (item.example.isNotBlank()) {
            val exPrefix = "phrasal_ex_${item.phrase.hashCode()}"
            val exIsArabic = ArabicTextUtils.containsArabicLetters(item.example)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, semantic.divider)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (exIsArabic) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = ArabicTextUtils.isolateBidiTokens(item.example),
                                    style = ArabicBodyStyle,
                                    color = colors.onSurface,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                SentenceSpeakerButton(
                                    isPlaying = playingKey == "${exPrefix}_ar",
                                    onClick = { onSpeak(item.example, item.exampleAudioUrl, "${exPrefix}_ar", null) },
                                    onDoubleClick = onDoubleCollapse
                                )
                            }
                        }
                    } else {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HighlightedEnglishText(
                                    sentence = item.example,
                                    targetWord = item.phrase,
                                    highlightColor = sectionStyle.accent,
                                    textStyle = typo.exampleEn,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                SentenceDualSpeakerButtons(
                                    playingKey = playingKey,
                                    keyPrefix = exPrefix,
                                    onPlayUs = { onSpeak(item.example, item.exampleAudioUrl, "${exPrefix}_us", Accent.US) },
                                    onPlayUk = { onSpeak(item.example, item.exampleAudioUrl, "${exPrefix}_uk", Accent.UK) },
                                    onStop = onStop,
                                    onDoubleClick = onDoubleCollapse
                                )
                            }
                        }
                    }
                    if (showArabicTranslations && !item.exampleArabic.isNullOrBlank()) {
                        val transIsArabic = ArabicTextUtils.containsArabicLetters(item.exampleArabic)
                        if (transIsArabic) {
                            ArabicTranslatedText(
                                text = item.exampleArabic,
                                isMachineTranslated = false,
                                style = ArabicBodyStyle,
                                color = semantic.exampleTranslation,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = item.exampleArabic,
                                    style = typo.exampleEn,
                                    color = sectionStyle.accent,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun UsefulPhrasesSectionCard(
    phrases: List<PhraseDetailItem>,
    expanded: Boolean,
    onToggle: () -> Unit,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    showArabicTranslations: Boolean,
    playingKey: String?,
    onSpeak: (text: String, audioUrl: String?, key: String, accentOverride: Accent?) -> Unit,
    onStopAudio: () -> Unit,
    onOpenPhrase: (String) -> Unit,
    onDoubleCollapse: (() -> Unit)? = null
) {
    if (phrases.isEmpty()) return
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(SectionKind.EXAMPLES)
    val typo = sectionTypographyFor(AppSectionTypographyKind.USEFUL_PHRASES)
    val visibleItems = if (showAll) phrases else phrases.take(WORD_DETAIL_INITIAL_VISIBLE)

    CollapsibleSectionCard(
        title = "Useful phrases",
        count = phrases.size,
        expanded = expanded,
        onToggle = onToggle,
        onDoubleCollapse = onDoubleCollapse,
        sectionKind = SectionKind.EXAMPLES
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("useful_phrases_section"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            visibleItems.forEachIndexed { idx, item ->
                SharedBilingualItemCard(
                    englishTerm = item.phrase,
                    arabicMeaning = if (showArabicTranslations) item.arabicMeaning else null,
                    accentColor = sectionStyle.accent,
                    typographySpec = typo,
                    badgeText = LocalizedLabels.phraseBadge(item.category, isIdiom = false, LocalAppLanguage.current),
                    englishExplanation = item.englishMeaning.takeIf {
                        it.isNotBlank() && !it.equals(item.phrase, ignoreCase = true)
                    },
                    arabicExplanation = if (showArabicTranslations) item.usageExplanation else null,
                    exampleEnglish = item.example.takeIf {
                        it.isNotBlank() && !it.equals(item.phrase, ignoreCase = true)
                    },
                    exampleArabic = if (showArabicTranslations) item.exampleArabic else null,
                    playingKey = playingKey,
                    termSpeakerKeyPrefix = "up_term_$idx",
                    exampleSpeakerKeyPrefix = "up_ex_$idx",
                    onTapTerm = { onOpenPhrase(item.phrase) },
                    onSpeakUs = { text, key -> onSpeak(text, item.exampleAudioUrl, key, Accent.US) },
                    onSpeakUk = { text, key -> onSpeak(text, item.exampleAudioUrl, key, Accent.UK) },
                    onSpeakArabic = { text, key -> onSpeak(text, null, key, null) },
                    onStopAudio = onStopAudio,
                    onDoubleTap = onDoubleCollapse,
                    highlightTargetInExample = item.phrase,
                    cardTestTag = "useful_phrase_card_$idx",
                    modifier = Modifier.staggeredFadeSlideIn(idx, animationsEnabled)
                )
            }

            if (phrases.size > WORD_DETAIL_INITIAL_VISIBLE) {
                FullWidthSeeMoreFooter(
                    isExpanded = showAll,
                    remainingCount = phrases.size - WORD_DETAIL_INITIAL_VISIBLE,
                    onClick = onToggleShowAll,
                    onDoubleTapCollapse = onDoubleCollapse,
                    testTag = "useful_phrases_see_more"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfusableCard(
    detail: ConfusableWordDetail,
    wordArabicMeaning: String?,
    audioManager: AudioPlayerManager,
    onOpenWord: () -> Unit,
    onDoubleCollapse: (() -> Unit)? = null,
    index: Int = 0
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(SectionKind.CONFUSABLES)
    val typo = sectionTypographyFor(AppSectionTypographyKind.CONFUSABLES)
    val hasUs = audioManager.hasAudioOrCache(detail.word, Accent.US, detail.usAudioUrl)
    val hasUk = audioManager.hasAudioOrCache(detail.word, Accent.UK, detail.ukAudioUrl)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .staggeredFadeSlideIn(index, animationsEnabled),
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, sectionStyle.accent)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(6.dp))
                            .clickableOrDoubleTap(onClick = onOpenWord, onDoubleClick = onDoubleCollapse)
                            .padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, sectionStyle.accent)
                            ) {
                                Text(
                                    text = detail.word,
                                    style = typo.termEn,
                                    color = sectionStyle.accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            if (detail.partOfSpeech.isNotBlank()) {
                                PosBadgeWithArabic(
                                    partOfSpeech = detail.partOfSpeech,
                                    accentColor = sectionStyle.accent
                                )
                            }
                        }
                        if (!wordArabicMeaning.isNullOrBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = ArabicTextUtils.isolateBidiTokens(wordArabicMeaning),
                                    style = ArabicBodyStyle,
                                    color = sectionStyle.accent
                                )
                            }
                        }
                    }

                    CompactWordAudioButtons(
                        hasUsAudio = hasUs,
                        hasUkAudio = hasUk,
                        onPlayUs = {
                            audioManager.playHumanPronunciation(
                                word = detail.word,
                                accent = Accent.US,
                                audioUrl = detail.usAudioUrl,
                                key = "conf_us_${detail.word}"
                            )
                        },
                        onPlayUk = {
                            audioManager.playHumanPronunciation(
                                word = detail.word,
                                accent = Accent.UK,
                                audioUrl = detail.ukAudioUrl,
                                key = "conf_uk_${detail.word}"
                            )
                        },
                        onDoubleClick = onDoubleCollapse
                    )
                }
            }

            if (detail.labels.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    detail.labels.forEach { label ->
                        UsageLabelChip(
                            text = LocalizedLabels.usageLabel(label, LocalAppLanguage.current),
                            accentColor = sectionStyle.accent,
                            textStyle = typo.chipEn
                        )
                    }
                }
            }

            if (detail.shortDefinition.isNotBlank()) {
                if (!detail.shortDefinitionArabic.isNullOrBlank()) {
                    ArabicTranslatedText(
                        text = detail.shortDefinitionArabic,
                        isMachineTranslated = false,
                        style = ArabicBodyStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = sectionStyle.accent,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = detail.shortDefinition,
                        style = typo.explanationEn,
                        color = colors.onSurface
                    )
                }
            }

            if (detail.example.isNotBlank()) {
                HighlightedEnglishText(
                    sentence = detail.example,
                    targetWord = detail.word,
                    highlightColor = sectionStyle.accent,
                    textStyle = typo.exampleEn
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConfusableCategorySection(
    title: String,
    candidates: List<ConfusableCandidate>,
    expanded: Boolean,
    onToggle: () -> Unit,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    onDoubleCollapse: (() -> Unit)?,
    confusableDetails: Map<String, ConfusableWordDetail>,
    chipMeanings: Map<String, String>,
    audioManager: AudioPlayerManager,
    onLoadNeeded: () -> Unit,
    onTapCandidate: (String) -> Unit,
    onSpeakChip: (String) -> Unit
) {
    val semantic = LocalSemanticColors.current
    val sectionStyle = semantic.sections.styleFor(SectionKind.CONFUSABLES)
    val typo = sectionTypographyFor(AppSectionTypographyKind.CONFUSABLES)
    CollapsibleSectionCard(
        title = title,
        count = candidates.size,
        expanded = expanded,
        onToggle = onToggle,
        onDoubleCollapse = onDoubleCollapse,
        sectionKind = SectionKind.CONFUSABLES
    ) {
        LaunchedEffect(expanded) {
            if (expanded) onLoadNeeded()
        }
        val visibleCandidates = if (showAll) candidates else candidates.take(WORD_DETAIL_INITIAL_VISIBLE)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val loadedList = visibleCandidates.mapNotNull { candidate ->
                confusableDetails[candidate.word.lowercase(Locale.US)]
            }
            val unloadedList = visibleCandidates.filter { candidate ->
                confusableDetails[candidate.word.lowercase(Locale.US)] == null
            }
            loadedList.forEachIndexed { idx, detail ->
                ConfusableCard(
                    detail = detail,
                    wordArabicMeaning = chipMeanings[detail.word.trim().lowercase(Locale.US)],
                    audioManager = audioManager,
                    onOpenWord = { onTapCandidate(detail.word) },
                    onDoubleCollapse = onDoubleCollapse,
                    index = idx
                )
            }
            if (unloadedList.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    unloadedList.forEach { candidate ->
                        InteractiveWordChip(
                            word = candidate.word,
                            arabicSubtext = chipMeanings[candidate.word.trim().lowercase(Locale.US)],
                            onClick = { onTapCandidate(candidate.word) },
                            onSpeak = onSpeakChip,
                            onDoubleClick = onDoubleCollapse,
                            accentColor = sectionStyle.accent,
                            termStyle = typo.termEn
                        )
                    }
                }
            }
            if (candidates.size > WORD_DETAIL_INITIAL_VISIBLE) {
                FullWidthSeeMoreFooter(
                    isExpanded = showAll,
                    remainingCount = candidates.size - WORD_DETAIL_INITIAL_VISIBLE,
                    onClick = onToggleShowAll,
                    onDoubleTapCollapse = onDoubleCollapse,
                    testTag = "confusable_see_more_${title.lowercase(Locale.US)}"
                )
            }
        }
    }
}

@Composable
internal fun CollapsibleChipsSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    onDoubleCollapse: (() -> Unit)?,
    items: List<String>,
    chipMeanings: Map<String, String> = emptyMap(),
    highlightedChip: String? = null,
    onChipClick: (String) -> Unit,
    onSpeak: ((String) -> Unit)? = null,
    sectionKind: SectionKind = sectionKindForTitle(title)
) {
    val semantic = LocalSemanticColors.current
    val sectionStyle = semantic.sections.styleFor(sectionKind)
    val typo = sectionTypographyFor(defaultTypographyKindFor(sectionKind))
    val visibleItems = if (showAll) items else items.take(WORD_DETAIL_INITIAL_VISIBLE)
    CollapsibleSectionCard(
        title = title,
        count = items.size,
        expanded = expanded,
        onToggle = onToggle,
        onDoubleCollapse = onDoubleCollapse,
        sectionKind = sectionKind
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ChipWrapRow(
                items = visibleItems,
                chipMeanings = chipMeanings,
                highlightedChip = highlightedChip,
                onChipClick = onChipClick,
                onSpeak = onSpeak,
                onDoubleClick = onDoubleCollapse,
                accentColor = sectionStyle.accent,
                termStyle = typo.termEn
            )
            if (items.size > WORD_DETAIL_INITIAL_VISIBLE) {
                FullWidthSeeMoreFooter(
                    isExpanded = showAll,
                    remainingCount = items.size - WORD_DETAIL_INITIAL_VISIBLE,
                    onClick = onToggleShowAll,
                    onDoubleTapCollapse = onDoubleCollapse,
                    testTag = "chips_see_more_${title.lowercase(Locale.US)}"
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CollapsibleSectionCard(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDoubleCollapse: (() -> Unit)? = null,
    sectionKind: SectionKind = sectionKindForTitle(title),
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(sectionKind)
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .respectfulAnimateContentSize(animationsEnabled),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            semantic.borderWidth,
            if (semantic.isHighContrast) semantic.divider else sectionStyle.accent
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .testTag(
                        "section_header_${
                            title.lowercase(Locale.US)
                                .replace(Regex("[^a-z0-9]+"), "_")
                                .trim('_')
                        }"
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionHeaderWithArabic(
                    englishTitle = title,
                    count = count,
                    titleColor = sectionStyle.accent,
                    sectionKind = sectionKind
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = sectionStyle.accent
                )
            }

            if (expanded) {
                HorizontalDivider(
                    color = if (semantic.isHighContrast) semantic.divider else sectionStyle.accent,
                    thickness = semantic.borderWidth
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (onDoubleCollapse != null) {
                                Modifier.pointerInput(onDoubleCollapse) {
                                    detectTapGestures(onDoubleTap = { onDoubleCollapse() })
                                }
                            } else {
                                Modifier
                            }
                        )
                        .padding(14.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReverseArabicGroupsCard(
    groups: List<ArabicVocalizedGroup>,
    audioManager: AudioPlayerManager,
    onOpenEnglishWord: (String) -> Unit,
    onScrollToSection: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    var showAllMatches by remember(groups) { mutableStateOf(false) }
    val flatTotal = groups.sumOf { it.matches.size }
    val onDoubleCollapse: (() -> Unit)? = if (showAllMatches && flatTotal > WORD_DETAIL_INITIAL_VISIBLE) {
        {
            showAllMatches = false
            onScrollToSection()
        }
    } else {
        null
    }
    val interaction = remember { MutableInteractionSource() }

    val sectionStyle = semantic.sections.styleFor(SectionKind.MEANINGS)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reverse_arabic_groups_card"),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            semantic.borderWidth,
            if (semantic.isHighContrast) semantic.divider else sectionStyle.accent
        )
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (onDoubleCollapse != null) {
                        Modifier.pointerInput(onDoubleCollapse) {
                            detectTapGestures(onDoubleTap = { onDoubleCollapse() })
                        }
                    } else {
                        Modifier
                    }
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeaderWithArabic(
                englishTitle = "English Matches",
                count = flatTotal,
                titleColor = sectionStyle.accent,
                sectionKind = SectionKind.MEANINGS
            )

            var remainingBudget = if (showAllMatches) Int.MAX_VALUE else WORD_DETAIL_INITIAL_VISIBLE
            groups.forEachIndexed { groupIndex, group ->
                if (remainingBudget <= 0) return@forEachIndexed
                val visibleGroupMatches = group.matches.take(remainingBudget)
                remainingBudget -= visibleGroupMatches.size

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reverse_arabic_group_$groupIndex"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = semantic.elevatedSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(semantic.borderWidth, sectionStyle.accent)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = ArabicTextUtils.isolateBidiTokens("${group.vocalizedForm} (${group.matches.size})"),
                                style = ArabicBodyStyle.copy(fontWeight = FontWeight.Bold),
                                color = sectionStyle.accent,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }

                    visibleGroupMatches.forEachIndexed { idx, match ->
                        ReverseArabicMatchRow(
                            match = match,
                            audioManager = audioManager,
                            onOpenEnglishWord = { onOpenEnglishWord(match.englishWord) },
                            onDoubleCollapse = onDoubleCollapse,
                            index = idx
                        )
                    }

                    if (groupIndex < groups.lastIndex && remainingBudget > 0) {
                        HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                    }
                }
            }

            if (flatTotal > WORD_DETAIL_INITIAL_VISIBLE) {
                FullWidthSeeMoreFooter(
                    isExpanded = showAllMatches,
                    remainingCount = flatTotal - WORD_DETAIL_INITIAL_VISIBLE,
                    onClick = {
                        if (showAllMatches) {
                            showAllMatches = false
                            onScrollToSection()
                        } else {
                            showAllMatches = true
                        }
                    },
                    onDoubleTapCollapse = onDoubleCollapse,
                    testTag = "reverse_arabic_see_more"
                )
            }
        }
    }
}

@Composable
private fun ReverseArabicMatchRow(
    match: ReverseEnglishMatch,
    audioManager: AudioPlayerManager,
    onOpenEnglishWord: () -> Unit,
    onDoubleCollapse: (() -> Unit)? = null,
    index: Int = 0
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(SectionKind.MEANINGS)
    val typo = sectionTypographyFor(AppSectionTypographyKind.MEANINGS)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .staggeredFadeSlideIn(index, animationsEnabled)
            .clip(RoundedCornerShape(10.dp))
            .clickableOrDoubleTap(onClick = onOpenEnglishWord, onDoubleClick = onDoubleCollapse)
            .testTag("reverse_match_${match.englishWord}"),
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = match.englishWord,
                            style = typo.termEn,
                            color = sectionStyle.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (match.partOfSpeech.isNotBlank()) {
                            PosBadgeWithArabic(
                                partOfSpeech = match.partOfSpeech,
                                accentColor = sectionStyle.accent
                            )
                        }
                    }

                    CompactWordAudioButtons(
                        hasUsAudio = true,
                        hasUkAudio = true,
                        onPlayUs = {
                            audioManager.playHumanPronunciation(
                                word = match.englishWord,
                                accent = Accent.US,
                                audioUrl = match.usAudioUrl,
                                key = "rev_us_${match.englishWord}"
                            )
                        },
                        onPlayUk = {
                            audioManager.playHumanPronunciation(
                                word = match.englishWord,
                                accent = Accent.UK,
                                audioUrl = match.ukAudioUrl,
                                key = "rev_uk_${match.englishWord}"
                            )
                        },
                        onDoubleClick = onDoubleCollapse
                    )
                }
            }

            if (match.englishDefinition.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = match.englishDefinition,
                        style = typo.explanationEn,
                        color = colors.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VerbFormsSection(
    verbForms: List<com.example.domain.model.VerbFormDetail>,
    expanded: Boolean,
    onToggle: () -> Unit,
    showArabicTranslations: Boolean,
    playingKey: String?,
    onSpeak: (String, String?, String, Accent?) -> Unit,
    onStopAudio: () -> Unit,
    onOpenWord: (String) -> Unit,
    extraWordForms: List<WordFormItem> = emptyList(),
    posList: List<String> = emptyList(),
    onDoubleCollapse: (() -> Unit)? = null
) {
    if (verbForms.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(SectionKind.VERB_FORMS)
    val typo = sectionTypographyFor(AppSectionTypographyKind.VERB_FORMS)
    val cleanedExtraForms = remember(extraWordForms, verbForms, posList) {
        val existingWords = verbForms.mapTo(HashSet()) { it.wordForm.trim().lowercase(Locale.US) }
        WordFormTagMapper.normalizeForms(extraWordForms, posList)
            .filter { it.form.trim().lowercase(Locale.US) !in existingWords }
    }
    CollapsibleSectionCard(
        title = "Verb forms",
        count = verbForms.size + cleanedExtraForms.size,
        expanded = expanded,
        onToggle = onToggle,
        onDoubleCollapse = onDoubleCollapse,
        sectionKind = SectionKind.VERB_FORMS
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("verb_forms_section"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            verbForms.forEachIndexed { idx, form ->
                val formKey = "vf_${form.formName}_${form.wordForm}"
                val cardInteraction = remember(formKey) { MutableInteractionSource() }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredFadeSlideIn(idx, animationsEnabled)
                        .pressableScale(cardInteraction, animationsEnabled)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = cardInteraction,
                            indication = null,
                            onClick = { onOpenWord(form.wordForm) }
                        )
                        .testTag("verb_form_${form.wordForm}"),
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        semantic.borderWidth,
                        if (semantic.isHighContrast) semantic.divider else sectionStyle.accent
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${form.formName}: ${form.wordForm}",
                                    style = typo.termEn,
                                    color = sectionStyle.accent,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                SentenceSpeakerButton(
                                    isPlaying = playingKey == formKey,
                                    onClick = {
                                        if (playingKey == formKey) onStopAudio()
                                        else onSpeak(form.wordForm, form.audioUrl, formKey, Accent.US)
                                    },
                                    modifier = Modifier.testTag("speak_vf_${form.wordForm}")
                                )
                            }
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = ArabicTextUtils.isolateBidiTokens("${form.formNameArabic} — ${form.arabicMeaning}"),
                                style = typo.arabicPrimary,
                                color = sectionStyle.accent,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (form.exampleSentence.isNotBlank()) {
                            val exPrefix = "${formKey}_ex"
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = form.exampleSentence,
                                        style = typo.exampleEn,
                                        color = colors.onSurface,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    SentenceDualSpeakerButtons(
                                        playingKey = playingKey,
                                        keyPrefix = exPrefix,
                                        onPlayUs = { onSpeak(form.exampleSentence, form.audioUrl, "${exPrefix}_us", Accent.US) },
                                        onPlayUk = { onSpeak(form.exampleSentence, form.audioUrl, "${exPrefix}_uk", Accent.UK) },
                                        onStop = onStopAudio
                                    )
                                }
                            }
                            if (showArabicTranslations && form.sentenceTranslation.isNotBlank()) {
                                ArabicTranslatedText(
                                    text = form.sentenceTranslation,
                                    isMachineTranslated = false,
                                    style = ArabicBodyStyle,
                                    color = semantic.exampleTranslation,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("trans_vf_${form.wordForm}")
                                )
                            }
                        }
                    }
                }
            }

            if (cleanedExtraForms.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("verb_extra_word_forms"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cleanedExtraForms.forEach { formItem ->
                        val labelAr = formItem.labelArabic.ifBlank { StaticLabels.arabicFor(formItem.label) }
                        Surface(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenWord(formItem.form) },
                            color = colors.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, sectionStyle.accent)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = formItem.form,
                                        style = typo.termEn,
                                        color = sectionStyle.accent
                                    )
                                    if (formItem.label.isNotBlank()) {
                                        Text(
                                            text = formItem.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant
                                        )
                                    }
                                }
                                if (labelAr.isNotBlank()) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                        Text(
                                            text = labelAr,
                                            style = ArabicSublineStyle,
                                            color = semantic.definitionTranslation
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

@Composable
internal fun ColloquialArabicSectionCard(
    variants: List<ColloquialArabicVariant>,
    expanded: Boolean,
    onToggle: () -> Unit,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    showArabicTranslations: Boolean,
    playingKey: String?,
    onSpeak: (text: String, audioUrl: String?, key: String, accentOverride: Accent?) -> Unit,
    onStopAudio: () -> Unit,
    onOpenWord: (String) -> Unit,
    onDoubleCollapse: (() -> Unit)? = null
) {
    if (variants.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val sectionStyle = semantic.sections.styleFor(SectionKind.IDIOMS)
    val typo = sectionTypographyFor(AppSectionTypographyKind.COLLOQUIAL)
    val egyptianVariants = remember(variants) {
        variants.filter { it.dialect.equals("egyptian", ignoreCase = true) || it.dialect.isBlank() }
    }
    val otherVariants = remember(variants) {
        variants.filter { !it.dialect.equals("egyptian", ignoreCase = true) && it.dialect.isNotBlank() }
    }
    val cap = if (showAll) Int.MAX_VALUE else WORD_DETAIL_INITIAL_VISIBLE
    val visibleEgyptian = egyptianVariants.take(cap)
    val remainingBudget = (cap - visibleEgyptian.size).coerceAtLeast(0)
    val visibleOther = otherVariants.take(remainingBudget)

    CollapsibleSectionCard(
        title = "Colloquial Arabic",
        count = variants.size,
        expanded = expanded,
        onToggle = onToggle,
        onDoubleCollapse = onDoubleCollapse,
        sectionKind = SectionKind.IDIOMS
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("colloquial_arabic_section"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (visibleEgyptian.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Egyptian Arabic",
                        style = typo.termEn,
                        color = sectionStyle.accent
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = StaticLabels.arabicFor("egyptian arabic"),
                            style = ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                            color = sectionStyle.accent
                        )
                    }
                }
                visibleEgyptian.forEachIndexed { idx, variant ->
                    ColloquialVariantCard(
                        variant = variant,
                        keyPrefix = "colloq_eg_$idx",
                        showArabicTranslations = showArabicTranslations,
                        playingKey = playingKey,
                        onSpeak = onSpeak,
                        onStopAudio = onStopAudio,
                        onOpenWord = onOpenWord,
                        onDoubleCollapse = onDoubleCollapse,
                        index = idx
                    )
                }
            }

            if (visibleOther.isNotEmpty()) {
                if (visibleEgyptian.isNotEmpty()) {
                    HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("colloquial_levantine_gulf_header"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Levantine & Gulf",
                        style = typo.termEn,
                        color = sectionStyle.accent
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = StaticLabels.arabicFor("levantine & gulf"),
                            style = ArabicSublineStyle,
                            color = sectionStyle.accent
                        )
                    }
                }
                visibleOther.forEachIndexed { idx, variant ->
                    ColloquialVariantCard(
                        variant = variant,
                        keyPrefix = "colloq_other_$idx",
                        showArabicTranslations = showArabicTranslations,
                        playingKey = playingKey,
                        onSpeak = onSpeak,
                        onStopAudio = onStopAudio,
                        onOpenWord = onOpenWord,
                        onDoubleCollapse = onDoubleCollapse,
                        index = idx
                    )
                }
            }

            if (variants.size > WORD_DETAIL_INITIAL_VISIBLE) {
                FullWidthSeeMoreFooter(
                    isExpanded = showAll,
                    remainingCount = variants.size - WORD_DETAIL_INITIAL_VISIBLE,
                    onClick = onToggleShowAll,
                    onDoubleTapCollapse = onDoubleCollapse,
                    testTag = "colloquial_see_more"
                )
            }
        }
    }
}

@Composable
private fun ColloquialVariantCard(
    variant: ColloquialArabicVariant,
    keyPrefix: String,
    showArabicTranslations: Boolean,
    playingKey: String?,
    onSpeak: (text: String, audioUrl: String?, key: String, accentOverride: Accent?) -> Unit,
    onStopAudio: () -> Unit,
    onOpenWord: (String) -> Unit,
    onDoubleCollapse: (() -> Unit)?,
    index: Int = 0
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(SectionKind.IDIOMS)
    val typo = sectionTypographyFor(AppSectionTypographyKind.COLLOQUIAL)
    val cardInteraction = remember(keyPrefix) { MutableInteractionSource() }
    val dialectLabel = LocalizedLabels.usageLabel(variant.dialect.ifBlank { "egyptian" }, LocalAppLanguage.current)
    val wordSpeakKey = "${keyPrefix}_word_ar"
    val exArSpeakKey = "${keyPrefix}_ex_ar"
    val exEnPrefix = "${keyPrefix}_ex_en"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .staggeredFadeSlideIn(index, animationsEnabled)
            .pressableScale(cardInteraction, animationsEnabled)
            .testTag("colloquial_card_${variant.arabicNormalized.ifBlank { keyPrefix }}"),
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, sectionStyle.accent)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickableOrDoubleTap(
                                onClick = { onOpenWord(variant.arabic) },
                                onDoubleClick = onDoubleCollapse
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = ArabicTextUtils.isolateBidiTokens(variant.arabic),
                            style = typo.arabicPrimary,
                            color = sectionStyle.accent,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        UsageLabelChip(
                            text = dialectLabel,
                            accentColor = sectionStyle.accent,
                            textStyle = typo.chipEn
                        )
                        if (variant.partOfSpeech.isNotBlank()) {
                            PosBadgeWithArabic(
                                partOfSpeech = variant.partOfSpeech,
                                accentColor = sectionStyle.accent
                            )
                        }
                    }

                    SentenceSpeakerButton(
                        isPlaying = playingKey == wordSpeakKey,
                        onClick = {
                            if (playingKey == wordSpeakKey) onStopAudio()
                            else onSpeak(variant.arabic, null, wordSpeakKey, null)
                        },
                        onDoubleClick = onDoubleCollapse,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("speak_${keyPrefix}_word")
                    )
                }
            }

            if (variant.glossEn.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = variant.glossEn,
                        style = typo.explanationEn,
                        color = colors.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (variant.msaEquivalent.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickableOrDoubleTap(
                                onClick = { onOpenWord(variant.msaEquivalent) },
                                onDoubleClick = onDoubleCollapse
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "الفصحى:",
                            style = ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = ArabicTextUtils.isolateBidiTokens(variant.msaEquivalent),
                            style = ArabicBodyStyle,
                            color = sectionStyle.accent
                        )
                    }
                }
            }

            if (variant.exampleAr.isNotBlank() || variant.exampleEn.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (variant.exampleAr.isNotBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = ArabicTextUtils.isolateBidiTokens(variant.exampleAr),
                                        style = ArabicBodyStyle,
                                        color = semantic.exampleTranslation,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    SentenceSpeakerButton(
                                        isPlaying = playingKey == exArSpeakKey,
                                        onClick = {
                                            if (playingKey == exArSpeakKey) onStopAudio()
                                            else onSpeak(variant.exampleAr, null, exArSpeakKey, null)
                                        },
                                        onDoubleClick = onDoubleCollapse,
                                        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    )
                                }
                            }
                        }
                        if (showArabicTranslations && variant.exampleEn.isNotBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = variant.exampleEn,
                                        style = typo.exampleEn,
                                        color = colors.onSurface,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    SentenceDualSpeakerButtons(
                                        playingKey = playingKey,
                                        keyPrefix = exEnPrefix,
                                        onPlayUs = { onSpeak(variant.exampleEn, null, "${exEnPrefix}_us", Accent.US) },
                                        onPlayUk = { onSpeak(variant.exampleEn, null, "${exEnPrefix}_uk", Accent.UK) },
                                        onStop = onStopAudio,
                                        onDoubleClick = onDoubleCollapse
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

@Composable
internal fun InformalSlangSectionCard(
    items: List<InformalSlangItem>,
    expanded: Boolean,
    onToggle: () -> Unit,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    showArabicTranslations: Boolean,
    playingKey: String?,
    onSpeak: (text: String, audioUrl: String?, key: String, accentOverride: Accent?) -> Unit,
    onStopAudio: () -> Unit,
    onOpenWord: (String) -> Unit,
    onDoubleCollapse: (() -> Unit)? = null
) {
    if (items.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(SectionKind.PHRASAL_VERBS)
    val typo = sectionTypographyFor(AppSectionTypographyKind.SLANG)
    val visibleItems = if (showAll) items else items.take(WORD_DETAIL_INITIAL_VISIBLE)

    CollapsibleSectionCard(
        title = "Informal / Slang",
        count = items.size,
        expanded = expanded,
        onToggle = onToggle,
        onDoubleCollapse = onDoubleCollapse,
        sectionKind = SectionKind.PHRASAL_VERBS
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("informal_slang_section"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            visibleItems.forEachIndexed { idx, item ->
                val termPrefix = "slang_term_$idx"
                val exPrefix = "slang_ex_$idx"
                val slangInteraction = remember(termPrefix) { MutableInteractionSource() }
                val registerText = LocalizedLabels.usageLabel(
                    item.registerLabel.ifBlank { "informal" },
                    LocalAppLanguage.current
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredFadeSlideIn(idx, animationsEnabled)
                        .pressableScale(slangInteraction, animationsEnabled)
                        .testTag("slang_card_${item.term.lowercase(Locale.US)}"),
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, sectionStyle.accent)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickableOrDoubleTap(
                                            onClick = { onOpenWord(item.term) },
                                            onDoubleClick = onDoubleCollapse
                                        )
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = item.term,
                                        style = typo.termEn,
                                        color = sectionStyle.accent,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    UsageLabelChip(
                                        text = registerText,
                                        accentColor = sectionStyle.accent,
                                        textStyle = typo.chipEn
                                    )
                                    if (item.partOfSpeech.isNotBlank()) {
                                        PosBadgeWithArabic(
                                            partOfSpeech = item.partOfSpeech,
                                            accentColor = sectionStyle.accent
                                        )
                                    }
                                }
                                SentenceDualSpeakerButtons(
                                    playingKey = playingKey,
                                    keyPrefix = termPrefix,
                                    onPlayUs = { onSpeak(item.term, null, "${termPrefix}_us", Accent.US) },
                                    onPlayUk = { onSpeak(item.term, null, "${termPrefix}_uk", Accent.UK) },
                                    onStop = onStopAudio,
                                    onDoubleClick = onDoubleCollapse
                                )
                            }
                        }

                        if (showArabicTranslations && item.arabicMeaning.isNotBlank()) {
                            ArabicTranslatedText(
                                text = item.arabicMeaning,
                                isMachineTranslated = false,
                                style = typo.arabicPrimary.copy(fontWeight = FontWeight.SemiBold),
                                color = sectionStyle.accent,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (item.exampleEn.isNotBlank() || item.exampleAr.isNotBlank()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, semantic.divider)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (item.exampleEn.isNotBlank()) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                HighlightedEnglishText(
                                                    sentence = item.exampleEn,
                                                    targetWord = item.term,
                                                    highlightColor = sectionStyle.accent,
                                                    textStyle = typo.exampleEn,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                SentenceDualSpeakerButtons(
                                                    playingKey = playingKey,
                                                    keyPrefix = exPrefix,
                                                    onPlayUs = { onSpeak(item.exampleEn, null, "${exPrefix}_us", Accent.US) },
                                                    onPlayUk = { onSpeak(item.exampleEn, null, "${exPrefix}_uk", Accent.UK) },
                                                    onStop = onStopAudio,
                                                    onDoubleClick = onDoubleCollapse
                                                )
                                            }
                                        }
                                    }
                                    if (showArabicTranslations && item.exampleAr.isNotBlank()) {
                                        ArabicTranslatedText(
                                            text = item.exampleAr,
                                            isMachineTranslated = false,
                                            style = ArabicBodyStyle,
                                            color = semantic.exampleTranslation,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (items.size > WORD_DETAIL_INITIAL_VISIBLE) {
                FullWidthSeeMoreFooter(
                    isExpanded = showAll,
                    remainingCount = items.size - WORD_DETAIL_INITIAL_VISIBLE,
                    onClick = onToggleShowAll,
                    onDoubleTapCollapse = onDoubleCollapse,
                    testTag = "slang_see_more"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompoundWordHeaderCard(
    info: CompoundWordInfo,
    audioManager: AudioPlayerManager,
    showArabicTranslations: Boolean,
    playingKey: String?,
    onOpenWord: (String) -> Unit,
    onStopAudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val sectionStyle = semantic.sections.styleFor(SectionKind.IDIOMS)
    val typo = sectionTypographyFor(AppSectionTypographyKind.IDIOMS)
    val explanationColor = semantic.definitionTranslation

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("compound_word_header_card"),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            semantic.borderWidth,
            if (semantic.isHighContrast) semantic.divider else sectionStyle.accent
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = sectionStyle.accent,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = listOfNotNull(
                            info.category.takeIf { it.isNotBlank() },
                            info.categoryAr.takeIf { it.isNotBlank() }
                        ).joinToString(" • "),
                        style = typo.chipEn,
                        color = semantic.onSectionAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (info.formula.isNotBlank()) {
                    val formulaText = listOfNotNull(
                        info.formula,
                        info.formulaAr.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                    UsageLabelChip(
                        text = formulaText,
                        accentColor = sectionStyle.accent,
                        textStyle = typo.formulaOrIpa
                    )
                }
            }

            if (info.variants.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Variants • ${StaticLabels.arabicFor("variants")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        info.variants.forEach { variant ->
                            UsageLabelChip(
                                text = variant,
                                accentColor = sectionStyle.accent,
                                textStyle = typo.chipEn
                            )
                        }
                    }
                }
            }

            if (info.parts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Parts • ${StaticLabels.arabicFor("parts")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compound_parts_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        info.parts.forEach { part ->
                            Surface(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenWord(part.text) }
                                    .testTag("compound_part_${part.text.lowercase(Locale.US)}"),
                                color = colors.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, sectionStyle.accent)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = part.text,
                                            style = typo.termEn,
                                            color = sectionStyle.accent
                                        )
                                        if (part.role.isNotBlank()) {
                                            Text(
                                                text = part.role,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (showArabicTranslations && part.arabicMeaning.isNotBlank()) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                            Text(
                                                text = ArabicTextUtils.isolateBidiTokens(part.arabicMeaning),
                                                style = ArabicSublineStyle,
                                                color = explanationColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showArabicTranslations && info.arabicMeaning.isNotBlank()) {
                ArabicTranslatedText(
                    text = info.arabicMeaning,
                    isMachineTranslated = false,
                    style = typo.arabicPrimary.copy(fontWeight = FontWeight.SemiBold),
                    color = sectionStyle.accent,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (info.englishDefinition.isNotBlank()) {
                val defPrefix = "comp_def_${info.word.hashCode()}"
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = info.englishDefinition,
                            style = typo.explanationEn,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        SentenceDualSpeakerButtons(
                            playingKey = playingKey,
                            keyPrefix = defPrefix,
                            onPlayUs = {
                                audioManager.playSentenceAudio(
                                    sentence = info.englishDefinition,
                                    audioUrl = null,
                                    key = "${defPrefix}_us",
                                    accentOverride = Accent.US
                                )
                            },
                            onPlayUk = {
                                audioManager.playSentenceAudio(
                                    sentence = info.englishDefinition,
                                    audioUrl = null,
                                    key = "${defPrefix}_uk",
                                    accentOverride = Accent.UK
                                )
                            },
                            onStop = onStopAudio
                        )
                    }
                }
            }

            if (showArabicTranslations && info.explanationArabic.isNotBlank() && info.explanationArabic != info.arabicMeaning) {
                ArabicTranslatedText(
                    text = info.explanationArabic,
                    isMachineTranslated = false,
                    style = ArabicBodyStyle,
                    color = explanationColor,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (info.example.isNotBlank()) {
                val exPrefix = "comp_ex_${info.word.hashCode()}"
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, semantic.divider)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HighlightedEnglishText(
                                    sentence = info.example,
                                    targetWord = info.word,
                                    highlightColor = sectionStyle.accent,
                                    textStyle = typo.exampleEn,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                SentenceDualSpeakerButtons(
                                    playingKey = playingKey,
                                    keyPrefix = exPrefix,
                                    onPlayUs = {
                                        audioManager.playSentenceAudio(
                                            sentence = info.example,
                                            audioUrl = null,
                                            key = "${exPrefix}_us",
                                            accentOverride = Accent.US
                                        )
                                    },
                                    onPlayUk = {
                                        audioManager.playSentenceAudio(
                                            sentence = info.example,
                                            audioUrl = null,
                                            key = "${exPrefix}_uk",
                                            accentOverride = Accent.UK
                                        )
                                    },
                                    onStop = onStopAudio
                                )
                            }
                        }
                        if (showArabicTranslations && info.exampleArabic.isNotBlank()) {
                            ArabicTranslatedText(
                                text = info.exampleArabic,
                                isMachineTranslated = false,
                                style = ArabicBodyStyle,
                                color = semantic.exampleTranslation,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompoundCategorySection(
    title: String,
    items: List<CompoundSummaryItem>,
    expanded: Boolean,
    onToggle: () -> Unit,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    onDoubleCollapse: (() -> Unit)?,
    showArabicTranslations: Boolean,
    audioManager: AudioPlayerManager,
    onOpenCompound: (String) -> Unit,
    sectionKind: SectionKind,
    testTagPrefix: String
) {
    if (items.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(sectionKind)
    val typo = sectionTypographyFor(defaultTypographyKindFor(sectionKind))
    val visibleItems = if (showAll) items else items.take(WORD_DETAIL_INITIAL_VISIBLE)
    val explanationColor = if (semantic.arabicText != sectionStyle.accent) {
        semantic.arabicText
    } else {
        colors.onSurfaceVariant
    }

    CollapsibleSectionCard(
        title = title,
        count = items.size,
        expanded = expanded,
        onToggle = onToggle,
        onDoubleCollapse = onDoubleCollapse,
        sectionKind = sectionKind
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_section"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            visibleItems.forEachIndexed { idx, item ->
                val interaction = remember("${testTagPrefix}_${item.word}") { MutableInteractionSource() }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredFadeSlideIn(idx, animationsEnabled)
                        .pressableScale(interaction, animationsEnabled)
                        .clip(RoundedCornerShape(12.dp))
                        .clickableOrDoubleTap(
                            onClick = { onOpenCompound(item.word) },
                            onDoubleClick = onDoubleCollapse
                        )
                        .testTag("${testTagPrefix}_item_${item.word.lowercase(Locale.US)}"),
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, sectionStyle.accent)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = item.word,
                                    style = typo.termEn,
                                    color = sectionStyle.accent,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                CompactWordAudioButtons(
                                    hasUsAudio = true,
                                    hasUkAudio = true,
                                    onPlayUs = {
                                        audioManager.playSentenceAudio(
                                            sentence = item.word,
                                            audioUrl = null,
                                            key = "${testTagPrefix}_us_${item.word}",
                                            accentOverride = Accent.US
                                        )
                                    },
                                    onPlayUk = {
                                        audioManager.playSentenceAudio(
                                            sentence = item.word,
                                            audioUrl = null,
                                            key = "${testTagPrefix}_uk_${item.word}",
                                            accentOverride = Accent.UK
                                        )
                                    },
                                    onDoubleClick = onDoubleCollapse
                                )
                            }
                        }
                        if (showArabicTranslations && item.arabicMeaning.isNotBlank()) {
                            ArabicTranslatedText(
                                text = item.arabicMeaning,
                                isMachineTranslated = false,
                                style = typo.arabicPrimary,
                                color = explanationColor,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (item.englishDefinition.isNotBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = item.englishDefinition,
                                    style = typo.explanationEn,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
            if (items.size > WORD_DETAIL_INITIAL_VISIBLE) {
                FullWidthSeeMoreFooter(
                    isExpanded = showAll,
                    remainingCount = items.size - WORD_DETAIL_INITIAL_VISIBLE,
                    onClick = onToggleShowAll,
                    onDoubleTapCollapse = onDoubleCollapse,
                    testTag = "${testTagPrefix}_see_more"
                )
            }
        }
    }
}

@Composable
internal fun RelatedTermsSectionCard(
    relatedTerms: List<RelatedTermItem>,
    relatedWords: List<String>,
    expanded: Boolean,
    onToggle: () -> Unit,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    onDoubleCollapse: (() -> Unit)?,
    showArabicTranslations: Boolean,
    playingKey: String?,
    chipMeanings: Map<String, String>,
    onOpenWord: (String) -> Unit,
    onChipClick: (String) -> Unit,
    onSpeak: (text: String, audioUrl: String?, key: String, accentOverride: Accent?) -> Unit,
    onStopAudio: () -> Unit,
    onSpeakChip: ((String) -> Unit)?
) {
    val detailedKeys = remember(relatedTerms) {
        relatedTerms.mapTo(HashSet()) { it.term.trim().lowercase(Locale.US) }
    }
    val remainingChips = remember(relatedWords, detailedKeys) {
        relatedWords.filter { it.trim().lowercase(Locale.US) !in detailedKeys }
    }
    val totalCount = relatedTerms.size + remainingChips.size
    if (totalCount == 0) return

    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val sectionStyle = semantic.sections.styleFor(SectionKind.WORD_FAMILY)
    val typo = sectionTypographyFor(AppSectionTypographyKind.WORD_FAMILY)
    val visibleTerms = if (showAll) relatedTerms else relatedTerms.take(WORD_DETAIL_INITIAL_VISIBLE)
    val chipBudget = if (showAll) Int.MAX_VALUE else (WORD_DETAIL_INITIAL_VISIBLE - visibleTerms.size).coerceAtLeast(0)
    val visibleChips = remainingChips.take(chipBudget)

    CollapsibleSectionCard(
        title = "Related Terms",
        count = totalCount,
        expanded = expanded,
        onToggle = onToggle,
        onDoubleCollapse = onDoubleCollapse,
        sectionKind = SectionKind.WORD_FAMILY
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("related_terms_section"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            visibleTerms.forEachIndexed { idx, item ->
                val termIsArabic = ArabicTextUtils.containsArabicLetters(item.term)
                val termKey = "rel_term_$idx"
                val cardInteraction = remember(termKey) { MutableInteractionSource() }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staggeredFadeSlideIn(idx, animationsEnabled)
                        .pressableScale(cardInteraction, animationsEnabled)
                        .clip(RoundedCornerShape(12.dp))
                        .clickableOrDoubleTap(
                            onClick = { onOpenWord(item.term) },
                            onDoubleClick = onDoubleCollapse
                        )
                        .testTag("related_term_${item.term.lowercase(Locale.US)}"),
                    color = colors.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, sectionStyle.accent)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompositionLocalProvider(
                            LocalLayoutDirection provides if (termIsArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (termIsArabic) ArabicTextUtils.isolateBidiTokens(item.term) else item.term,
                                    style = if (termIsArabic) typo.arabicPrimary.copy(fontWeight = FontWeight.Bold) else typo.termEn,
                                    color = sectionStyle.accent,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (item.partOfSpeech.isNotBlank()) {
                                    PosBadgeWithArabic(
                                        partOfSpeech = item.partOfSpeech,
                                        accentColor = sectionStyle.accent
                                    )
                                }
                                if (termIsArabic) {
                                    SentenceSpeakerButton(
                                        isPlaying = playingKey == "${termKey}_ar",
                                        onClick = {
                                            if (playingKey == "${termKey}_ar") onStopAudio()
                                            else onSpeak(item.term, null, "${termKey}_ar", null)
                                        },
                                        onDoubleClick = onDoubleCollapse
                                    )
                                } else {
                                    SentenceDualSpeakerButtons(
                                        playingKey = playingKey,
                                        keyPrefix = termKey,
                                        onPlayUs = { onSpeak(item.term, null, "${termKey}_us", Accent.US) },
                                        onPlayUk = { onSpeak(item.term, null, "${termKey}_uk", Accent.UK) },
                                        onStop = onStopAudio,
                                        onDoubleClick = onDoubleCollapse
                                    )
                                }
                            }
                        }

                        if (showArabicTranslations && item.arabicMeaning.isNotBlank()) {
                            ArabicTranslatedText(
                                text = item.arabicMeaning,
                                isMachineTranslated = false,
                                style = typo.arabicPrimary,
                                color = sectionStyle.accent,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (item.englishDefinition.isNotBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = item.englishDefinition,
                                    style = typo.explanationEn,
                                    color = colors.onSurface,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (item.example.isNotBlank()) {
                            val exPrefix = "${termKey}_ex"
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.surface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, semantic.divider)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            HighlightedEnglishText(
                                                sentence = item.example,
                                                targetWord = item.term,
                                                highlightColor = sectionStyle.accent,
                                                textStyle = typo.exampleEn,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            SentenceDualSpeakerButtons(
                                                playingKey = playingKey,
                                                keyPrefix = exPrefix,
                                                onPlayUs = { onSpeak(item.example, null, "${exPrefix}_us", Accent.US) },
                                                onPlayUk = { onSpeak(item.example, null, "${exPrefix}_uk", Accent.UK) },
                                                onStop = onStopAudio,
                                                onDoubleClick = onDoubleCollapse
                                            )
                                        }
                                    }
                                    if (showArabicTranslations && item.exampleArabic.isNotBlank()) {
                                        ArabicTranslatedText(
                                            text = item.exampleArabic,
                                            isMachineTranslated = false,
                                            style = ArabicBodyStyle,
                                            color = semantic.exampleTranslation,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (visibleChips.isNotEmpty()) {
                ChipWrapRow(
                    items = visibleChips,
                    chipMeanings = chipMeanings,
                    onChipClick = onChipClick,
                    onSpeak = onSpeakChip,
                    onDoubleClick = onDoubleCollapse,
                    accentColor = sectionStyle.accent,
                    termStyle = typo.termEn
                )
            }

            if (totalCount > WORD_DETAIL_INITIAL_VISIBLE) {
                FullWidthSeeMoreFooter(
                    isExpanded = showAll,
                    remainingCount = totalCount - WORD_DETAIL_INITIAL_VISIBLE,
                    onClick = onToggleShowAll,
                    onDoubleTapCollapse = onDoubleCollapse,
                    testTag = "related_terms_see_more"
                )
            }
        }
    }
}



