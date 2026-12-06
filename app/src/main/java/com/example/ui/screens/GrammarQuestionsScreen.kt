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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AudioPlayerManager
import com.example.domain.model.GrammarQuestion
import com.example.ui.components.CollapsingHeaderContainer
import com.example.ui.components.SentenceSpeakerButton
import com.example.ui.components.rememberEnterAlwaysHeaderState
import com.example.ui.theme.AppSectionTypographyKind
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.adaptiveInputTextStyle
import com.example.ui.theme.adaptiveTextStyle
import com.example.ui.theme.pressableScale
import com.example.ui.theme.rememberAnimationsEnabled
import com.example.ui.theme.sectionTypographyFor
import com.example.ui.theme.staggeredFadeSlideIn

@Composable
fun GrammarQuestionsScreen(
    questions: List<GrammarQuestion>,
    lessonTitle: String,
    category: String = "",
    audioManager: AudioPlayerManager? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val typo = remember { sectionTypographyFor(AppSectionTypographyKind.GRAMMAR_QUESTIONS) }
    val categoryAccent = remember(category, semantic) {
        if (category.isNotBlank()) semantic.categoryColorFor(category) else semantic.sections.meanings.accent
    }
    val playingKeyState = audioManager?.playingKey?.collectAsStateWithLifecycle()
    val playingKey = playingKeyState?.value
    fun speakToggle(key: String, text: String) {
        val manager = audioManager ?: return
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        if (playingKey == key) {
            manager.stopPlayback()
        } else {
            manager.playSentenceAudio(sentence = cleaned, audioUrl = null, key = key)
        }
    }
    val selectedAnswers = remember(questions) { mutableStateMapOf<String, String>() }
    val submittedMap = remember(questions) { mutableStateMapOf<String, Boolean>() }
    val listState = rememberLazyListState()
    val headerState = rememberEnterAlwaysHeaderState()

    fun normalizeAnswer(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()

    val correctCount = questions.count { q ->
        submittedMap[q.id] == true &&
            normalizeAnswer(selectedAnswers[q.id].orEmpty()) == normalizeAnswer(q.correctAnswer)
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
            topTag = "grammar_quiz_floating_top",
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
                            .testTag("grammar_quiz_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.onBackground
                        )
                    }
                    Text(
                        text = "Quiz: $lessonTitle",
                        style = typo.sectionTitleEn,
                        color = categoryAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = categoryAccent,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "$correctCount / ${questions.size}",
                            style = typo.chipEn.copy(fontWeight = FontWeight.Bold),
                            color = semantic.onSectionAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (submittedMap.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                selectedAnswers.clear()
                                submittedMap.clear()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("grammar_quiz_reset")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reset Quiz",
                                tint = categoryAccent
                            )
                        }
                    }
                }
            }
        ) { contentModifier ->
            if (questions.isEmpty()) {
                Box(
                    modifier = contentModifier.padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No questions available for this lesson yet.",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface
                        )
                        Text(
                            text = "لا توجد أسئلة متاحة لهذا الدرس حالياً.",
                            style = ArabicBodyStyle,
                            color = semantic.arabicText
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = contentModifier.testTag("grammar_questions_list"),
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(
                        items = questions,
                        key = { _, q -> q.id }
                    ) { index, question ->
                        val selected = selectedAnswers[question.id].orEmpty()
                        val isSubmitted = submittedMap[question.id] == true
                        val isCorrect = isSubmitted &&
                            normalizeAnswer(selected) == normalizeAnswer(question.correctAnswer)
                        val cardBorderColor = when {
                            !isSubmitted -> if (semantic.isHighContrast) semantic.divider else categoryAccent
                            isCorrect -> semantic.correctGreen
                            else -> semantic.wrongRed
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .staggeredFadeSlideIn(index, animationsEnabled)
                                .testTag("grammar_question_card_${question.id}"),
                            color = colors.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(semantic.borderWidth, cardBorderColor)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Question ${index + 1} • ${question.questionType}",
                                        style = typo.chipEn,
                                        color = categoryAccent
                                    )
                                    Surface(
                                        color = colors.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, categoryAccent)
                                    ) {
                                        Text(
                                            text = question.curriculumTag,
                                            style = typo.chipEn,
                                            color = categoryAccent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = question.promptEn,
                                        style = typo.termEn,
                                        color = colors.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (audioManager != null) {
                                        val promptKey = "gq_prompt_${question.id}"
                                        SentenceSpeakerButton(
                                            isPlaying = playingKey == promptKey,
                                            onClick = { speakToggle(promptKey, question.promptEn) },
                                            contentDescription = "Listen to question",
                                            modifier = Modifier.testTag("grammar_q_prompt_speak_${question.id}")
                                        )
                                    }
                                }
                                Text(
                                    text = question.promptAr,
                                    style = typo.arabicPrimary,
                                    color = categoryAccent
                                )

                                HorizontalDivider(color = semantic.divider, thickness = 1.dp)

                                if (question.options.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        question.options.forEachIndexed { optIdx, option ->
                                            val isOptionSelected = selected == option
                                            val isOptionCorrect =
                                                normalizeAnswer(option) == normalizeAnswer(question.correctAnswer)
                                            val optionColor = when {
                                                !isSubmitted -> if (isOptionSelected) colors.primaryContainer else colors.surfaceVariant
                                                isOptionCorrect -> semantic.correctGreenContainer
                                                isOptionSelected -> semantic.wrongRedContainer
                                                else -> colors.surfaceVariant
                                            }
                                            val optionBorder = when {
                                                !isSubmitted -> if (isOptionSelected) categoryAccent else semantic.divider
                                                isOptionCorrect -> semantic.correctGreen
                                                isOptionSelected -> semantic.wrongRed
                                                else -> semantic.divider
                                            }
                                            val optInteraction = remember { MutableInteractionSource() }
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .pressableScale(optInteraction, animationsEnabled)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable(
                                                        enabled = !isSubmitted,
                                                        interactionSource = optInteraction,
                                                        indication = null
                                                    ) {
                                                        selectedAnswers[question.id] = option
                                                    }
                                                    .testTag("grammar_option_${question.id}_$optIdx"),
                                                color = optionColor,
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, optionBorder)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = option,
                                                        style = adaptiveTextStyle(option, typo.exampleEn, ArabicBodyStyle),
                                                        color = colors.onSurface,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (isSubmitted && isOptionCorrect) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = "Correct",
                                                            tint = semantic.correctGreen,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    } else if (isSubmitted && isOptionSelected && !isCorrect) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = "Wrong",
                                                            tint = semantic.wrongRed,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    OutlinedTextField(
                                        value = selected,
                                        onValueChange = { if (!isSubmitted) selectedAnswers[question.id] = it },
                                        enabled = !isSubmitted,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("grammar_answer_input_${question.id}"),
                                        placeholder = { Text("Type your answer...") },
                                        textStyle = adaptiveInputTextStyle(
                                            text = selected,
                                            color = colors.onSurface,
                                            englishStyle = typo.exampleEn,
                                            arabicStyle = ArabicBodyStyle
                                        ),
                                        singleLine = true,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }

                                if (!isSubmitted && selected.isNotBlank()) {
                                    Button(
                                        onClick = { submittedMap[question.id] = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("grammar_submit_${question.id}")
                                    ) {
                                        Text("Submit Answer")
                                    }
                                }

                                if (isSubmitted) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val expText = if (isCorrect) {
                                        "✓ Correct! ${question.explanationEn}"
                                    } else {
                                        "✗ Correct answer: ${question.correctAnswer}. ${question.explanationEn}"
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = expText,
                                            style = typo.explanationEn.copy(fontWeight = FontWeight.Bold),
                                            color = if (isCorrect) semantic.correctGreen else semantic.wrongRed,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (audioManager != null) {
                                            val expKey = "gq_exp_${question.id}"
                                            SentenceSpeakerButton(
                                                isPlaying = playingKey == expKey,
                                                onClick = { speakToggle(expKey, question.explanationEn) },
                                                contentDescription = "Listen to explanation",
                                                modifier = Modifier.testTag("grammar_q_exp_speak_${question.id}")
                                            )
                                        }
                                    }
                                    Text(
                                        text = question.explanationAr,
                                        style = typo.arabicPrimary,
                                        color = if (isCorrect) semantic.correctGreen else semantic.wrongRed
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
