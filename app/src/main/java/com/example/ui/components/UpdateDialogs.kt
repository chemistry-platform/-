package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.LocalAppLanguage
import com.example.core.UpdateUiState
import com.example.core.tr
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicButtonStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors

@Composable
fun AppUpdateDialogs(
    state: UpdateUiState,
    onAcceptUpdate: () -> Unit,
    onInstallReady: () -> Unit = {},
    onDismiss: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInstallPermissionSettings: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val isAr = LocalAppLanguage.current == AppLanguage.ARABIC
    when (state) {
        is UpdateUiState.UpdateAvailable -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = colors.surface,
                textContentColor = colors.onSurface,
                text = {
                    Text(
                        text = tr("App Update", "تحديث التطبيق"),
                        style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.headlineSmall,
                        color = if (isAr) semantic.arabicText else colors.onSurface,
                        modifier = Modifier.testTag("update_dialog_text")
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onAcceptUpdate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        ),
                        modifier = Modifier.testTag("update_confirm_button")
                    ) {
                        Text(
                            text = tr("Update", "تحديث"),
                            style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("update_later_button")
                    ) {
                        Text(
                            text = tr("Later", "لاحقاً"),
                            style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            )
        }

        is UpdateUiState.Downloading -> {
            val percent = (state.progress * 100f).toInt().coerceIn(0, 100)
            val statusLabel = if (state.indeterminate) {
                tr("Downloading update...", "جاري تحميل التحديث...")
            } else {
                tr("Downloading update: $percent%", "جاري تحميل التحديث: $percent%")
            }
            AlertDialog(
                onDismissRequest = {},
                containerColor = colors.surface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurfaceVariant,
                title = {
                    Text(
                        text = tr("App Update", "تحديث التطبيق"),
                        style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.headlineSmall,
                        color = if (isAr) semantic.arabicText else colors.onSurface
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            style = (if (isAr) ArabicBodyStyle else MaterialTheme.typography.titleMedium)
                                .copy(fontWeight = FontWeight.SemiBold),
                            color = if (isAr) semantic.arabicText else colors.secondary,
                            modifier = Modifier.testTag("update_download_percent_text")
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.testTag("update_cancel_download_button")
                    ) {
                        Text(
                            text = tr("Cancel", "إلغاء"),
                            style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge,
                            color = colors.primary
                        )
                    }
                }
            )
        }

        is UpdateUiState.ReadyToInstall -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = colors.surface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurfaceVariant,
                title = {
                    Text(
                        text = tr("Update Ready", "التحديث جاهز للتثبيت"),
                        style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.headlineSmall,
                        color = if (isAr) semantic.arabicText else colors.onSurface
                    )
                },
                text = {
                    val versionLabel = state.versionTag.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                    Text(
                        text = tr(
                            "The update$versionLabel has been downloaded and verified. Tap Install to finish.",
                            "تم تنزيل التحديث$versionLabel والتحقق منه. اضغط تثبيت للإكمال."
                        ),
                        style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodyMedium,
                        color = if (isAr) semantic.arabicText else colors.onSurfaceVariant,
                        modifier = Modifier.testTag("update_ready_text")
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onInstallReady,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        ),
                        modifier = Modifier.testTag("update_install_ready_button")
                    ) {
                        Text(
                            text = tr("Install", "تثبيت"),
                            style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("update_ready_later_button")
                    ) {
                        Text(
                            text = tr("Later", "لاحقاً"),
                            style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            )
        }

        is UpdateUiState.NeedsInstallPermission -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = colors.surface,
                titleContentColor = colors.onSurface,
                textContentColor = colors.onSurfaceVariant,
                title = {
                    Text(
                        text = tr("Install Permission Required", "إذن التثبيت مطلوب"),
                        style = if (isAr) ArabicSublineStyle else MaterialTheme.typography.headlineSmall,
                        color = if (isAr) semantic.arabicText else colors.onSurface
                    )
                },
                text = {
                    Text(
                        text = tr(
                            "Please allow Almakhzanji Dictionary to install updates in device settings, then return to continue.",
                            "يرجى السماح لتطبيق معجم المخزنجي بتثبيت التحديثات من إعدادات الجهاز ثم العودة للمتابعة."
                        ),
                        style = if (isAr) ArabicBodyStyle else MaterialTheme.typography.bodyMedium,
                        color = if (isAr) semantic.arabicText else colors.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onOpenInstallPermissionSettings,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.secondary,
                            contentColor = colors.onSecondary
                        ),
                        modifier = Modifier.testTag("open_install_permission_button")
                    ) {
                        Text(
                            text = tr("Settings", "الإعدادات"),
                            style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = tr("Later", "لاحقاً"),
                            style = if (isAr) ArabicButtonStyle else MaterialTheme.typography.labelLarge,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            )
        }

        else -> Unit
    }
}
