package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.Accent
import com.example.core.AppLanguage
import com.example.core.ArabicDiacritizer
import com.example.core.ArabicTextUtils
import com.example.core.AudioPlayerManager
import com.example.core.AudioSpeedOptions
import com.example.core.LinguisticRanker
import com.example.core.LocalAppLanguage
import com.example.core.OfflinePackState
import com.example.core.StaticLabels
import com.example.core.tr
import com.example.domain.model.InstantTranslationResult
import com.example.domain.model.LanguageDirection
import com.example.domain.model.PhraseSheetData
import com.example.domain.model.SearchSuggestion
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import com.example.ui.theme.AppSectionTypographyKind
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicHeadingStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.PhoneticMonoStyle
import com.example.ui.theme.SectionKind
import com.example.ui.theme.SectionTypographySpec
import com.example.ui.theme.adaptiveTextStyle
import com.example.ui.theme.pressableScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.sectionTypographyFor
import java.util.Locale

fun sectionIconFor(kind: SectionKind): ImageVector = when (kind) {
    SectionKind.MEANINGS -> AppIcons.MenuBook
    SectionKind.VERB_FORMS -> AppIcons.ConjugationBolt
    SectionKind.SYNONYMS -> AppIcons.EqualCheck
    SectionKind.ANTONYMS -> AppIcons.CompareArrows
    SectionKind.PHRASAL_VERBS -> AppIcons.AutoMerge
    SectionKind.IDIOMS -> AppIcons.Lightbulb
    SectionKind.COLLOCATIONS -> AppIcons.LinkChain
    SectionKind.CONFUSABLES -> AppIcons.VisibilityEye
    SectionKind.WORD_FAMILY -> AppIcons.WordTree
    SectionKind.EXAMPLES -> AppIcons.FormatQuote
}

fun sectionKindForTitle(title: String): SectionKind = when (title.trim().lowercase(Locale.US)) {
    "meanings", "translation", "english matches" -> SectionKind.MEANINGS
    "verb forms" -> SectionKind.VERB_FORMS
    "synonyms" -> SectionKind.SYNONYMS
    "antonyms" -> SectionKind.ANTONYMS
    "phrasal verbs" -> SectionKind.PHRASAL_VERBS
    "idioms & expressions", "idioms", "compound expressions", "phrases" -> SectionKind.IDIOMS
    "useful phrases" -> SectionKind.EXAMPLES
    "collocations" -> SectionKind.COLLOCATIONS
    "homophones", "look-alike words", "sound-alike words" -> SectionKind.CONFUSABLES
    "word family", "related terms", "words in sentence" -> SectionKind.WORD_FAMILY
    "colloquial arabic", "egyptian arabic" -> SectionKind.IDIOMS
    "informal / slang" -> SectionKind.PHRASAL_VERBS
    else -> SectionKind.EXAMPLES
}

fun defaultTypographyKindFor(kind: SectionKind): AppSectionTypographyKind = when (kind) {
    SectionKind.MEANINGS -> AppSectionTypographyKind.MEANINGS
    SectionKind.VERB_FORMS -> AppSectionTypographyKind.VERB_FORMS
    SectionKind.SYNONYMS -> AppSectionTypographyKind.SYNONYMS
    SectionKind.ANTONYMS -> AppSectionTypographyKind.ANTONYMS
    SectionKind.PHRASAL_VERBS -> AppSectionTypographyKind.PHRASAL_VERBS
    SectionKind.IDIOMS -> AppSectionTypographyKind.IDIOMS
    SectionKind.COLLOCATIONS -> AppSectionTypographyKind.COLLOCATIONS
    SectionKind.CONFUSABLES -> AppSectionTypographyKind.CONFUSABLES
    SectionKind.WORD_FAMILY -> AppSectionTypographyKind.WORD_FAMILY
    SectionKind.EXAMPLES -> AppSectionTypographyKind.USEFUL_PHRASES
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.clickableOrDoubleTap(
    onClick: () -> Unit,
    onDoubleClick: (() -> Unit)? = null
): Modifier = if (onDoubleClick != null) {
    this.combinedClickable(
        onClick = onClick,
        onDoubleClick = onDoubleClick
    )
} else {
    this.clickable(onClick = onClick)
}

@Composable
fun LanguageSwapBar(
    direction: LanguageDirection,
    onSwap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val sourceLabel = if (direction == LanguageDirection.EN_TO_AR) "English" else "Arabic"
    val sourceAr = if (direction == LanguageDirection.EN_TO_AR) "الإنجليزية" else "العربية"
    val targetLabel = if (direction == LanguageDirection.EN_TO_AR) "Arabic" else "English"
    val targetAr = if (direction == LanguageDirection.EN_TO_AR) "العربية" else "الإنجليزية"

    val isArabicUi = LocalAppLanguage.current == AppLanguage.ARABIC
    val sourcePrimary = if (isArabicUi) sourceAr else sourceLabel
    val sourceSecondary = if (isArabicUi) sourceLabel else sourceAr
    val targetPrimary = if (isArabicUi) targetAr else targetLabel
    val targetSecondary = if (isArabicUi) targetLabel else targetAr

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSwap)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = sourcePrimary,
                style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.labelLarge,
                color = if (isArabicUi) semantic.arabicText else colors.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = sourceSecondary,
                style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle,
                color = if (isArabicUi) colors.onSurfaceVariant else semantic.arabicText,
                textAlign = TextAlign.Center
            )
        }

        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onSwap)
                .testTag("swap_language_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.SwapHoriz,
                contentDescription = tr("Swap languages", "تبديل اللغتين"),
                tint = colors.secondary,
                modifier = Modifier.size(22.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = targetPrimary,
                style = if (isArabicUi) ArabicSublineStyle.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.labelLarge,
                color = if (isArabicUi) semantic.arabicText else colors.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = targetSecondary,
                style = if (isArabicUi) MaterialTheme.typography.labelSmall else ArabicSublineStyle,
                color = if (isArabicUi) colors.onSurfaceVariant else semantic.arabicText,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Human-audio speaker pill button (US / UK).
 * Remains clickable even when no recording exists so tapping provides clear feedback ("لا يوجد صوت متاح").
 */
@Composable
fun PronunciationPillButton(
    regionLabel: String,
    ipa: String,
    hasAudio: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val displayIpa = ipa.ifBlank { "" }.let {
        if (it.isNotEmpty() && !it.startsWith("/")) "/$it/" else it
    }
    val semantic = LocalSemanticColors.current
    val isLight = colors.background.red > 0.5f && !semantic.isHighContrast
    val pillBg = if (isLight) colors.surface else colors.surfaceVariant
    val pillBorder = if (isLight) com.example.ui.theme.LightButtonBorder else colors.outline
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        color = pillBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, pillBorder)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = AppIcons.VolumeUp,
                    contentDescription = if (regionLabel == "US") {
                        tr("Pronounce US accent", "نطق أمريكي")
                    } else {
                        tr("Pronounce UK accent", "نطق بريطاني")
                    },
                    tint = if (hasAudio) colors.primary else colors.outline,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = regionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hasAudio) colors.onSurface else colors.onSurfaceVariant
                )
                if (displayIpa.isNotEmpty()) {
                    Text(
                        text = displayIpa,
                        style = PhoneticMonoStyle,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Dual US / UK speaker buttons next to English words (uses human recording when present, TTS otherwise).
 */
@Composable
fun CompactWordAudioButtons(
    hasUsAudio: Boolean = true,
    hasUkAudio: Boolean = true,
    onPlayUs: () -> Unit,
    onPlayUk: () -> Unit,
    showUnavailableLabel: Boolean = false,
    onDoubleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MiniSpeakerButton(
                label = "US",
                onClick = onPlayUs,
                testTag = "audio_btn_us",
                onDoubleClick = onDoubleClick
            )
            MiniSpeakerButton(
                label = "UK",
                onClick = onPlayUk,
                testTag = "audio_btn_uk",
                onDoubleClick = onDoubleClick
            )
        }
    }
}

