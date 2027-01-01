package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.StaticLabels
import com.example.ui.components.AppIcons
import com.example.ui.theme.LocalSemanticColors

private data class CreditSource(
    val titleEn: String,
    val titleAr: String,
    val descriptionEn: String,
    val descriptionAr: String,
    val licenseEn: String?,
    val licenseAr: String?,
    val url: String?
)

private val openSources = listOf(
    CreditSource(
        titleEn = "Wiktionary",
        titleAr = "ويكاموس (Wiktionary)",
        descriptionEn = "Detailed definitions, parts of speech, idioms, and contextual examples via the open REST API.",
        descriptionAr = "مصدر التعريفات المفصلة، أقسام الكلام، والأمثلة السياقية عبر واجهة REST المفتوحة.",
        licenseEn = "License: CC BY-SA 4.0",
        licenseAr = "الترخيص: CC BY-SA 4.0",
        url = "https://creativecommons.org/licenses/by-sa/4.0/"
    ),
    CreditSource(
        titleEn = "Wikimedia Commons & Lingua Libre",
        titleAr = "ويكيميديا كومنز ولينجوا ليبر",
        descriptionEn = "Human native speaker pronunciation audio recordings in American and British English.",
        descriptionAr = "تسجيلات صوتية بشرية للنطق باللكنتين الأمريكية والبريطانية من متحدثين أصليين.",
        licenseEn = "License: CC BY-SA 4.0",
        licenseAr = "الترخيص: CC BY-SA 4.0",
        url = "https://commons.wikimedia.org/wiki/Commons:Lingua_Libre"
    ),
    CreditSource(
        titleEn = "Free Dictionary API",
        titleAr = "Free Dictionary API",
        descriptionEn = "Human US/UK audio pronunciations, IPA transcriptions, and core definitions.",
        descriptionAr = "النطق الصوتي البشري (US / UK)، الألفبائية الصوتية الدولية (IPA)، والتعريفات.",
        licenseEn = null,
        licenseAr = null,
        url = "https://dictionaryapi.dev/"
    ),
    CreditSource(
        titleEn = "Kokoro-82M Neural Voice",
        titleAr = "Kokoro-82M للنطق العصبي",
        descriptionEn = "Neural English US/UK pronunciation fallback generated via GitHub Actions and cached on demand as lightweight .opus audio.",
        descriptionAr = "نطق عصبي باللكنتين الأمريكية والبريطانية بصيغة .opus خفيفة يُنشأ ويُخزّن عند الطلب.",
        licenseEn = "License: Apache License 2.0",
        licenseAr = "الترخيص: Apache License 2.0",
        url = "https://huggingface.co/hexgrad/Kokoro-82M"
    ),
    CreditSource(
        titleEn = "sherpa-onnx",
        titleAr = "sherpa-onnx",
        descriptionEn = "Open-source ONNX speech synthesis runtime powering pre-generated voice clips.",
        descriptionAr = "محرك التوليد الصوتي مفتوح المصدر عبر ONNX لتوليد مقاطع النطق.",
        licenseEn = "License: Apache License 2.0",
        licenseAr = "الترخيص: Apache License 2.0",
        url = "https://github.com/k2-fsa/sherpa-onnx"
    ),
    CreditSource(
        titleEn = "eSpeak NG",
        titleAr = "eSpeak NG",
        descriptionEn = "Open-source phonemizer backend supporting English US/UK grapheme-to-phoneme conversion.",
        descriptionAr = "محول صوتيات مفتوح المصدر لدعم قواعد النطق الأمريكية والبريطانية.",
        licenseEn = "License: GPL-3.0",
        licenseAr = "الترخيص: GPL-3.0",
        url = "https://github.com/espeak-ng/espeak-ng"
    ),
    CreditSource(
        titleEn = "Tatoeba",
        titleAr = "Tatoeba",
        descriptionEn = "Bilingual English–Arabic example sentence corpus in real usage contexts.",
        descriptionAr = "مجموعة جمل الأمثلة الثنائية (الإنجليزية والعربية) في سياقات استخدام حقيقية.",
        licenseEn = "License: CC BY 2.0 FR",
        licenseAr = "الترخيص: CC BY 2.0 FR",
        url = "https://creativecommons.org/licenses/by/2.0/fr/"
    ),
    CreditSource(
        titleEn = "Datamuse API",
        titleAr = "Datamuse API",
        descriptionEn = "Synonyms, antonyms, collocations, prepositions, word families, and confusable words.",
        descriptionAr = "المترادفات، المتضادات، المتلازمات اللفظية، حروف الجر، عائلة الكلمة، والكلمات المتشابهة في النطق أو الكتابة.",
        licenseEn = null,
        licenseAr = null,
        url = "https://www.datamuse.com/api/"
    ),
    CreditSource(
        titleEn = "Princeton WordNet",
        titleAr = "Princeton WordNet",
        descriptionEn = "Semantic relations, hypernyms, and hyponyms powering the Datamuse lexical engine.",
        descriptionAr = "الروابط الدلالية والمفاهيم الأعم والأخص التي يعتمد عليها محرك Datamuse.",
        licenseEn = null,
        licenseAr = null,
        url = "https://wordnet.princeton.edu/"
    ),
    CreditSource(
        titleEn = "Open Multilingual WordNet",
        titleAr = "WordNet متعدد اللغات المفتوح (OMWN)",
        descriptionEn = "Multilingual Arabic–English lexical links and reverse translation synsets.",
        descriptionAr = "روابط معجمية متعددة اللغات بين العربية والإنجليزية ومترادفات الترجمة العكسية.",
        licenseEn = "Open Multilingual WordNet License",
        licenseAr = "رخصة Open Multilingual WordNet",
        url = "https://omwn.org/"
    ),
    CreditSource(
        titleEn = "MyMemory Translation API",
        titleAr = "MyMemory Translation API",
        descriptionEn = "Free community translation memory fallback for online lookups.",
        descriptionAr = "ذاكرة ترجمة مجتمعية مجانية تُستخدم كخيار احتياطي عند الاتصال بالإنترنت.",
        licenseEn = null,
        licenseAr = null,
        url = "https://mymemory.translated.net/"
    ),
    CreditSource(
        titleEn = "PDFBox-Android (Apache PDFBox)",
        titleAr = "PDFBox-Android (Apache PDFBox)",
        descriptionEn = "Efficient on-device page-by-page PDF text extraction with low memory overhead.",
        descriptionAr = "استخراج النصوص من ملفات PDF صفحة بصفحة محلياً على الجهاز بكفاءة ومن دون استهلاك مفرط للذاكرة.",
        licenseEn = "License: Apache License 2.0",
        licenseAr = "الترخيص: Apache License 2.0",
        url = "https://github.com/TomRoush/PdfBox-Android"
    ),
    CreditSource(
        titleEn = "On-Device Translation & Text Recognition",
        titleAr = "الترجمة المحلية والتعرف الضوئي على النصوص",
        descriptionEn = "Offline translation across 59+ languages and Latin-script OCR for images and scanned PDFs.",
        descriptionAr = "الترجمة المحلية لأكثر من 59 لغة، والتعرف الضوئي على الحروف اللاتينية في الصور وملفات PDF المصوّرة دون اتصال.",
        licenseEn = "Terms & Licenses",
        licenseAr = "الشروط والتراخيص",
        url = "https://developers.google.com/ml-kit/terms"
    ),
    CreditSource(
        titleEn = "Noto Naskh Arabic",
        titleAr = "خط Noto Naskh Arabic",
        descriptionEn = "Full unsubsetted Arabic typeface for clear vocalized tashkeel rendering across meanings, examples, and grammar.",
        descriptionAr = "خَطُّ نَسْخٍ عَرَبِيٌّ كَامِلٌ غَيْرُ مُخْتَصَرٍ لِعَرْضِ الحُرُوفِ العَرَبِيَّةِ وَالتَّشْكِيلِ بِوُضُوحٍ.",
        licenseEn = "License: SIL Open Font License 1.1",
        licenseAr = "الترخيص: رخصة الخط المفتوح SIL 1.1",
        url = "https://github.com/notofonts/arabic"
    ),
    CreditSource(
        titleEn = "Merriweather, Source Serif 4, Inter, Nunito & JetBrains Mono",
        titleAr = "خطوط Merriweather و Source Serif 4 و Inter و Nunito و JetBrains Mono",
        descriptionEn = "Bundled local Latin & monospace typefaces used for dictionary headwords, IPA phonetics, definitions, and UI labels.",
        descriptionAr = "مَجْمُوعَةُ خُطُوطٍ مَحَلِّيَّةٍ لِلْعَنَاوِينِ الإِنْجِلِيزِيَّةِ وَالنُّطْقِ الصَّوْتِيِّ (IPA) وَالتَّعْرِيفَاتِ وَوَاجِهَةِ التَّطْبِيقِ.",
        licenseEn = "License: SIL Open Font License 1.1",
        licenseAr = "الترخيص: رخصة الخط المفتوح SIL 1.1",
        url = "https://openfontlicense.org/"
    ),
    CreditSource(
        titleEn = "Selective Arabic Diacritizer",
        titleAr = "المُشَكِّلُ العَرَبِيُّ الِانْتِقَائِيُّ",
        descriptionEn = "High-confidence selective Arabic diacritizer (rules + lexicon) that preserves existing tashkeel and skips ambiguous homographs.",
        descriptionAr = "مُشَكِّلٌ عَرَبِيٌّ انْتِقَائِيٌّ عَالِي الثِّقَةِ يَحْفَظُ التَّشْكِيلَ المَوْجُودَ وَيَتَجَنَّبُ تَخْمِينَ الكَلِمَاتِ المُلْتَبِسَةِ.",
        licenseEn = "License: MIT License",
        licenseAr = "الترخيص: رخصة MIT",
        url = "https://opensource.org/license/mit"
    ),
    CreditSource(
        titleEn = "Coxhead (2000) Academic Word List",
        titleAr = "قائمة الكلمات الأكاديمية (Coxhead 2000)",
        descriptionEn = "Academic Word List (AWL) used to highlight high-frequency academic vocabulary in offline packs. Not an official ETS or IELTS list.",
        descriptionAr = "قَائِمَةُ الكَلِمَاتِ الأَكَادِيمِيَّةِ (AWL) المُسْتَخْدَمَةُ لِتَمْيِيزِ المُفْرَدَاتِ الأَكَادِيمِيَّةِ الشَّائِعَةِ.",
        licenseEn = "Academic Word List Source",
        licenseAr = "مصدر القائمة الأكاديمية",
        url = "https://www.wgtn.ac.nz/lals/resources/academicwordlist"
    ),
    CreditSource(
        titleEn = "Kaikki.org (English & Arabic Wiktionary)",
        titleAr = "Kaikki.org (بيانات ويكاموس الإنجليزية والعربية)",
        descriptionEn = "Structured offline dictionary extracts derived from English and Arabic Wiktionary entries.",
        descriptionAr = "مقتطفات معجمية مهيكلة للعمل دون اتصال مأخوذة من ويكاموس الإنجليزية والعربية.",
        licenseEn = "License: CC BY-SA 4.0",
        licenseAr = "الترخيص: CC BY-SA 4.0",
        url = "https://kaikki.org/"
    ),
    CreditSource(
        titleEn = "OPUS Global Voices (EN–AR)",
        titleAr = "مدونة OPUS Global Voices (إنجليزي–عربي)",
        descriptionEn = "News and media parallel sentence pairs tagged under the Media domain.",
        descriptionAr = "جمل متوازية إخبارية وإعلامية مصنفة ضمن مجال الإعلام.",
        licenseEn = "License: CC BY 3.0",
        licenseAr = "الترخيص: CC BY 3.0",
        url = "https://opus.nlpl.eu/GlobalVoices.php"
    ),
    CreditSource(
        titleEn = "OPUS EMEA (EN–AR)",
        titleAr = "مدونة OPUS EMEA الطبية (إنجليزي–عربي)",
        descriptionEn = "European Medicines Agency parallel corpus providing medical terminology and examples.",
        descriptionAr = "مدونة وكالة الأدوية الأوروبية لتوفير المصطلحات والأمثلة الطبية.",
        licenseEn = "License: EU Public Sector Reuse (CC BY 4.0-compatible)",
        licenseAr = "الترخيص: إعادة استخدام القطاع العام الأوروبي",
        url = "https://opus.nlpl.eu/EMEA.php"
    ),
    CreditSource(
        titleEn = "OPUS UNPC (EN–AR)",
        titleAr = "مدونة الأمم المتحدة OPUS UNPC (إنجليزي–عربي)",
        descriptionEn = "Official United Nations parallel records supporting political and legal expressions and examples.",
        descriptionAr = "الوثائق الرسمية المتوازية للأمم المتحدة لدعم التعبيرات والأمثلة السياسية والقانونية.",
        licenseEn = "License: UN Official Records / Public Reuse",
        licenseAr = "الترخيص: وثائق الأمم المتحدة الرسمية",
        url = "https://opus.nlpl.eu/UNPC.php"
    ),
    CreditSource(
        titleEn = "OPUS WikiMatrix (EN–AR)",
        titleAr = "مدونة OPUS WikiMatrix (إنجليزي–عربي)",
        descriptionEn = "High-confidence parallel sentence pairs mined from Wikipedia articles.",
        descriptionAr = "جمل متوازية عالية الدقة مستخلصة من مقالات ويكيبيديا.",
        licenseEn = "License: CC BY-SA 3.0",
        licenseAr = "الترخيص: CC BY-SA 3.0",
        url = "https://opus.nlpl.eu/WikiMatrix.php"
    ),
    CreditSource(
        titleEn = "OPUS OpenSubtitles (EN–AR)",
        titleAr = "مدونة OPUS OpenSubtitles (إنجليزي–عربي)",
        descriptionEn = "Filtered conversational parallel sentence pairs credited to OpenSubtitles.org.",
        descriptionAr = "جمل محادثة متوازية مُنقّاة منسوبة إلى OpenSubtitles.org.",
        licenseEn = "License: ODC-BY 1.0 (OpenSubtitles.org)",
        licenseAr = "الترخيص: ODC-BY 1.0 (OpenSubtitles.org)",
        url = "https://www.opensubtitles.org/"
    ),
    CreditSource(
        titleEn = "Helsinki-NLP OPUS-MT",
        titleAr = "نموذج Helsinki-NLP OPUS-MT",
        descriptionEn = "Open neural machine translation used in CI to fill missing glosses; all outputs are clearly labeled as machine translated (MT).",
        descriptionAr = "ترجمة آلية عصبية مفتوحة المصدر لملء التعريفات الناقصة؛ وجميع مخرجاتها موسومة بوضوح كترجمة آلية (MT).",
        licenseEn = "License: Apache-2.0 / CC BY 4.0",
        licenseAr = "الترخيص: Apache-2.0 / CC BY 4.0",
        url = "https://huggingface.co/Helsinki-NLP/opus-mt-en-ar"
    )
)

