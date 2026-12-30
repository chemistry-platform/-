package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import com.example.ui.components.AppIcons
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.SecureApiKeyStore
import com.example.core.tr
import com.example.ui.theme.LocalSemanticColors

/**
 * Standalone Settings card letting the user enter their OWN Gemini API free-tier key.
 * Encrypted on-device via Android Keystore AES-256-GCM. Completely separate from Account/Sign-In.
 */
@Composable
internal fun GeminiApiKeySettingsCard(
    appLanguage: AppLanguage,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keyStore = remember(context) { SecureApiKeyStore(context) }
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current

    var expanded by remember { mutableStateOf(false) }
    var draftKey by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var maskedSaved by remember { mutableStateOf(keyStore.maskedGeminiApiKey()) }
    var statusText by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gemini_api_key_settings_card"),
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, semantic.divider)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("gemini_settings_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Translate,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr(appLanguage, "Gemini Contextual Translation", "الترجمة السياقية (Gemini)"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface
                    )
                    Text(
                        text = if (maskedSaved != null) {
                            tr(appLanguage, "Key saved ($maskedSaved)", "تم حفظ المفتاح ($maskedSaved)")
                        } else {
                            tr(appLanguage, "Optional • Use your own free-tier key", "اختياري • أدخل مفتاحك المجاني")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (maskedSaved != null) semantic.arabicText else colors.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = semantic.divider)
                    Text(
                        text = tr(
                            appLanguage,
                            "Used only for contextual translation up to 8,000 words (idioms, proverbs & Egyptian equivalents). Encrypted locally with Android Keystore. Without a key or internet, translation falls back to offline ML Kit (literal).",
                            "يُستخدم فقط للترجمة السياقية حتى 8,000 كلمة (الأمثال والتعبيرات والمعادل المصري). يُحفظ مشفّراً على جهازك. بدون مفتاح أو إنترنت، تعمل الترجمة الحرفية عبر ML Kit."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = draftKey,
                        onValueChange = {
                            draftKey = it
                            statusText = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_api_key_input"),
                        singleLine = true,
                        label = {
                            Text(tr(appLanguage, "Gemini API Key", "مفتاح Gemini API"))
                        },
                        leadingIcon = {
                            Icon(AppIcons.LinkChain, contentDescription = null)
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showKey = !showKey },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.VisibilityEye,
                                    contentDescription = tr(appLanguage, "Toggle visibility", "إظهار/إخفاء المفتاح")
                                )
                            }
                        },
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val trimmed = draftKey.trim()
                                if (trimmed.isEmpty()) {
                                    statusText = tr(appLanguage, "Please paste a valid key first.", "يرجى لصق المفتاح أولاً.")
                                } else {
                                    val ok = keyStore.saveGeminiApiKey(trimmed)
                                    if (ok) {
                                        maskedSaved = keyStore.maskedGeminiApiKey()
                                        draftKey = ""
                                        statusText = tr(appLanguage, "Saved securely on device.", "تم حفظ المفتاح بأمان على جهازك.")
                                    } else {
                                        statusText = tr(appLanguage, "Could not encrypt key on this device.", "تعذر تشفير المفتاح على هذا الجهاز.")
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gemini_api_key_save_button")
                        ) {
                            Text(tr(appLanguage, "Save Key", "حفظ المفتاح"))
                        }

                        if (maskedSaved != null) {
                            OutlinedButton(
                                onClick = {
                                    keyStore.clearGeminiApiKey()
                                    maskedSaved = null
                                    draftKey = ""
                                    statusText = tr(appLanguage, "Key removed.", "تم حذف المفتاح.")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("gemini_api_key_clear_button")
                            ) {
                                Icon(
                                    imageVector = AppIcons.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(tr(appLanguage, "Clear", "حذف"))
                            }
                        }
                    }

                    if (!statusText.isNullOrBlank()) {
                        Text(
                            text = statusText.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.arabicText
                        )
                    }
                }
            }
        }
    }
}