/**
 * Dual US / UK speaker buttons next to English sentences, examples, phrases, and idioms.
 */
@Composable
fun SentenceDualSpeakerButtons(
    playingKey: String?,
    keyPrefix: String,
    onPlayUs: () -> Unit,
    onPlayUk: () -> Unit,
    onStop: () -> Unit,
    onDoubleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val usKey = "${keyPrefix}_us"
    val ukKey = "${keyPrefix}_uk"
    val isUsPlaying = playingKey == usKey
    val isUkPlaying = playingKey == ukKey
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MiniSpeakerButton(
                label = "US",
                isPlaying = isUsPlaying,
                onClick = { if (isUsPlaying) onStop() else onPlayUs() },
                testTag = "speaker_$usKey",
                onDoubleClick = onDoubleClick
            )
            MiniSpeakerButton(
                label = "UK",
                isPlaying = isUkPlaying,
                onClick = { if (isUkPlaying) onStop() else onPlayUk() },
                testTag = "speaker_$ukKey",
                onDoubleClick = onDoubleClick
            )
        }
    }
}

@Composable
private fun MiniSpeakerButton(
    label: String,
    onClick: () -> Unit,
    testTag: String,
    isPlaying: Boolean = false,
    onDoubleClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .size(width = 44.dp, height = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickableOrDoubleTap(onClick = onClick, onDoubleClick = onDoubleClick)
            .testTag(testTag),
        color = if (isPlaying) colors.primaryContainer else colors.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (isPlaying) colors.primary else colors.outline)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (isPlaying) AppIcons.Stop else AppIcons.VolumeUp,
                contentDescription = if (isPlaying) tr("Stop $label", "إيقاف $label") else tr("Play $label", "نطق $label"),
                tint = colors.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isPlaying) colors.primary else colors.onSurfaceVariant
            )
        }
    }
}

