package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ArabicBodyStyle
import com.example.ui.theme.ArabicSublineStyle
import com.example.ui.theme.LocalSemanticColors

private data class PrivacySection(
    val titleEn: String,
    val titleAr: String,
    val bodyEn: String,
    val bodyAr: String
)

private val privacySections = listOf(
    PrivacySection(
        titleEn = "1. Data We Collect",
        titleAr = "١. البيانات التي نجمعها",
        bodyEn = "When you register or use your account, we collect only your full name (three parts), phone number, birth date, last seen timestamp, and app version.",
        bodyAr = "عند التسجيل أو استخدام حسابك، نجمع فقط الاسم الثلاثي كاملاً، رقم الهاتف، تاريخ الميلاد، وقت آخر ظهور، وإصدار التطبيق."
    ),
    PrivacySection(
        titleEn = "2. Why We Collect It",
        titleAr = "٢. سبب جمع هذه البيانات",
        bodyEn = "We use this information solely to create and verify your account, allow you to sign in across your devices, maintain session security, and enforce access control. The app owner can view the registered name, phone number, and birth date for account management.",
        bodyAr = "نستخدم هذه البيانات فقط لإنشاء حسابك والتحقق منه، وتمكينك من تسجيل الدخول عبر أجهزتك، وحماية الجلسة، وضبط صلاحية الوصول. ويمكن لمالك التطبيق الاطلاع على الاسم المسجل ورقم الهاتف وتاريخ الميلاد لإدارة الحسابات."
    ),
    PrivacySection(
        titleEn = "3. Storage & No Sharing",
        titleAr = "٣. التخزين وعدم المشاركة",
        bodyEn = "Your account data is stored securely in our Supabase database over encrypted HTTPS connections. It is never sold, rented, or shared with advertisers or third parties, and the app contains no analytics or tracking.",
        bodyAr = "تُحفظ بيانات حسابك بشكل آمن في قاعدة بيانات Supabase عبر اتصال HTTPS مشفر. ولا يتم بيعها أو تأجيرها أو مشاركتها مع أي جهة خارجية أو معلنين، ولا يحتوي التطبيق على أي أدوات تتبع أو تحليلات."
    ),
    PrivacySection(
        titleEn = "4. How to Delete Your Account",
        titleAr = "٤. كيفية حذف حسابك وبياناتك",
        bodyEn = "You can permanently delete your account at any time from Settings → Account → Delete my account. Deleting your account immediately removes your record and sessions from Supabase and clears your local session and saved app data.",
        bodyAr = "يمكنك حذف حسابك نهائياً في أي وقت من الإعدادات ← الحساب ← حذف حسابي. يؤدي الحذف إلى إزالة بياناتك وجلساتك فوراً من قاعدة البيانات ومسح الجلسة والبيانات المحلية من جهازك."
    )
)

@Composable
fun PrivacyPolicyScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("privacy_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.onBackground
                    )
                }
                Column {
                    Text(
                        text = "Privacy Policy",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onBackground
                    )
                    Text(
                        text = "سياسة الخصوصية",
                        style = ArabicSublineStyle,
                        color = semantic.arabicText
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                privacySections.forEach { section ->
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, semantic.divider)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = section.titleEn,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.onSurface
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = section.titleAr,
                                        style = ArabicSublineStyle,
                                        color = semantic.arabicText,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = section.bodyEn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Text(
                                        text = section.bodyAr,
                                        style = ArabicBodyStyle,
                                        color = semantic.arabicText,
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
}