@Composable
fun SourcesCreditsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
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
                        .testTag("sources_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.onBackground
                    )
                }
                Column {
                    Text(
                        text = "Sources & Licenses",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onBackground
                    )
                    Text(
                        text = StaticLabels.arabicFor("Sources & Licenses").ifBlank { "المَصَادِرُ وَالتَّرَاخِيصُ" },
                        style = com.example.ui.theme.ArabicSublineStyle,
                        color = semantic.arabicText
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                openSources.forEach { source ->
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, semantic.divider)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = source.titleEn,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = source.titleAr,
                                    style = com.example.ui.theme.ArabicSublineStyle,
                                    color = semantic.arabicText
                                )
                                Text(
                                    text = source.descriptionEn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                                Text(
                                    text = source.descriptionAr,
                                    style = com.example.ui.theme.ArabicBodyStyle,
                                    color = semantic.arabicText
                                )
                                val licenseText = source.licenseEn
                                if (licenseText != null && source.url != null) {
                                    Row(
                                        modifier = Modifier
                                            .clickable {
                                                val uri = Uri.parse(source.url)
                                                runCatching {
                                                    CustomTabsIntent.Builder().build().launchUrl(context, uri)
                                                }.onFailure {
                                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                                }
                                            }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = licenseText,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.secondary
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = AppIcons.OpenInNew,
                                            contentDescription = null,
                                            tint = colors.secondary,
                                            modifier = Modifier.size(14.dp)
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