@Composable
fun RegisterBadge(text: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = colors.tertiaryContainer,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, colors.tertiary)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = colors.tertiary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun UsageLabelChip(
    text: String,
    accentColor: Color = MaterialTheme.colorScheme.tertiary,
    textStyle: TextStyle = MaterialTheme.typography.labelSmall,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, accentColor)
    ) {
        Text(
            text = text,
            style = textStyle,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun DirectionToggleChip(
    direction: LanguageDirection,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val desc = if (direction == LanguageDirection.AR_TO_EN) {
        tr("AR ⇄ EN", "عربي ⇄ إنجليزي")
    } else {
        tr("EN ⇄ AR", "إنجليزي ⇄ عربي")
    }
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .testTag("manual_direction_toggle"),
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.secondary)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = desc,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.secondary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PosChip(text: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun InteractiveWordChip(
    word: String,
    onClick: () -> Unit,
    arabicSubtext: String? = null,
    highlighted: Boolean = false,
    onSpeak: ((String) -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    accentColor: Color? = null,
    termStyle: TextStyle? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val chipInteraction = remember { MutableInteractionSource() }
    val wordIsArabic = ArabicTextUtils.containsArabicLetters(word)
    val subTrimmed = arabicSubtext?.trim().orEmpty()
    val hasSub = subTrimmed.isNotEmpty()
    val subIsArabic = ArabicTextUtils.containsArabicLetters(subTrimmed)
    val resolvedAccent = accentColor ?: colors.secondary
    val resolvedArabicAccent = accentColor ?: semantic.arabicText

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = if (hasSub || onSpeak != null) 48.dp else 36.dp)
            .pressableScale(chipInteraction, animationsEnabled)
            .clip(RoundedCornerShape(if (hasSub) 14.dp else 999.dp)),
        color = if (highlighted) colors.primaryContainer else colors.surfaceVariant,
        shape = RoundedCornerShape(if (hasSub) 14.dp else 999.dp),
        border = BorderStroke(1.dp, if (highlighted) resolvedAccent else accentColor ?: colors.outline)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .clickableOrDoubleTap(onClick = onClick, onDoubleClick = onDoubleClick)
                    .padding(
                        start = 12.dp,
                        end = if (onSpeak != null) 4.dp else 12.dp,
                        top = if (hasSub) 6.dp else 8.dp,
                        bottom = if (hasSub) 6.dp else 8.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (wordIsArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Text(
                        text = word,
                        style = if (wordIsArabic) {
                            ArabicBodyStyle.copy(fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium)
                        } else {
                            (termStyle ?: MaterialTheme.typography.bodySmall).copy(
                                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        color = when {
                            accentColor != null -> accentColor
                            highlighted -> colors.primary
                            wordIsArabic -> colors.onSurface
                            else -> colors.secondary
                        },
                        maxLines = if (wordIsArabic) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (hasSub) {
                    CompositionLocalProvider(
                        LocalLayoutDirection provides if (subIsArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                    ) {
                        Text(
                            text = if (subIsArabic) ArabicTextUtils.isolateBidiTokens(subTrimmed) else subTrimmed,
                            style = if (subIsArabic) ArabicSublineStyle else MaterialTheme.typography.labelSmall,
                            color = if (subIsArabic) resolvedArabicAccent else colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (onSpeak != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickableOrDoubleTap(
                            onClick = { onSpeak(word) },
                            onDoubleClick = onDoubleClick
                        )
                        .testTag("chip_speak_${word.trim().lowercase(Locale.US)}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.VolumeUp,
                        contentDescription = tr("Pronounce $word", "نطق $word"),
                        tint = resolvedAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun HighlightedEnglishText(
    sentence: String,
    targetWord: String,
    highlightColor: Color = MaterialTheme.colorScheme.primary,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val annotated = buildAnnotatedString {
        if (targetWord.isBlank()) {
            append(sentence)
        } else {
            val regex = Regex("\\b${Regex.escape(targetWord)}\\w*", RegexOption.IGNORE_CASE)
            var lastIndex = 0
            regex.findAll(sentence).forEach { match ->
                if (match.range.first > lastIndex) {
                    append(sentence.substring(lastIndex, match.range.first))
                }
                withStyle(
                    SpanStyle(
                        color = highlightColor,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append(match.value)
                }
                lastIndex = match.range.last + 1
            }
            if (lastIndex < sentence.length) {
                append(sentence.substring(lastIndex))
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = annotated,
            style = textStyle,
            color = colors.onSurface,
            modifier = modifier
        )
    }
}

/**
 * Highlights recognized multi-word idioms inside a sentence (BUG 4).
 */
@Composable
fun HighlightedSentenceWithIdioms(
    sentence: String,
    idiomPhrases: List<String>,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val annotated = buildAnnotatedString {
        val activePhrases = idiomPhrases.map { it.trim() }.filter { it.length >= 3 }
        if (activePhrases.isEmpty()) {
            append(sentence)
        } else {
            val pattern = activePhrases
                .sortedByDescending { it.length }
                .joinToString("|") { Regex.escape(it) }
            val regex = Regex("\\b($pattern)\\b", RegexOption.IGNORE_CASE)
            var lastIndex = 0
            regex.findAll(sentence).forEach { match ->
                if (match.range.first > lastIndex) {
                    append(sentence.substring(lastIndex, match.range.first))
                }
                withStyle(
                    SpanStyle(
                        color = colors.primary,
                        background = colors.primaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append(match.value)
                }
                lastIndex = match.range.last + 1
            }
            if (lastIndex < sentence.length) {
                append(sentence.substring(lastIndex))
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = annotated,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurface,
            modifier = modifier
        )
    }
}

@Composable
fun NoInternetBanner(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.errorContainer,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.error)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = AppIcons.WifiOff,
                contentDescription = tr("No internet connection", "لا يوجد اتصال بالإنترنت"),
                tint = colors.error,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = tr(
                    "Offline mode: showing saved words and local translation only",
                    "وضع عدم الاتصال: يتم عرض الكلمات المحفوظة والترجمة المحلية فقط"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onErrorContainer
            )
        }
    }
}

@Composable
fun LoadingCard(message: String? = null, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val displayMessage = message ?: tr("Loading...", "جاري التحميل...")
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(
            color = colors.primary,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = displayMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )
    }
}

enum class BottomNavTab(
    val labelRes: Int,
    val labelEn: String,
    val labelAr: String,
    val testTag: String
) {
    HOME(R.string.nav_home, "Home", "الرئيسية", "nav_home"),
    DISCOVER(R.string.nav_discover, "Discover", "اكتشف", "nav_discover"),
    FILES(R.string.file_translation_title, "Files", "ملفات", "nav_files"),
    FAVORITES(R.string.nav_favorites, "Favorites", "المفضلة", "nav_favorites"),
    MORE(R.string.nav_more, "More", "المزيد", "nav_more");

    fun label(language: AppLanguage): String = tr(language, labelEn, labelAr)
}

@Composable
fun AlMakhzanjiBottomBar(
    currentTab: BottomNavTab,
    onSelectTab: (BottomNavTab) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.background(colors.surface)) {
        HorizontalDivider(color = LocalSemanticColors.current.divider, thickness = 1.dp)
        NavigationBar(
            containerColor = colors.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.navigationBarsPadding()
        ) {
            val appLanguage = LocalAppLanguage.current
            BottomNavTab.entries.forEach { tab ->
                val selected = tab == currentTab
                val tabLabel = tab.label(appLanguage)
                val icon = when (tab) {
                    BottomNavTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                    BottomNavTab.DISCOVER -> AppIcons.Explore
                    BottomNavTab.FILES -> AppIcons.Description
                    BottomNavTab.FAVORITES -> if (selected) AppIcons.Bookmark else AppIcons.BookmarkBorder
                    BottomNavTab.MORE -> if (selected) Icons.Rounded.Menu else Icons.Outlined.Menu
                }
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.testTag(tab.testTag),
                    icon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = tabLabel,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = {
                        Text(
                            text = tabLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.primary,
                        selectedTextColor = colors.primary,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                        indicatorColor = colors.primaryContainer
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipWrapRow(
    items: List<String>,
    onChipClick: (String) -> Unit,
    chipMeanings: Map<String, String> = emptyMap(),
    highlightedChip: String? = null,
    onSpeak: ((String) -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    accentColor: Color? = null,
    termStyle: TextStyle? = null,
    modifier: Modifier = Modifier
) {
    val isRtlItems = items.firstOrNull()?.let { ArabicTextUtils.containsArabicLetters(it) } == true
    CompositionLocalProvider(
        LocalLayoutDirection provides if (isRtlItems) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        FlowRow(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items.forEach { item ->
                val sub = chipMeanings[item.trim().lowercase(Locale.US)]
                InteractiveWordChip(
                    word = item,
                    arabicSubtext = sub,
                    highlighted = highlightedChip != null && item.equals(highlightedChip, ignoreCase = true),
                    onClick = { onChipClick(item) },
                    onSpeak = onSpeak,
                    onDoubleClick = onDoubleClick,
                    accentColor = accentColor,
                    termStyle = termStyle
                )
            }
        }
    }
}

/**
 * Renders Arabic translated text as a clean result with Bidi token isolation (\u2068...\u2069).
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ArabicTranslatedText(
    text: String,
    isMachineTranslated: Boolean,
    style: androidx.compose.ui.text.TextStyle,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val displayText = remember(text) {
        ArabicTextUtils.isolateBidiTokens(ArabicDiacritizer.diacritizeSelective(text))
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Text(
            text = displayText,
            style = style,
            color = color,
            modifier = modifier
        )
    }
}

/**
 * Standalone small clickable speaker button for sentences & examples.
 */
@Composable
fun SentenceSpeakerButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    contentDescription: String? = null,
    onDoubleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val listenDesc = contentDescription ?: tr("Listen to sentence", "استماع للجملة")
    val stopDesc = tr("Stop audio", "إيقاف الصوت")
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (isPlaying) colors.primaryContainer else colors.surfaceVariant)
            .clickableOrDoubleTap(onClick = onClick, onDoubleClick = onDoubleClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Close else AppIcons.VolumeUp,
            contentDescription = if (isPlaying) stopDesc else listenDesc,
            tint = if (isPlaying) colors.primary else colors.secondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Long-text audio playback bar with Pause/Resume, Prev/Next sentence navigation,
 * Stop button, US/UK accent switch, and live sentence progress indicator.
 */
@Composable
fun LongTextAudioBar(
    title: String,
    isPlaying: Boolean,
    ttsProgress: AudioPlayerManager.TtsProgress?,
    onPlayClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier,
    playTag: String = "long_audio_play",
    stopTag: String = "long_audio_stop",
    readerState: AudioPlayerManager.ReaderState? = null,
    onPauseClick: (() -> Unit)? = null,
    onResumeClick: (() -> Unit)? = null,
    onSkipPreviousClick: (() -> Unit)? = null,
    onSkipNextClick: (() -> Unit)? = null,
    onSelectAccent: ((Accent) -> Unit)? = null,
    isEnglishContent: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onPlayClick()
    }
    val triggerPlayWithNotifCheck = remember(context, onPlayClick) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onPlayClick()
            }
        }
    }

    val activeReader = readerState?.takeIf { isPlaying && it.isActive && it.sentences.isNotEmpty() }
    val currentStep = activeReader?.let { it.currentIndex + 1 } ?: ttsProgress?.currentChunk ?: 0
    val totalSteps = activeReader?.sentences?.size ?: ttsProgress?.totalChunks ?: 0

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (isPlaying) colors.primaryContainer else colors.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isPlaying) colors.primary else colors.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SentenceSpeakerButton(
                    isPlaying = isPlaying && activeReader == null,
                    onClick = {
                        when {
                            !isPlaying -> triggerPlayWithNotifCheck()
                            activeReader != null && activeReader.isPaused -> onResumeClick?.invoke() ?: triggerPlayWithNotifCheck()
                            activeReader != null && onPauseClick != null -> onPauseClick()
                            else -> onStopClick()
                        }
                    },
                    contentDescription = title,
                    modifier = Modifier.testTag(playTag)
                )

                Text(
                    text = when {
                        activeReader != null -> {
                            val prefix = if (activeReader.isPaused) {
                                tr("Paused", "متوقف مؤقتاً")
                            } else {
                                tr("Reading", "جاري القراءة")
                            }
                            tr(
                                "$prefix: Sentence $currentStep of $totalSteps",
                                "$prefix: جملة $currentStep من $totalSteps"
                            )
                        }
                        isPlaying && totalSteps > 1 -> tr(
                            "Reading: Part $currentStep of $totalSteps",
                            "جاري القراءة: مقطع $currentStep من $totalSteps"
                        )
                        isPlaying -> tr("Reading...", "جاري القراءة...")
                        else -> title
                    },
                    style = adaptiveTextStyle(
                        text = title,
                        englishStyle = MaterialTheme.typography.labelMedium,
                        arabicStyle = ArabicButtonStyle
                    ),
                    color = if (isPlaying) colors.primary else colors.secondary,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (isEnglishContent && onSelectAccent != null) {
                    val activeAccent = readerState?.accent ?: Accent.US
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(Accent.US to "US", Accent.UK to "UK").forEach { (acc, lbl) ->
                                val selected = activeAccent == acc
                                Surface(
                                    modifier = Modifier
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectAccent(acc) }
                                        .testTag("${playTag}_accent_${acc.code}"),
                                    color = if (selected) colors.primaryContainer else colors.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (selected) colors.primary else colors.outline)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (selected) colors.primary else colors.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isPlaying) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (activeReader != null && onSkipPreviousClick != null) {
                        IconButton(
                            onClick = onSkipPreviousClick,
                            enabled = activeReader.currentIndex > 0,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("${playTag}_prev")
                        ) {
                            Icon(
                                imageVector = AppIcons.SkipPrevious,
                                contentDescription = tr("Previous sentence", "الجملة السابقة"),
                                tint = if (activeReader.currentIndex > 0) colors.onSurface else colors.outline,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (activeReader != null && onPauseClick != null && onResumeClick != null) {
                        Surface(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (activeReader.isPaused) onResumeClick() else onPauseClick()
                                }
                                .testTag("${playTag}_pause_resume"),
                            color = colors.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (activeReader.isPaused) AppIcons.PlayArrow else AppIcons.Pause,
                                    contentDescription = if (activeReader.isPaused) {
                                        tr("Resume reading", "استئناف القراءة")
                                    } else {
                                        tr("Pause", "إيقاف مؤقت")
                                    },
                                    tint = colors.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (activeReader.isPaused) tr("Resume", "استئناف") else tr("Pause", "إيقاف مؤقت"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.primary
                                )
                            }
                        }
                    }

                    if (activeReader != null && onSkipNextClick != null) {
                        IconButton(
                            onClick = onSkipNextClick,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("${playTag}_next")
                        ) {
                            Icon(
                                imageVector = AppIcons.SkipNext,
                                contentDescription = tr("Next sentence", "الجملة التالية"),
                                tint = colors.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Surface(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onStopClick)
                            .testTag(stopTag),
                        color = colors.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.error)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Stop,
                                contentDescription = tr("Stop reading", "إيقاف القراءة"),
                                tint = colors.error,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = tr("Stop", "إيقاف"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.error
                            )
                        }
                    }
                }

                if (totalSteps > 1) {
                    val fraction = (currentStep.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = colors.primary,
                        trackColor = colors.outline
                    )
                }
            }
        }
    }
}

/**
 * Renders long text and highlights the currently spoken sentence during LongTextReader playback.
 */
@Composable
fun HighlightableSentencesText(
    text: String,
    isArabic: Boolean,
    isActiveReader: Boolean,
    activeSentenceIndex: Int,
    style: androidx.compose.ui.text.TextStyle,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val layoutDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        if (!isActiveReader) {
            Text(
                text = text,
                style = style,
                color = color,
                modifier = modifier
            )
        } else {
            val sentences = remember(text) { AudioPlayerManager.splitTextSafelyForTts(text) }
            if (sentences.isEmpty()) {
                Text(
                    text = text,
                    style = style,
                    color = color,
                    modifier = modifier
                )
            } else {
                val annotated = buildAnnotatedString {
                    sentences.forEachIndexed { idx, sentence ->
                        if (idx > 0) append(" ")
                        if (idx == activeSentenceIndex) {
                            withStyle(
                                SpanStyle(
                                    color = colors.primary,
                                    background = colors.primaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            ) {
                                append(sentence)
                            }
                        } else {
                            append(sentence)
                        }
                    }
                }
                Text(
                    text = annotated,
                    style = style,
                    color = color,
                    modifier = modifier
                )
            }
        }
    }
}

/**
 * BUG 8: Compact ~28dp height separate audio speed button with dropdown picker (0.75x, 1x, 1.25x, 1.5x).
 */
@Composable
fun AudioSpeedSelector(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = AudioSpeedOptions.formatLabel(currentSpeed)

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .height(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .testTag("audio_speed_button"),
            color = colors.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, colors.outline)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = tr("Speed: $currentLabel", "السرعة: $currentLabel"),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.primary,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = tr("Change audio speed", "تغيير سرعة الصوت"),
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            AudioSpeedOptions.ALL.forEach { speed ->
                val selected = kotlin.math.abs(currentSpeed - speed) < 0.01f
                val label = AudioSpeedOptions.formatLabel(speed)
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (selected) colors.primary else colors.onSurface
                        )
                    },
                    onClick = {
                        onSelectSpeed(speed)
                        expanded = false
                    },
                    modifier = Modifier.testTag("audio_speed_$label")
                )
            }
        }
    }
}

/**
 * BUG 6 & BUG 8: Instant live translation card directly below the search bar & US/UK audio row.
 */
@Composable
fun InstantTranslationCard(
    result: InstantTranslationResult,
    audioManager: AudioPlayerManager,
    playingKey: String?,
    onOpenFull: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (result.isLoading) return
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val isSingleEnglishWord = !result.isArabicSource && !ArabicTextUtils.isMultiWordQuery(result.query)
    val isSentence = ArabicTextUtils.isMultiWordQuery(result.query)
    val transColor = if (isSentence) semantic.exampleTranslation else semantic.definitionTranslation

    val animationsEnabled = rememberAnimationsEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressableScale(interactionSource, animationsEnabled)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onOpenFull)
            .testTag("instant_translation_card"),
        color = colors.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(semantic.borderWidth, semantic.divider)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (result.isArabicSource) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = result.query,
                        style = if (result.isArabicSource) {
                            ArabicHeadingStyle
                        } else {
                            MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        },
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    when {
                        isSingleEnglishWord -> {
                            CompactWordAudioButtons(
                                hasUsAudio = true,
                                hasUkAudio = true,
                                onPlayUs = {
                                    audioManager.playHumanPronunciation(
                                        word = result.query,
                                        accent = Accent.US,
                                        audioUrl = result.usAudioUrl,
                                        key = "inst_us_${result.query}"
                                    )
                                },
                                onPlayUk = {
                                    audioManager.playHumanPronunciation(
                                        word = result.query,
                                        accent = Accent.UK,
                                        audioUrl = result.ukAudioUrl,
                                        key = "inst_uk_${result.query}"
                                    )
                                }
                            )
                        }
                        !result.isArabicSource -> {
                            val prefix = "inst_sent_${result.query.hashCode()}"
                            SentenceDualSpeakerButtons(
                                playingKey = playingKey,
                                keyPrefix = prefix,
                                onPlayUs = {
                                    audioManager.playSentenceAudio(
                                        sentence = result.query,
                                        audioUrl = null,
                                        key = "${prefix}_us",
                                        accentOverride = Accent.US
                                    )
                                },
                                onPlayUk = {
                                    audioManager.playSentenceAudio(
                                        sentence = result.query,
                                        audioUrl = null,
                                        key = "${prefix}_uk",
                                        accentOverride = Accent.UK
                                    )
                                },
                                onStop = { audioManager.stopPlayback() }
                            )
                        }
                        else -> {
                            val sentKey = "inst_sent_ar_${result.query.hashCode()}"
                            SentenceSpeakerButton(
                                isPlaying = playingKey == sentKey,
                                onClick = {
                                    if (playingKey == sentKey) {
                                        audioManager.stopPlayback()
                                    } else {
                                        audioManager.playSentenceAudio(
                                            sentence = result.query,
                                            audioUrl = null,
                                            key = sentKey
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = semantic.divider, thickness = 1.dp)

            if (!result.translation.isNullOrBlank()) {
                if (result.isArabicSource) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = result.translation,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.secondary,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .testTag("instant_translation_text")
                            )
                            val prefix = "inst_trans_${result.translation.hashCode()}"
                            SentenceDualSpeakerButtons(
                                playingKey = playingKey,
                                keyPrefix = prefix,
                                onPlayUs = {
                                    audioManager.playSentenceAudio(
                                        sentence = result.translation,
                                        audioUrl = null,
                                        key = "${prefix}_us",
                                        accentOverride = Accent.US
                                    )
                                },
                                onPlayUk = {
                                    audioManager.playSentenceAudio(
                                        sentence = result.translation,
                                        audioUrl = null,
                                        key = "${prefix}_uk",
                                        accentOverride = Accent.UK
                                    )
                                },
                                onStop = { audioManager.stopPlayback() }
                            )
                        }
                    }
                } else {
                    ArabicTranslatedText(
                        text = result.translation,
                        isMachineTranslated = result.isMachine,
                        style = ArabicHeadingStyle,
                        color = transColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("instant_translation_text")
                    )
                }
        } else if (result.noMeaningFound) {
            Text(
                text = "No idiom meaning found / لم يُعثر على معنى للتعبير",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.onSurfaceVariant,
                modifier = Modifier.testTag("instant_no_idiom_meaning")
            )
        } else if (result.missingPack) {
            Text(
                text = "Download the offline language packs to enable instant offline translation.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}
}

/**
 * BUG 3: ModalBottomSheet shown when tapping a chip/phrase that has no full dictionary entry.
 * Shows the phrase, translation directly below, one real example if any, and speaker buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhraseFallbackBottomSheet(
    sheetData: PhraseSheetData,
    audioManager: AudioPlayerManager,
    playingKey: String?,
    onOpenSentenceLookup: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isArabicPhrase = ArabicTextUtils.containsArabicLetters(sheetData.phrase)
    val isSingleEnglishWord = !isArabicPhrase && !ArabicTextUtils.isMultiWordQuery(sheetData.phrase)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (isArabicPhrase) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = sheetData.phrase,
                        style = if (isArabicPhrase) {
                            ArabicHeadingStyle
                        } else {
                            MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                        },
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    when {
                        isSingleEnglishWord -> {
                            CompactWordAudioButtons(
                                hasUsAudio = true,
                                hasUkAudio = true,
                                onPlayUs = {
                                    audioManager.playHumanPronunciation(
                                        word = sheetData.phrase,
                                        accent = Accent.US,
                                        audioUrl = sheetData.usAudioUrl,
                                        key = "sheet_us_${sheetData.phrase}"
                                    )
                                },
                                onPlayUk = {
                                    audioManager.playHumanPronunciation(
                                        word = sheetData.phrase,
                                        accent = Accent.UK,
                                        audioUrl = sheetData.ukAudioUrl,
                                        key = "sheet_uk_${sheetData.phrase}"
                                    )
                                }
                            )
                        }
                        !isArabicPhrase -> {
                            val prefix = "sheet_phrase_${sheetData.phrase.hashCode()}"
                            SentenceDualSpeakerButtons(
                                playingKey = playingKey,
                                keyPrefix = prefix,
                                onPlayUs = {
                                    audioManager.playSentenceAudio(
                                        sentence = sheetData.phrase,
                                        audioUrl = null,
                                        key = "${prefix}_us",
                                        accentOverride = Accent.US
                                    )
                                },
                                onPlayUk = {
                                    audioManager.playSentenceAudio(
                                        sentence = sheetData.phrase,
                                        audioUrl = null,
                                        key = "${prefix}_uk",
                                        accentOverride = Accent.UK
                                    )
                                },
                                onStop = { audioManager.stopPlayback() }
                            )
                        }
                        else -> {
                            val sheetKey = "sheet_phrase_${sheetData.phrase.hashCode()}"
                            SentenceSpeakerButton(
                                isPlaying = playingKey == sheetKey,
                                onClick = {
                                    if (playingKey == sheetKey) audioManager.stopPlayback()
                                    else audioManager.playSentenceAudio(sheetData.phrase, null, sheetKey)
                                }
                            )
                        }
                    }
                }
            }

            if (sheetData.noMeaningFound) {
                Text(
                    text = "No idiom meaning found / لم يُعثر على معنى للتعبير",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = colors.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("phrase_sheet_no_idiom_meaning")
                )
            } else {
                val meaning = sheetData.arabicMeaning?.takeIf { it.isNotBlank() }
                if (meaning != null) {
                    if (isArabicPhrase) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = meaning,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.secondary,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        ArabicTranslatedText(
                            text = meaning,
                            isMachineTranslated = sheetData.isArabicMachine,
                            style = ArabicBodyStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = LocalSemanticColors.current.definitionTranslation,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else if (sheetData.missingArabicPack) {
                    Text(
                        text = "Download offline language pack for offline meanings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }

                if (sheetData.englishMeaning.isNotBlank()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = sheetData.englishMeaning,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (sheetData.example.isNotBlank()) {
                    HorizontalDivider(color = LocalSemanticColors.current.divider)
                    Text(
                        text = "Example",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurface
                    )
                    Text(
                        text = StaticLabels.arabicFor("Examples"),
                        style = ArabicSublineStyle,
                        color = LocalSemanticColors.current.arabicText
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val exPrefix = "sheet_ex_${sheetData.phrase.hashCode()}"
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    HighlightedEnglishText(
                                        sentence = sheetData.example,
                                        targetWord = sheetData.phrase,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    SentenceDualSpeakerButtons(
                                        playingKey = playingKey,
                                        keyPrefix = exPrefix,
                                        onPlayUs = {
                                            audioManager.playSentenceAudio(
                                                sentence = sheetData.example,
                                                audioUrl = sheetData.exampleAudioUrl,
                                                key = "${exPrefix}_us",
                                                accentOverride = Accent.US
                                            )
                                        },
                                        onPlayUk = {
                                            audioManager.playSentenceAudio(
                                                sentence = sheetData.example,
                                                audioUrl = sheetData.exampleAudioUrl,
                                                key = "${exPrefix}_uk",
                                                accentOverride = Accent.UK
                                            )
                                        },
                                        onStop = { audioManager.stopPlayback() }
                                    )
                                }
                            }
                            if (!sheetData.exampleArabic.isNullOrBlank()) {
                                ArabicTranslatedText(
                                    text = sheetData.exampleArabic,
                                    isMachineTranslated = sheetData.exampleIsMachine,
                                    style = ArabicBodyStyle,
                                    color = LocalSemanticColors.current.exampleTranslation,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (ArabicTextUtils.isMultiWordQuery(sheetData.phrase)) {
                    val analyzeLabel = tr("Analyze Phrase", "تحليل العبارة")
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenSentenceLookup(sheetData.phrase)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = analyzeLabel,
                            style = adaptiveTextStyle(analyzeLabel, MaterialTheme.typography.labelLarge, ArabicButtonStyle)
                        )
                    }
                }
                val closeLabel = tr("Close", "إغلاق")
                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, colors.outline),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = closeLabel,
                        style = adaptiveTextStyle(closeLabel, MaterialTheme.typography.labelLarge, ArabicButtonStyle),
                        color = colors.onSurface
                    )
                }
            }
        }
    }
}

/**
 * Clear Arabic message + download button at top of results when Arabic pack is missing.
 */
@Composable
fun MissingArabicPackTopBanner(
    isDownloading: Boolean,
    errorMessage: String?,
    onDownloadClick: () -> Unit,
    onOpenLanguages: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.errorContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.error)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = tr(
                        "Arabic translation pack is not downloaded. Download it to view Arabic meanings and translations.",
                        "حزمة اللغة العربية للترجمة غير محمّلة. حمّلها لعرض المعاني والترجمات بالعربية."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onDownloadClick,
                    enabled = !isDownloading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary
                    ),
                    modifier = Modifier.testTag("top_download_arabic_pack_button")
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            color = colors.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(tr("Download", "تحميل"), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (!errorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.error,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenLanguages) {
                        Text(tr("Languages", "اللغات"), color = colors.secondary)
                    }
                }
            }
        }
    }
}

/**
 * Shown when no English TTS voice is installed on device.
 */
@Composable
fun MissingEnglishTtsVoiceBanner(
    onInstallVoiceClick: () -> Unit,
    missingAccentLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val message = if (!missingAccentLabel.isNullOrBlank()) {
        tr(
            "$missingAccentLabel voice is not installed; using fallback voice. Install voice pack in device settings",
            "صوت النطق $missingAccentLabel غير مثبت؛ يتم النطق بالصوت البديل. ثبّت حزمة الصوت من إعدادات الجهاز"
        )
    } else {
        tr(
            "Install an English voice from device settings",
            "ثبّت صوتاً إنجليزياً من إعدادات الجهاز"
        )
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onInstallVoiceClick,
                modifier = Modifier.testTag("install_tts_voice_button")
            ) {
                Text(tr("Install", "تثبيت"), color = colors.secondary)
            }
        }
    }
}

/**
 * Shown when no Arabic TTS voice is installed on device, explaining step-by-step how to install it.
 */
@Composable
fun MissingArabicTtsVoiceBanner(
    onInstallVoiceClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("missing_arabic_tts_banner"),
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Arabic voice is not installed. Go to Settings → Text-to-speech → Install voice data → Arabic.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = "الصوت العربي غير مُثبَّت. افتح الإعدادات ← تحويل النص إلى كلام ← تثبيت بيانات الصوت ← العربية.",
                        style = ArabicSublineStyle,
                        color = LocalSemanticColors.current.arabicText,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            TextButton(
                onClick = onInstallVoiceClick,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("install_arabic_tts_voice_button")
            ) {
                Text(tr("Install", "تثبيت"), color = colors.secondary)
            }
        }
    }
}

/**
 * Shown ONLY in offline mode when the offline dictionary pack is missing, or while downloading.
 */
@Composable
fun OfflineDictionaryPackBanner(
    isOnline: Boolean,
    packState: OfflinePackState?,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    when (packState) {
        is OfflinePackState.Downloading -> {
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("offline_pack_downloading_banner"),
                color = colors.primaryContainer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.primary)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = packState.statusText.ifBlank {
                            tr("Downloading offline dictionary pack...", "جاري تحميل القاموس المحلي...")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (packState.indeterminate) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                            color = colors.primary,
                            trackColor = colors.outline
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { packState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                            color = colors.primary,
                            trackColor = colors.outline
                        )
                    }
                }
            }
        }
        is OfflinePackState.Ready -> {
            if (!isOnline && !packState.isInstalled) {
                Surface(
                    modifier = modifier
                        .fillMaxWidth()
                        .testTag("offline_pack_missing_banner"),
                    color = colors.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.secondary)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = tr(
                                "Offline dictionary pack is not downloaded. Download it to search full meanings while offline.",
                                "حزمة القاموس غير محمّلة. حمّلها للبحث عن المعاني الكاملة دون إنترنت."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = onDownloadClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("offline_pack_download_button")
                        ) {
                            Text(tr("Download", "تحميل"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
        is OfflinePackState.Paused -> {
            if (!isOnline) {
                Surface(
                    modifier = modifier
                        .fillMaxWidth()
                        .testTag("offline_pack_paused_banner"),
                    color = colors.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.secondary)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pro Pack paused (${(packState.progress * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSecondaryContainer
                            )
                            Text(
                                text = "الحزمة الاحترافية متوقفة مؤقتاً",
                                style = MaterialTheme.typography.labelSmall,
                                color = LocalSemanticColors.current.wordSubline
                            )
                        }
                        Button(
                            onClick = onDownloadClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("offline_pack_resume_button")
                        ) {
                            Text("Resume", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
        is OfflinePackState.Error -> {
            if (!isOnline && !packState.isInstalled) {
                Surface(
                    modifier = modifier
                        .fillMaxWidth()
                        .testTag("offline_pack_error_banner"),
                    color = colors.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.error)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Pro Pack is not downloaded. Connect to internet and tap Download for offline lookups.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = onDownloadClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("offline_pack_download_button")
                            ) {
                                Text("Download", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (packState.message.isNotBlank()) {
                            Text(
                                text = packState.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.error
                            )
                        }
                    }
                }
            }
        }
        null -> Unit
    }
}

private val SHARED_POS_SEGMENT_SPLIT_REGEX =
    Regex("؛\\s+(?=(?:v\\.|n\\.|adj\\.|adv\\.|prep\\.|conj\\.|pron\\.|interj\\.|det\\.|part\\.|num\\.|idiom\\s|phr\\.|prov\\.))")

private val SHARED_POS_LEADING_TAG_REGEX =
    Regex("^((?:v\\.|n\\.|adj\\.|adv\\.|prep\\.|conj\\.|pron\\.|interj\\.|det\\.|part\\.|num\\.|idiom|phr\\.|prov\\.)\\s*)(.*)$")

/**
 * Bilingual English section heading + Arabic translation directly underneath,
 * optionally accompanied by a distinct SectionKind icon badge, accent color, and per-section font.
 * Inside colored sections (sectionKind != null), BOTH the English title AND Arabic subline use sectionStyle.accent.
 */
@Composable
fun SectionHeaderWithArabic(
    englishTitle: String,
    count: Int? = null,
    titleColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    arabicSublineOverride: String? = null,
    arabicColorOverride: androidx.compose.ui.graphics.Color? = null,
    sectionKind: SectionKind? = null,
    typographyKind: AppSectionTypographyKind? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val sectionStyle = sectionKind?.let { semantic.sections.styleFor(it) }
    val resolvedTitleColor = sectionStyle?.accent ?: titleColor
    val resolvedArabicColor = arabicColorOverride ?: sectionStyle?.accent ?: semantic.arabicText
    val resolvedTypoKind = typographyKind ?: sectionKind?.let { defaultTypographyKindFor(it) }
    val titleStyle = resolvedTypoKind?.let { sectionTypographyFor(it).sectionTitleEn }
        ?: MaterialTheme.typography.headlineSmall
    val isArabicUi = LocalAppLanguage.current == AppLanguage.ARABIC
    val arabicSub = (arabicSublineOverride ?: StaticLabels.arabicFor(englishTitle)).trim()
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (sectionKind != null && sectionStyle != null) {
            Surface(
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(semantic.borderWidth, sectionStyle.accent),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = sectionIconFor(sectionKind),
                        contentDescription = null,
                        tint = sectionStyle.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (isArabicUi && arabicSub.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = ArabicTextUtils.isolateBidiTokens(arabicSub),
                            style = ArabicSublineStyle.copy(fontWeight = FontWeight.Bold),
                            color = resolvedTitleColor
                        )
                    }
                    if (count != null) {
                        Text(
                            text = "($count)",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = englishTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = englishTitle,
                        style = titleStyle,
                        color = resolvedTitleColor
                    )
                    if (count != null) {
                        Text(
                            text = "($count)",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                if (arabicSub.isNotEmpty()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = ArabicTextUtils.isolateBidiTokens(arabicSub),
                            style = ArabicSublineStyle,
                            color = resolvedArabicColor
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared 3-line bilingual card used across dictionary entries, useful phrases, idioms, search,
 * and grammar examples:
 *  - Line 1: EN term (left-aligned LTR, section accent + section font) + chip + US/UK speakers beside it
 *  - Line 2: AR translation (right-aligned RTL, section accent + NotoNaskhArabic)
 *  - Line 3 (optional): EN example + US/UK speakers beside it + AR translation below
 */
@Composable
fun SharedBilingualItemCard(
    englishTerm: String,
    arabicMeaning: String?,
    accentColor: Color,
    typographySpec: SectionTypographySpec,
    badgeText: String? = null,
    englishExplanation: String? = null,
    arabicExplanation: String? = null,
    exampleEnglish: String? = null,
    exampleArabic: String? = null,
    playingKey: String? = null,
    termSpeakerKeyPrefix: String = "shared_term",
    exampleSpeakerKeyPrefix: String = "shared_ex",
    onTapTerm: (() -> Unit)? = null,
    onSpeakUs: (String, String) -> Unit,
    onSpeakUk: (String, String) -> Unit,
    onSpeakArabic: ((String, String) -> Unit)? = null,
    onStopAudio: () -> Unit,
    onDoubleTap: (() -> Unit)? = null,
    highlightTargetInExample: String? = null,
    cardTestTag: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val cardInteraction = remember { MutableInteractionSource() }
    val termIsArabic = ArabicTextUtils.containsArabicLetters(englishTerm)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressableScale(cardInteraction, animationsEnabled)
            .then(if (cardTestTag != null) Modifier.testTag(cardTestTag) else Modifier),
        color = colors.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            semantic.borderWidth,
            if (semantic.isHighContrast) semantic.divider else accentColor
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Line 1: Term + chip + speakers on the SAME side as the text it speaks
            CompositionLocalProvider(
                LocalLayoutDirection provides if (termIsArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (onTapTerm != null) {
                                    Modifier.clickableOrDoubleTap(
                                        onClick = onTapTerm,
                                        onDoubleClick = onDoubleTap
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = englishTerm,
                            style = if (termIsArabic) {
                                ArabicBodyStyle.copy(fontWeight = FontWeight.Bold)
                            } else {
                                typographySpec.termEn
                            },
                            color = accentColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!badgeText.isNullOrBlank()) {
                            UsageLabelChip(
                                text = badgeText,
                                accentColor = accentColor,
                                textStyle = typographySpec.chipEn
                            )
                        }
                    }
                    if (termIsArabic && onSpeakArabic != null) {
                        SentenceSpeakerButton(
                            isPlaying = playingKey == "${termSpeakerKeyPrefix}_ar",
                            onClick = {
                                if (playingKey == "${termSpeakerKeyPrefix}_ar") onStopAudio()
                                else onSpeakArabic(englishTerm, "${termSpeakerKeyPrefix}_ar")
                            },
                            onDoubleClick = onDoubleTap
                        )
                    } else if (!termIsArabic) {
                        SentenceDualSpeakerButtons(
                            playingKey = playingKey,
                            keyPrefix = termSpeakerKeyPrefix,
                            onPlayUs = { onSpeakUs(englishTerm, "${termSpeakerKeyPrefix}_us") },
                            onPlayUk = { onSpeakUk(englishTerm, "${termSpeakerKeyPrefix}_uk") },
                            onStop = onStopAudio,
                            onDoubleClick = onDoubleTap
                        )
                    }
                }
            }

            // Line 2: Arabic translation (NotoNaskhArabic, section color)
            if (!arabicMeaning.isNullOrBlank()) {
                ArabicTranslatedText(
                    text = arabicMeaning,
                    isMachineTranslated = false,
                    style = typographySpec.arabicPrimary,
                    color = accentColor,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!englishExplanation.isNullOrBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = englishExplanation,
                        style = typographySpec.explanationEn,
                        color = colors.onSurface,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (!arabicExplanation.isNullOrBlank()) {
                ArabicTranslatedText(
                    text = arabicExplanation,
                    isMachineTranslated = false,
                    style = ArabicBodyStyle,
                    color = semantic.definitionTranslation,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Line 3: Optional Example (EN + speakers, AR below)
            if (!exampleEnglish.isNullOrBlank()) {
                HorizontalDivider(color = semantic.divider, thickness = 1.dp)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HighlightedEnglishText(
                            sentence = exampleEnglish,
                            targetWord = highlightTargetInExample ?: englishTerm,
                            highlightColor = accentColor,
                            textStyle = typographySpec.exampleEn,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        SentenceDualSpeakerButtons(
                            playingKey = playingKey,
                            keyPrefix = exampleSpeakerKeyPrefix,
                            onPlayUs = { onSpeakUs(exampleEnglish, "${exampleSpeakerKeyPrefix}_us") },
                            onPlayUk = { onSpeakUk(exampleEnglish, "${exampleSpeakerKeyPrefix}_uk") },
                            onStop = onStopAudio,
                            onDoubleClick = onDoubleTap
                        )
                    }
                }
                if (!exampleArabic.isNullOrBlank()) {
                    ArabicTranslatedText(
                        text = exampleArabic,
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

/**
 * Full-width "See more" / "See less" footer row with down/up arrow.
 * Always displays English label + Arabic Blue (#6CB4FF) sub-line underneath.
 */
@Composable
fun FullWidthSeeMoreFooter(
    isExpanded: Boolean,
    remainingCount: Int = 0,
    onClick: () -> Unit,
    testTag: String = "see_more_footer",
    onDoubleTapCollapse: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val isArabicUi = LocalAppLanguage.current == AppLanguage.ARABIC
    val enLabel = if (isExpanded) {
        "See less"
    } else if (remainingCount > 0) {
        "See more ($remainingCount)"
    } else {
        "See more"
    }
    val arBase = if (isExpanded) StaticLabels.arabicFor("See less") else StaticLabels.arabicFor("See more")
    val arLabel = if (!isExpanded && remainingCount > 0) "$arBase ($remainingCount)" else arBase
    val primaryLabel = if (isArabicUi && arLabel.isNotBlank()) arLabel else enLabel
    val secondaryLabel = if (isArabicUi && arLabel.isNotBlank()) enLabel else arLabel
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .clip(RoundedCornerShape(10.dp))
                .testTag(testTag),
            color = colors.surfaceVariant,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(semantic.borderWidth, semantic.divider)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .clickableOrDoubleTap(
                        onClick = onClick,
                        onDoubleClick = if (isExpanded) onDoubleTapCollapse else null
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("see_more_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isArabicUi && arLabel.isNotBlank()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = primaryLabel,
                                style = ArabicButtonStyle,
                                color = colors.onSurface
                            )
                        }
                        Text(
                            text = secondaryLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = primaryLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface
                        )
                        if (secondaryLabel.isNotEmpty()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = secondaryLabel,
                                    style = ArabicButtonStyle,
                                    color = semantic.arabicText
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = primaryLabel,
                    tint = semantic.arabicText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Shared single-row live search item matching Reference Screenshot 1 + Requirement 2:
 * Shows word (bold), POS-grouped meanings capped at 5-6 items ("؛"-separated, truncated with "...")
 * on the SAME row, plus compact US/UK or AR speaker buttons.
 */
@Composable
fun LiveSearchSuggestionRow(
    suggestion: SearchSuggestion,
    audioManager: AudioPlayerManager,
    onOpenWord: () -> Unit,
    onDoubleTapCollapse: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val rawPreview = remember(suggestion.posPreview, suggestion.summaryDefinition, suggestion.isArabic) {
        if (suggestion.posPreview.isNotBlank()) {
            suggestion.posPreview
        } else if (suggestion.isArabic) {
            suggestion.summaryDefinition.takeIf { it.any { c -> c in 'a'..'z' || c in 'A'..'Z' } }.orEmpty()
        } else {
            suggestion.summaryDefinition.takeIf { ArabicTextUtils.containsArabicLetters(it) }.orEmpty()
        }
    }
    val cappedPreview = remember(rawPreview) {
        LinguisticRanker.capPosPreviewMeanings(rawPreview, maxMeanings = 6)
    }
    val posSegments = remember(cappedPreview) {
        if (cappedPreview.isBlank()) {
            emptyList()
        } else {
            cappedPreview.split(SHARED_POS_SEGMENT_SPLIT_REGEX)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }
    }
    val hasArabicPreview = remember(cappedPreview) {
        ArabicTextUtils.containsArabicLetters(cappedPreview)
    }
    val searchAccent = semantic.sections.meanings.accent
    val searchTypo = sectionTypographyFor(AppSectionTypographyKind.SEARCH_RESULTS)
    val styledMeanings = remember(posSegments, cappedPreview, searchAccent) {
        buildAnnotatedString {
            if (posSegments.isEmpty() && cappedPreview.isNotBlank()) {
                append(ArabicTextUtils.isolateBidiTokens(cappedPreview))
            } else {
                posSegments.forEachIndexed { idx, segment ->
                    if (idx > 0) append("؛ ")
                    val match = SHARED_POS_LEADING_TAG_REGEX.find(segment)
                    if (match != null) {
                        withStyle(
                            SpanStyle(
                                fontWeight = FontWeight.Bold,
                                color = searchAccent
                            )
                        ) {
                            append(match.groupValues[1])
                        }
                        append(ArabicTextUtils.isolateBidiTokens(match.groupValues[2]))
                    } else {
                        append(ArabicTextUtils.isolateBidiTokens(segment))
                    }
                }
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickableOrDoubleTap(
                    onClick = onOpenWord,
                    onDoubleClick = onDoubleTapCollapse
                )
                .padding(horizontal = 8.dp, vertical = 10.dp)
                .testTag("suggestion_${suggestion.word}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (suggestion.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Text(
                    text = suggestion.word,
                    style = if (suggestion.isArabic) {
                        ArabicBodyStyle.copy(fontWeight = FontWeight.Bold)
                    } else {
                        searchTypo.termEn
                    },
                    color = searchAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp)
                )
            }

            if (styledMeanings.isNotEmpty()) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (hasArabicPreview) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Text(
                        text = styledMeanings,
                        style = if (hasArabicPreview) ArabicBodyStyle else searchTypo.explanationEn,
                        color = if (hasArabicPreview) searchAccent else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            if (!suggestion.isArabic && !suggestion.isIdiom) {
                CompactWordAudioButtons(
                    hasUsAudio = true,
                    hasUkAudio = true,
                    onPlayUs = {
                        audioManager.playHumanPronunciation(
                            word = suggestion.word,
                            accent = Accent.US,
                            audioUrl = suggestion.usAudioUrl,
                            key = "sug_us_${suggestion.word}"
                        )
                    },
                    onPlayUk = {
                        audioManager.playHumanPronunciation(
                            word = suggestion.word,
                            accent = Accent.UK,
                            audioUrl = suggestion.ukAudioUrl,
                            key = "sug_uk_${suggestion.word}"
                        )
                    },
                    onDoubleClick = onDoubleTapCollapse
                )
            } else if (suggestion.isArabic) {
                val arKey = "sug_ar_${suggestion.word.hashCode()}"
                SentenceSpeakerButton(
                    isPlaying = false,
                    onClick = {
                        audioManager.playSentenceAudio(
                            sentence = suggestion.word,
                            audioUrl = null,
                            key = arKey
                        )
                    },
                    contentDescription = "Pronounce ${suggestion.word}",
                    onDoubleClick = onDoubleTapCollapse
                )
            }
        }
    }
}

/**
 * First-launch modal shown ONCE (backed by FirstLaunchDataStore):
 * Offers one-tap Pro Pack download with live progress + Pause/Resume + (X) close confirmation.
 */
@Composable
fun FirstLaunchOfflinePackDialog(
    packState: OfflinePackState,
    onDownloadClick: () -> Unit,
    onPauseClick: () -> Unit,
    onConfirmClose: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    var showCloseConfirm by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { showCloseConfirm = true },
        containerColor = colors.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pro Pack",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onSurface
                    )
                    Text(
                        text = StaticLabels.arabicFor("Pro Pack"),
                        style = ArabicSublineStyle,
                        color = semantic.arabicText
                    )
                }
                IconButton(
                    onClick = { showCloseConfirm = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("first_launch_close_x")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Use the app without internet and get translations very fast. Tap Download.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Text(
                        text = "استخدم التطبيق بدون إنترنت واحصل على الترجمة بسرعة فائقة. اضغط تنزيل.",
                        style = ArabicBodyStyle,
                        color = semantic.arabicText
                    )
                }

                when (packState) {
                    is OfflinePackState.Downloading -> {
                        Text(
                            text = packState.statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.exampleTranslation
                        )
                        if (packState.indeterminate) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primary,
                                trackColor = semantic.divider
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { packState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.primary,
                                trackColor = semantic.divider
                            )
                        }
                    }
                    is OfflinePackState.Paused -> {
                        Text(
                            text = "Paused (${(packState.progress * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.wordSubline
                        )
                        LinearProgressIndicator(
                            progress = { packState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = semantic.wordSubline,
                            trackColor = semantic.divider
                        )
                    }
                    is OfflinePackState.Error -> {
                        Text(
                            text = packState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error
                        )
                    }
                    is OfflinePackState.Ready -> {
                        if (packState.isInstalled) {
                            Text(
                                text = "Installed (${packState.wordCount} words)",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.exampleTranslation
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (packState) {
                is OfflinePackState.Downloading -> {
                    OutlinedButton(
                        onClick = onPauseClick,
                        border = BorderStroke(1.dp, semantic.divider),
                        modifier = Modifier.testTag("first_launch_pause_button")
                    ) {
                        Text("Pause", color = colors.onSurface)
                    }
                }
                is OfflinePackState.Paused -> {
                    Button(
                        onClick = onDownloadClick,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier.testTag("first_launch_resume_button")
                    ) {
                        Text("Resume")
                    }
                }
                is OfflinePackState.Ready -> {
                    if (packState.isInstalled) {
                        Button(
                            onClick = onConfirmClose,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.testTag("first_launch_done_button")
                        ) {
                            Text("Done")
                        }
                    } else {
                        Button(
                            onClick = onDownloadClick,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            modifier = Modifier.testTag("first_launch_download_button")
                        ) {
                            Text("Download")
                        }
                    }
                }
                is OfflinePackState.Error -> {
                    Button(
                        onClick = onDownloadClick,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        modifier = Modifier.testTag("first_launch_retry_button")
                    ) {
                        Text("Retry")
                    }
                }
            }
        }
    )

    if (showCloseConfirm) {
        AlertDialog(
            onDismissRequest = { showCloseConfirm = false },
            containerColor = colors.surface,
            title = {
                Column {
                    Text("Are you sure you want to close?", style = MaterialTheme.typography.headlineSmall)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = "هل أنت متأكد من الإغلاق؟",
                            style = ArabicSublineStyle,
                            color = semantic.arabicText
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCloseConfirm = false
                        onConfirmClose()
                    },
                    modifier = Modifier.testTag("first_launch_confirm_close")
                ) {
                    Text("Close", color = colors.primary)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCloseConfirm = false },
                    modifier = Modifier.testTag("first_launch_cancel_close")
                ) {
                    Text("Cancel", color = colors.onSurfaceVariant)
                }
            }
        )
    }
}


