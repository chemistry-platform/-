package com.example.core

import com.example.data.local.ReverseArabicEntryEntity
import com.example.domain.model.ArabicVocalizedGroup
import com.example.domain.model.ReverseEnglishMatch
import com.example.domain.model.SearchSuggestion
import java.util.Locale

/**
 * Selective Arabic Diacritizer (Built-in Lexicon & Morphological Rules, MIT License).
 *
 * Design principles:
 * 1. NEVER modify or overwrite a word token that already contains Arabic harakat.
 * 2. NEVER guess harakat on homographic / context-ambiguous words (e.g., مر, علم, كتب, ذهب, ملك).
 *    Leaving an ambiguous word unvocalized is always safer than displaying misleading vowels.
 * 3. Vocalize only high-confidence unambiguous function words, particles, adverbs, pronouns,
 *    prepositions, linguistic terms, and unambiguous nominal/adjectival stems (with safe ال / و / ف / ب / ل / ك).
 * 4. Bounded thread-safe LRU cache (512 entries) using standard LinkedHashMap so it runs cleanly
 *    both on Android and in JVM unit tests.
 */
object ArabicDiacritizer {

    private const val MAX_CACHE_ENTRIES = 512

    private val cacheLock = Any()
    private val selectiveCache = object : LinkedHashMap<String, String>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    private val TOKEN_REGEX = Regex("([\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]+)")

    /**
     * Unvocalized skeletons that map to multiple distinct vocalized words/POS/meanings
     * and therefore MUST NOT be guessed automatically without sentence-level disambiguation.
     */
    val AMBIGUOUS_SKELETONS: Set<String> = setOf(
        "مر", "علم", "كتب", "ذهب", "ملك", "شعر", "حمل", "عقد", "سلم", "قلم",
        "فصل", "امر", "خلق", "جمل", "رجل", "صبر", "دين", "عين", "يد", "قرا",
        "ضرب", "فتح", "قبل", "بعد", "قدر", "فهم", "عمل", "حب", "بر", "جد",
        "حرب", "صف", "نصر", "شكر", "ذكر", "فضل", "خير", "شر", "نفس", "قلب",
        "امل", "حكم", "وعد", "سعد", "جمع", "فرق", "حل", "رد", "عد", "مد",
        "شد", "حد", "سد", "ود", "نظم", "صلح", "سبل", "عرض", "طلب", "نظر",
        "سمع", "رفع", "وضع", "كسر", "نزل", "دخل", "خرج", "رجع", "جلس", "وقف",
        "سكن", "بدا", "بني", "سعي", "جري", "رمي", "دعا", "رجا", "نسي", "لقي",
        "اكل", "شرب", "لبس", "حفظ", "درس", "فعل", "قول", "قال", "كان", "صار",
        "زال", "ظل", "بات", "اضحي", "امسي", "اصبح", "وجد", "راي", "ظن", "حسب",
        "خال", "زعم", "جعل", "اتخذ", "منح", "اعطي", "وهب", "سال", "اجاب", "حمل",
        "نقل", "ارسل", "بعث", "ترك", "اخذ", "عاش", "مات", "نام", "قام", "طاف",
        "دار", "سار", "عاد", "فاز", "خسر", "نجح", "فشل", "بكي", "ضحك", "غضب",
        "فرح", "حزن", "خاف", "امن", "صدق", "كذب", "سرق", "قتل", "جرح", "عالج",
        "حرر", "سجن", "عاقب", "كافا", "بارك", "لعن", "حرم", "احل", "شرع", "سن",
        "نقد", "مدح", "ذم", "عاب", "لام", "عذر", "غفر", "تاب", "ندم", "رضي",
        "كره", "عشق", "مال", "رغب", "زهد", "قنع", "طمع", "بخل", "جاد", "انفق",
        "بذر", "قتّر", "جمع", "وزع", "قسم", "ضاعف", "نقص", "زاد", "كمل", "تم"
    )

    /**
     * Exact token -> vocalized Arabic for high-confidence, unambiguous words
     * (keyed by ArabicTextUtils.stripArabicDiacriticsKeepHamza and also normalized skeleton where unique).
     */
    private val UNAMBIGUOUS_WORDS: Map<String, String> = mapOf(
        // Pronouns & demonstratives & relative pronouns
        "أنا" to "أَنَا",
        "أنت" to "أَنْتَ",
        "أنتما" to "أَنْتُمَا",
        "أنتم" to "أَنْتُمْ",
        "أنتن" to "أَنْتُنَّ",
        "نحن" to "نَحْنُ",
        "هو" to "هُوَ",
        "هي" to "هِيَ",
        "هما" to "هُمَا",
        "هم" to "هُمْ",
        "هن" to "هُنَّ",
        "هذا" to "هَذَا",
        "هذه" to "هَذِهِ",
        "هؤلاء" to "هَؤُلَاءِ",
        "ذلك" to "ذَلِكَ",
        "تلك" to "تِلْكَ",
        "أولئك" to "أُولَئِكَ",
        "الذي" to "الَّذِي",
        "التي" to "الَّتِي",
        "الذين" to "الَّذِينَ",
        "اللواتي" to "اللَّوَاتِي",
        "اللاتي" to "اللَّاتِي",
        "اللذان" to "اللَّذَانِ",
        "اللتان" to "اللَّتَانِ",

        // Interrogatives & particles & conjunctions & prepositions
        "ماذا" to "مَاذَا",
        "لماذا" to "لِمَاذَا",
        "كيف" to "كَيْفَ",
        "متى" to "مَتَى",
        "أين" to "أَيْنَ",
        "هل" to "هَلْ",
        "كم" to "كَمْ",
        "في" to "فِي",
        "على" to "عَلَى",
        "إلى" to "إِلَى",
        "عن" to "عَنْ",
        "مع" to "مَعَ",
        "بين" to "بَيْنَ",
        "عند" to "عِنْدَ",
        "منذ" to "مُنْذُ",
        "حتى" to "حَتَّى",
        "نحو" to "نَحْوَ",
        "خلال" to "خِلَالَ",
        "أمام" to "أَمَامَ",
        "خلف" to "خَلْفَ",
        "وراء" to "وَرَاءَ",
        "فوق" to "فَوْقَ",
        "تحت" to "تَحْتَ",
        "حول" to "حَوْلَ",
        "ضد" to "ضِدَّ",
        "دون" to "دُونَ",
        "بدون" to "بِدُونِ",
        "سوى" to "سِوَى",
        "غير" to "غَيْرُ",
        "مثل" to "مِثْلَ",
        "لكن" to "لَكِنْ",
        "لكنّ" to "لَكِنَّ",
        "ثم" to "ثُمَّ",
        "أو" to "أَوْ",
        "أم" to "أَمْ",
        "بل" to "بَلْ",
        "لا" to "لَا",
        "نعم" to "نَعَمْ",
        "لم" to "لَمْ",
        "لن" to "لَنْ",
        "قد" to "قَدْ",
        "سوف" to "سَوْفَ",
        "إذا" to "إِذَا",
        "إن" to "إِنَّ",
        "أن" to "أَنَّ",
        "لأن" to "لِأَنَّ",
        "كأن" to "كَأَنَّ",
        "ليت" to "لَيْتَ",
        "لعل" to "لَعَلَّ",
        "كي" to "كَيْ",
        "لكي" to "لِكَيْ",
        "لو" to "لَوْ",
        "لولا" to "لَوْلَا",
        "كما" to "كَمَا",
        "بينما" to "بَيْنَمَا",
        "عندما" to "عِنْدَمَا",
        "حيث" to "حَيْثُ",
        "إذ" to "إِذْ",
        "ألا" to "أَلَا",
        "إلا" to "إِلَّا",
        "فقط" to "فَقَطْ",
        "أيضا" to "أَيْضاً",
        "أيضاً" to "أَيْضاً",
        "جدا" to "جِدّاً",
        "جداً" to "جِدّاً",
        "دائما" to "دَائِماً",
        "دائماً" to "دَائِماً",
        "أحيانا" to "أَحْيَاناً",
        "أحياناً" to "أَحْيَاناً",
        "غالبا" to "غَالِباً",
        "غالباً" to "غَالِباً",
        "عادة" to "عَادَةً",
        "يوميا" to "يَوْمِيّاً",
        "يومياً" to "يَوْمِيّاً",
        "سريعا" to "سَرِيعاً",
        "سريعاً" to "سَرِيعاً",
        "كثيرا" to "كَثِيراً",
        "كثيراً" to "كَثِيراً",
        "قليلا" to "قَلِيلاً",
        "قليلاً" to "قَلِيلاً",
        "معا" to "مَعاً",
        "معاً" to "مَعاً",
        "الآن" to "الْآنَ",
        "أمس" to "أَمْسِ",
        "غدا" to "غَداً",
        "غداً" to "غَداً",
        "اليوم" to "الْيَوْمَ",
        "هنا" to "هُنَا",
        "هناك" to "هُنَاكَ",
        "هنالك" to "هُنَالِكَ",
        "جميع" to "جَمِيعُ",
        "بعض" to "بَعْضُ",
        "كل" to "كُلُّ",
        "أكثر" to "أَكْثَرُ",
        "أقل" to "أَقَلُّ",
        "أفضل" to "أَفْضَلُ",
        "أسوأ" to "أَسْوَأُ",
        "أول" to "أَوَّلُ",
        "ثاني" to "ثَانِي",
        "آخر" to "آخَرُ",
        "جديد" to "جَدِيد",
        "قديم" to "قَدِيم",
        "كبير" to "كَبِير",
        "صغير" to "صَغِير",
        "طويل" to "طَوِيل",
        "قصير" to "قَصِير",
        "سريع" to "سَرِيع",
        "بطيء" to "بَطِيء",
        "جميل" to "جَمِيل",
        "قبيح" to "قَبِيح",
        "سعيد" to "سَعِيد",
        "حزين" to "حَزِين",
        "قوي" to "قَوِيّ",
        "ضعيف" to "ضَعِيف",
        "سهل" to "سَهْل",
        "صعب" to "صَعْب",
        "مهم" to "مُهِمّ",
        "ضروري" to "ضَرُورِيّ",
        "ممكن" to "مُمْكِن",
        "مستحيل" to "مُسْتَحِيل",
        "صحيح" to "صَحِيح",
        "خطأ" to "خَطَأ",
        "مختلف" to "مُخْتَلِف",
        "متشابه" to "مُتَشَابِه",
        "واضح" to "وَاضِح",
        "غامض" to "غَامِض",
        "حديث" to "حَدِيث",
        "مباشر" to "مُبَاشِر",
        "رسمي" to "رَسْمِيّ",
        "عام" to "عَامّ",
        "خاص" to "خَاصّ",

        // High-confidence unambiguous nouns & dictionary/grammar terms
        "كتاب" to "كِتَاب",
        "مكتبة" to "مَكْتَبَة",
        "مدرسة" to "مَدْرَسَة",
        "جامعة" to "جَامِعَة",
        "مستشفى" to "مُسْتَشْفَى",
        "سيارة" to "سَيَّارَة",
        "طائرة" to "طَائِرَة",
        "قطار" to "قِطَار",
        "شجرة" to "شَجَرَة",
        "شمس" to "شَمْس",
        "قمر" to "قَمَر",
        "سماء" to "سَمَاء",
        "أرض" to "أَرْض",
        "بحر" to "بَحْر",
        "نهر" to "نَهْر",
        "جبل" to "جَبَل",
        "طعام" to "طَعَام",
        "ماء" to "مَاء",
        "خبز" to "خُبْز",
        "قهوة" to "قَهْوَة",
        "شاي" to "شَاي",
        "حليب" to "حَلِيب",
        "بيت" to "بَيْت",
        "منزل" to "مَنْزِل",
        "غرفة" to "غُرْفَة",
        "باب" to "بَاب",
        "نافذة" to "نَافِذَة",
        "مكتب" to "مَكْتَب",
        "كرسي" to "كُرْسِيّ",
        "طاولة" to "طَاوِلَة",
        "لغة" to "لُغَة",
        "كلمة" to "كَلِمَة",
        "جملة" to "جُمْلَة",
        "عبارة" to "عِبَارَة",
        "معنى" to "مَعْنًى",
        "مثال" to "مِثَال",
        "مرادف" to "مُرَادِف",
        "مضاد" to "مُضَادّ",
        "قاعدة" to "قَاعِدَة",
        "سؤال" to "سُؤَال",
        "جواب" to "جَوَاب",
        "إجابة" to "إِجَابَة",
        "ترجمة" to "تَرْجَمَة",
        "قاموس" to "قَامُوس",
        "معجم" to "مُعْجَم",
        "نطق" to "نُطْق",
        "تعبير" to "تَعْبِير",
        "مفرد" to "مُفْرَد",
        "مثنى" to "مُثَنًّى",
        "مذكر" to "مُذَكَّر",
        "مؤنث" to "مُؤَنَّث",
        "ماضي" to "مَاضٍ",
        "مضارع" to "مُضَارِع",
        "مصدر" to "مَصْدَر",
        "فاعل" to "فَاعِل",
        "مفعول" to "مَفْعُول",
        "صفة" to "صِفَة",
        "ظرف" to "ظَرْف",
        "اسم" to "اِسْم",
        "فعل" to "فِعْل",
        "حرف" to "حَرْف",
        "تاريخ" to "تَارِيخ",
        "معلومات" to "مَعْلُومَات",
        "مشكلة" to "مُشْكِلَة",
        "نتيجة" to "نَتِيجَة",
        "سبب" to "سَبَب",
        "طريقة" to "طَرِيقَة",
        "فكرة" to "فِكْرَة",
        "قصة" to "قِصَّة",
        "حياة" to "حَيَاة",
        "عالم" to "عَالَم",
        "مدينة" to "مَدِينَة",
        "دولة" to "دَوْلَة",
        "بلد" to "بَلَد",
        "وطن" to "وَطَن",
        "شخص" to "شَخْص",
        "صديق" to "صَدِيق",
        "عائلة" to "عَائِلَة",
        "أسرة" to "أُسْرَة",
        "طفل" to "طِفْل",
        "طالب" to "طَالِب",
        "معلم" to "مُعَلِّم",
        "أستاذ" to "أُسْتَاذ",
        "طبيب" to "طَبِيب",
        "مهندس" to "مُهَنْدِس",
        "وقت" to "وَقْت",
        "ساعة" to "سَاعَة",
        "دقيقة" to "دَقِيقَة",
        "ثانية" to "ثَانِيَة",
        "أسبوع" to "أُسْبُوع",
        "شهر" to "شَهْر",
        "سنة" to "سَنَة",
        "صباح" to "صَبَاح",
        "مساء" to "مَسَاء",
        "ليل" to "لَيْل",
        "نهار" to "نَهَار",
        "مطر" to "مَطَر",
        "رياح" to "رِيَاح",
        "نار" to "نَار",
        "ضوء" to "ضَوْء",
        "نور" to "نُور",
        "ظلام" to "ظَلَام",
        "صوت" to "صَوْت",
        "لون" to "لَوْن",
        "شكل" to "شَكْل",
        "حجم" to "حَجْم",
        "سرعة" to "سُرْعَة",
        "قوة" to "قُوَّة",
        "طاقة" to "طَاقَة",
        "صحة" to "صِحَّة",
        "مرض" to "مَرَض",
        "دواء" to "دَوَاء",
        "حرية" to "حُرِّيَّة",
        "عدالة" to "عَدَالَة",
        "سلام" to "سَلَام",
        "نجاح" to "نَجَاح",
        "أهمية" to "أَهَمِّيَّة",
        "بداية" to "بِدَايَة",
        "نهاية" to "نِهَايَة",
        "مقدمة" to "مُقَدِّمَة",
        "خاتمة" to "خَاتِمَة",
        "تطبيق" to "تَطْبِيق",
        "برنامج" to "بَرْنَامَج",
        "حاسوب" to "حَاسُوب",
        "هاتف" to "هَاتِف",
        "رسالة" to "رِسَالَة",
        "صفحة" to "صَفْحَة",
        "ملف" to "مِلَفّ",
        "صورة" to "صُورَة",
        "مفتاح" to "مِفْتَاح",
        "طريق" to "طَرِيق",
        "شارع" to "شَارِع",
        "جسد" to "جَسَد",
        "رأس" to "رَأْس",
        "وجه" to "وَجْه",
        "أذن" to "أُذُن",
        "أنف" to "أَنْف",
        "فم" to "فَم",
        "أكل" to "أَكْل",
        "شرب" to "شُرْب",
        "نوم" to "نَوْم",
        "مشي" to "مَشْي",
        "جري" to "جَرْي",
        "قراءة" to "قِرَاءَة",
        "كتابة" to "كِتَابَة",
        "تحدث" to "تَحَدُّث",
        "استماع" to "اِسْتِمَاع",
        "دراسة" to "دِرَاسَة",
        "تعلم" to "تَعَلُّم",
        "تعليم" to "تَعْلِيم",
        "تفكير" to "تَفْكِير",
        "معرفة" to "مَعْرِفَة",
        "حقيقة" to "حَقِيقَة",
        "سفر" to "سَفَر",
        "رحلة" to "رِحْلَة",
        "مطار" to "مَطَار",
        "فندق" to "فُنْدُق",
        "سوق" to "سُوق",
        "متجر" to "مَتْجَر",
        "نقود" to "نُقُود",
        "مال" to "مَال",
        "سعر" to "سِعْر",
        "ثمن" to "ثَمَن",
        "هدية" to "هَدِيَّة",
        "شخصية" to "شَخْصِيَّة",
        "مستقبل" to "مُسْتَقْبَل",
        "حاضر" to "حَاضِر"
    )

    private val UNAMBIGUOUS_NOMINAL_STEMS: Map<String, String> = mapOf(
        "كتاب" to "كِتَاب",
        "مكتبة" to "مَكْتَبَة",
        "مدرسة" to "مَدْرَسَة",
        "جامعة" to "جَامِعَة",
        "مستشفى" to "مُسْتَشْفَى",
        "سيارة" to "سَيَّارَة",
        "طائرة" to "طَائِرَة",
        "قطار" to "قِطَار",
        "شجرة" to "شَجَرَة",
        "شمس" to "شَمْس",
        "قمر" to "قَمَر",
        "سماء" to "سَمَاء",
        "أرض" to "أَرْض",
        "بحر" to "بَحْر",
        "نهر" to "نَهْر",
        "جبل" to "جَبَل",
        "طعام" to "طَعَام",
        "ماء" to "مَاء",
        "خبز" to "خُبْز",
        "قهوة" to "قَهْوَة",
        "شاي" to "شَاي",
        "حليب" to "حَلِيب",
        "بيت" to "بَيْت",
        "منزل" to "مَنْزِل",
        "غرفة" to "غُرْفَة",
        "باب" to "بَاب",
        "نافذة" to "نَافِذَة",
        "مكتب" to "مَكْتَب",
        "كرسي" to "كُرْسِيّ",
        "طاولة" to "طَاوِلَة",
        "لغة" to "لُغَة",
        "كلمة" to "كَلِمَة",
        "جملة" to "جُمْلَة",
        "عبارة" to "عِبَارَة",
        "معنى" to "مَعْنًى",
        "مثال" to "مِثَال",
        "مرادف" to "مُرَادِف",
        "مضاد" to "مُضَادّ",
        "قاعدة" to "قَاعِدَة",
        "سؤال" to "سُؤَال",
        "جواب" to "جَوَاب",
        "إجابة" to "إِجَابَة",
        "ترجمة" to "تَرْجَمَة",
        "قاموس" to "قَامُوس",
        "معجم" to "مُعْجَم",
        "نطق" to "نُطْق",
        "تعبير" to "تَعْبِير",
        "تاريخ" to "تَارِيخ",
        "معلومات" to "مَعْلُومَات",
        "مشكلة" to "مُشْكِلَة",
        "نتيجة" to "نَتِيجَة",
        "سبب" to "سَبَب",
        "طريقة" to "طَرِيقَة",
        "فكرة" to "فِكْرَة",
        "قصة" to "قِصَّة",
        "حياة" to "حَيَاة",
        "عالم" to "عَالَم",
        "مدينة" to "مَدِينَة",
        "دولة" to "دَوْلَة",
        "بلد" to "بَلَد",
        "شخص" to "شَخْص",
        "صديق" to "صَدِيق",
        "عائلة" to "عَائِلَة",
        "أسرة" to "أُسْرَة",
        "طفل" to "طِفْل",
        "طالب" to "طَالِب",
        "معلم" to "مُعَلِّم",
        "أستاذ" to "أُسْتَاذ",
        "طبيب" to "طَبِيب",
        "مهندس" to "مُهَنْدِس",
        "وقت" to "وَقْت",
        "ساعة" to "سَاعَة",
        "دقيقة" to "دَقِيقَة",
        "ثانية" to "ثَانِيَة",
        "أسبوع" to "أُسْبُوع",
        "شهر" to "شَهْر",
        "سنة" to "سَنَة",
        "صباح" to "صَبَاح",
        "مساء" to "مَسَاء",
        "ليل" to "لَيْل",
        "نهار" to "نَهَار",
        "مطر" to "مَطَر",
        "رياح" to "رِيَاح",
        "نار" to "نَار",
        "ضوء" to "ضَوْء",
        "نور" to "نُور",
        "ظلام" to "ظَلَام",
        "صوت" to "صَوْت",
        "لون" to "لَوْن",
        "شكل" to "شَكْل",
        "حجم" to "حَجْم",
        "سرعة" to "سُرْعَة",
        "قوة" to "قُوَّة",
        "طاقة" to "طَاقَة",
        "صحة" to "صِحَّة",
        "مرض" to "مَرَض",
        "دواء" to "دَوَاء",
        "حرية" to "حُرِّيَّة",
        "عدالة" to "عَدَالَة",
        "سلام" to "سَلَام",
        "نجاح" to "نَجَاح",
        "بداية" to "بِدَايَة",
        "نهاية" to "نِهَايَة",
        "مقدمة" to "مُقَدِّمَة",
        "تطبيق" to "تَطْبِيق",
        "برنامج" to "بَرْنَامَج",
        "حاسوب" to "حَاسُوب",
        "هاتف" to "هَاتِف",
        "رسالة" to "رِسَالَة",
        "صفحة" to "صَفْحَة",
        "ملف" to "مِلَفّ",
        "صورة" to "صُورَة",
        "مفتاح" to "مِفْتَاح",
        "طريق" to "طَرِيق",
        "شارع" to "شَارِع",
        "حقيقة" to "حَقِيقَة",
        "سفر" to "سَفَر",
        "رحلة" to "رِحْلَة",
        "مطار" to "مَطَار",
        "فندق" to "فُنْدُق",
        "سوق" to "سُوق",
        "متجر" to "مَتْجَر",
        "نقود" to "نُقُود",
        "سعر" to "سِعْر",
        "ثمن" to "ثَمَن",
        "هدية" to "هَدِيَّة",
        "مستقبل" to "مُسْتَقْبَل",
        "حاضر" to "حَاضِر",
        "أبيض" to "أَبْيَض",
        "أسود" to "أَسْوَد",
        "أحمر" to "أَحْمَر",
        "أزرق" to "أَزْرَق",
        "أخضر" to "أَخْضَر",
        "أصفر" to "أَصْفَر",
        "سريع" to "سَرِيع",
        "بطيء" to "بَطِيء",
        "جديد" to "جَدِيد",
        "قديم" to "قَدِيم",
        "كبير" to "كَبِير",
        "صغير" to "صَغِير",
        "طويل" to "طَوِيل",
        "قصير" to "قَصِير",
        "جميل" to "جَمِيل",
        "سهل" to "سَهْل",
        "صعب" to "صَعْب",
        "مهم" to "مُهِمّ",
        "صحيح" to "صَحِيح",
        "واضح" to "وَاضِح"
    )

    private val SUN_LETTERS = setOf(
        'ت', 'ث', 'د', 'ذ', 'ر', 'ز', 'س', 'ش', 'ص', 'ض', 'ط', 'ظ', 'ل', 'ن'
    )

    private val UNAMBIGUOUS_NORM_FALLBACK: Map<String, String> by lazy {
        val grouped = HashMap<String, MutableSet<String>>()
        for ((k, v) in UNAMBIGUOUS_WORDS) {
            val normKey = ArabicTextUtils.normalizeArabicForMatching(k)
            if (normKey.isNotEmpty() && normKey !in AMBIGUOUS_SKELETONS) {
                grouped.getOrPut(normKey) { linkedSetOf() }.add(v)
            }
        }
        grouped.mapNotNull { (k, values) ->
            if (values.size == 1) k to values.first() else null
        }.toMap()
    }

    private val UNAMBIGUOUS_STEMS_NORM_FALLBACK: Map<String, String> by lazy {
        val grouped = HashMap<String, MutableSet<String>>()
        for ((k, v) in UNAMBIGUOUS_NOMINAL_STEMS) {
            val normKey = ArabicTextUtils.normalizeArabicForMatching(k)
            if (normKey.isNotEmpty() && normKey !in AMBIGUOUS_SKELETONS) {
                grouped.getOrPut(normKey) { linkedSetOf() }.add(v)
            }
        }
        grouped.mapNotNull { (k, values) ->
            if (values.size == 1) k to values.first() else null
        }.toMap()
    }

    private data class BuiltinReverseSeed(
        val vocalized: String,
        val englishWord: String,
        val pos: String,
        val definition: String,
        val rank: Int
    )

    /**
     * Built-in curated reverse Arabic entries for common homographs/ambiguous words
     * so multi-vocalization ambiguity detection and flexible search work offline out of the box
     * even before the GitHub dictionary pack is downloaded.
     */
    private val BUILTIN_AMBIGUOUS_BY_NORM: Map<String, List<BuiltinReverseSeed>> = mapOf(
        "مر" to listOf(
            BuiltinReverseSeed("مُرّ", "bitter", "adjective", "having a sharp, pungent, or disagreeable taste", 2100),
            BuiltinReverseSeed("مُرّ", "myrrh", "noun", "a bitter aromatic gum resin used in perfume and medicine", 9500),
            BuiltinReverseSeed("مَرَّ", "pass", "verb", "to move past, go by, or elapse", 420),
            BuiltinReverseSeed("مِرّ", "gall", "noun", "bile or bitter secretion (archaic/classical)", 14000)
        ),
        "علم" to listOf(
            BuiltinReverseSeed("عِلْم", "science", "noun", "systematic knowledge of the physical and natural world", 520),
            BuiltinReverseSeed("عِلْم", "knowledge", "noun", "facts, information, and skills acquired through learning", 560),
            BuiltinReverseSeed("عَلَم", "flag", "noun", "a piece of cloth used as the emblem of a country or group", 1450),
            BuiltinReverseSeed("عَلِمَ", "know", "verb", "to be aware of, learn, or have knowledge of", 180)
        ),
        "كتب" to listOf(
            BuiltinReverseSeed("كَتَبَ", "write", "verb", "to mark letters or words on a surface; to compose text", 240),
            BuiltinReverseSeed("كُتُب", "books", "noun", "plural of book; written or printed works", 410),
            BuiltinReverseSeed("كُتِبَ", "be written", "verb", "passive of write; to be inscribed or decreed", 1800)
        ),
        "ذهب" to listOf(
            BuiltinReverseSeed("ذَهَب", "gold", "noun", "a precious yellow metallic element", 890),
            BuiltinReverseSeed("ذَهَبَ", "go", "verb", "to move from one place to another; depart", 110)
        ),
        "ملك" to listOf(
            BuiltinReverseSeed("مَلِك", "king", "noun", "a male monarch or ruler of a kingdom", 780),
            BuiltinReverseSeed("مُلْك", "kingdom", "noun", "sovereignty, dominion, or realm", 1900),
            BuiltinReverseSeed("مُلْك", "property", "noun", "ownership or possession of land or goods", 2100),
            BuiltinReverseSeed("مَلَكَ", "own", "verb", "to possess or hold as property", 690),
            BuiltinReverseSeed("مَلَك", "angel", "noun", "a spiritual messenger or celestial being", 2400)
        ),
        "شعر" to listOf(
            BuiltinReverseSeed("شِعْر", "poetry", "noun", "literary work expressing ideas in verse and rhythm", 1600),
            BuiltinReverseSeed("شَعْر", "hair", "noun", "fine threadlike strands growing on the head or skin", 940),
            BuiltinReverseSeed("شَعَرَ", "feel", "verb", "to experience an emotion or physical sensation", 260)
        ),
        "حمل" to listOf(
            BuiltinReverseSeed("حَمْل", "pregnancy", "noun", "the condition of carrying a developing child", 2200),
            BuiltinReverseSeed("حِمْل", "load", "noun", "a heavy weight or cargo being carried", 1400),
            BuiltinReverseSeed("حَمَل", "lamb", "noun", "a young sheep", 3600),
            BuiltinReverseSeed("حَمَلَ", "carry", "verb", "to support and move something from one place to another", 480)
        ),
        "عقد" to listOf(
            BuiltinReverseSeed("عَقْد", "contract", "noun", "a binding legal agreement between parties", 1100),
            BuiltinReverseSeed("عَقْد", "decade", "noun", "a period of ten years", 1700),
            BuiltinReverseSeed("عِقْد", "necklace", "noun", "an ornamental chain worn around the neck", 4500),
            BuiltinReverseSeed("عَقَدَ", "hold", "verb", "to convene a meeting or tie a knot", 740)
        ),
        "سلم" to listOf(
            BuiltinReverseSeed("سِلْم", "peace", "noun", "freedom from conflict or war", 920),
            BuiltinReverseSeed("سُلَّم", "ladder", "noun", "a structure with rungs used for climbing", 3100),
            BuiltinReverseSeed("سَلَّمَ", "deliver", "verb", "to hand over, greet, or surrender safely", 880)
        ),
        "جمل" to listOf(
            BuiltinReverseSeed("جَمَل", "camel", "noun", "a large desert mammal with humps", 4200),
            BuiltinReverseSeed("جُمَل", "sentences", "noun", "plural of sentence; grammatical clauses", 2300)
        ),
        "رجل" to listOf(
            BuiltinReverseSeed("رَجُل", "man", "noun", "an adult male human being", 190),
            BuiltinReverseSeed("رِجْل", "foot", "noun", "the lower extremity of the leg below the ankle", 610)
        ),
        "قلم" to listOf(
            BuiltinReverseSeed("قَلَم", "pen", "noun", "an instrument for writing or drawing with ink", 1150),
            BuiltinReverseSeed("قَلَّمَ", "trim", "verb", "to cut away irregular or excess branches/nails", 4900)
        ),
        "فصل" to listOf(
            BuiltinReverseSeed("فَصْل", "season", "noun", "one of the four divisions of the year", 1200),
            BuiltinReverseSeed("فَصْل", "chapter", "noun", "a main division of a book or classroom", 1300),
            BuiltinReverseSeed("فَصَلَ", "separate", "verb", "to divide or disconnect two things", 960)
        ),
        "امر" to listOf(
            BuiltinReverseSeed("أَمْر", "command", "noun", "an authoritative order or matter", 640),
            BuiltinReverseSeed("أَمَرَ", "order", "verb", "to give an authoritative instruction", 530)
        )
    )

    /**
     * Selectively vocalizes unambiguous Arabic tokens in [text].
     * Any token that already contains Arabic harakat or is potentially ambiguous is preserved untouched.
     */
    fun diacritizeSelective(text: String): String {
        if (text.isBlank() || !ArabicTextUtils.containsArabicLetters(text)) return text
        synchronized(cacheLock) {
            selectiveCache[text]?.let { return it }
        }

        val result = TOKEN_REGEX.replace(text) { match ->
            diacritizeTokenIfSafe(match.value)
        }

        synchronized(cacheLock) {
            selectiveCache[text] = result
        }
        return result
    }

    fun stripDiacritics(text: String): String =
        ArabicTextUtils.stripArabicDiacriticsKeepHamza(text)

    fun builtinReverseRows(normalizedArabic: String): List<ReverseArabicEntryEntity> {
        val seeds = BUILTIN_AMBIGUOUS_BY_NORM[normalizedArabic] ?: return emptyList()
        return seeds.map { seed ->
            ReverseArabicEntryEntity(
                normalizedArabic = normalizedArabic,
                vocalizedArabic = ArabicTextUtils.canonicalizeArabicWithDiacritics(seed.vocalized),
                englishWord = seed.englishWord,
                partOfSpeech = seed.pos,
                englishDefinition = seed.definition,
                frequencyRank = seed.rank,
                source = "lexicon"
            )
        }
    }

    fun lookupAmbiguousGroups(rawQuery: String): List<ArabicVocalizedGroup> {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return emptyList()
        val norm = ArabicTextUtils.normalizeArabicForMatching(trimmed)
        val rows = builtinReverseRows(norm)
        if (rows.isEmpty()) return emptyList()
        val hasTashkeel = ArabicTextUtils.hasArabicDiacritics(trimmed)
        val canonicalExact = ArabicTextUtils.canonicalizeArabicWithDiacritics(trimmed)

        return rows.groupBy { it.vocalizedArabic }
            .map { (voc, items) ->
                val matches = items.map { r ->
                    ReverseEnglishMatch(
                        englishWord = r.englishWord,
                        partOfSpeech = r.partOfSpeech,
                        englishDefinition = r.englishDefinition,
                        source = r.source
                    )
                }
                ArabicVocalizedGroup(
                    vocalizedForm = voc,
                    normalizedForm = norm,
                    matches = matches
                ) to (items.minOfOrNull { it.frequencyRank } ?: Int.MAX_VALUE)
            }
            .sortedWith(
                compareBy<Pair<ArabicVocalizedGroup, Int>> {
                    if (hasTashkeel && it.first.vocalizedForm == canonicalExact) 0 else 1
                }.thenBy { it.second }.thenBy { it.first.vocalizedForm }
            )
            .map { it.first }
    }

    fun builtinSearchSuggestions(query: String, limit: Int = 20): List<SearchSuggestion> {
        val trimmed = query.trim()
        if (trimmed.isBlank() || !ArabicTextUtils.containsArabicLetters(trimmed)) return emptyList()
        val normQuery = ArabicTextUtils.normalizeArabicForMatching(trimmed)
        if (normQuery.isEmpty()) return emptyList()

        val out = ArrayList<SearchSuggestion>()
        for ((normKey, seeds) in BUILTIN_AMBIGUOUS_BY_NORM) {
            if (normKey == normQuery || normKey.startsWith(normQuery) || normKey.endsWith(normQuery) || normKey.contains(normQuery)) {
                val groupedByVoc = seeds.groupBy {
                    ArabicTextUtils.canonicalizeArabicWithDiacritics(it.vocalized)
                }
                groupedByVoc.forEach { (vocForm, entries) ->
                    val bestRank = entries.minOfOrNull { it.rank } ?: Int.MAX_VALUE
                    val preview = entries.groupBy { LinguisticRanker.abbreviatePosTag(it.pos) }
                        .entries
                        .joinToString("؛ ") { (abbr, items) ->
                            val words = items.joinToString("؛ ") { it.englishWord }
                            if (abbr.isNotBlank()) "$abbr $words" else words
                        }
                    out.add(
                        SearchSuggestion(
                            word = vocForm,
                            partOfSpeech = entries.firstOrNull()?.pos.orEmpty(),
                            summaryDefinition = preview,
                            posPreview = preview,
                            frequencyRank = bestRank,
                            isArabic = true,
                            isLocal = true
                        )
                    )
                }
            }
        }
        return out.sortedWith(
            compareBy<SearchSuggestion> { sug ->
                val norm = ArabicTextUtils.normalizeArabicForMatching(sug.word)
                when {
                    norm == normQuery -> 0
                    norm.startsWith(normQuery) -> 1
                    norm.endsWith(normQuery) -> 2
                    else -> 3
                }
            }.thenBy { it.frequencyRank }.thenBy { it.word.length }
        ).take(limit)
    }

    fun cacheSizeForTest(): Int = synchronized(cacheLock) { selectiveCache.size }

    fun clearCacheForTest() {
        synchronized(cacheLock) {
            selectiveCache.clear()
        }
    }

    private fun diacritizeTokenIfSafe(token: String): String {
        if (token.isEmpty()) return token
        // Never alter tokens that already have explicit Arabic diacritics.
        if (ArabicTextUtils.hasArabicDiacritics(token)) return token

        val stripped = ArabicTextUtils.stripArabicDiacriticsKeepHamza(token)
        val norm = ArabicTextUtils.normalizeArabicForMatching(stripped)
        if (norm in AMBIGUOUS_SKELETONS) return token

        UNAMBIGUOUS_WORDS[stripped]?.let { return it }
        UNAMBIGUOUS_NORM_FALLBACK[norm]?.let { return it }

        // Check definite article الـ + unambiguous stem
        if (stripped.startsWith("ال") && stripped.length > 3) {
            val stem = stripped.substring(2)
            val stemNorm = ArabicTextUtils.normalizeArabicForMatching(stem)
            if (stemNorm !in AMBIGUOUS_SKELETONS) {
                val vocStem = UNAMBIGUOUS_NOMINAL_STEMS[stem] ?: UNAMBIGUOUS_STEMS_NORM_FALLBACK[stemNorm]
                if (vocStem != null) {
                    return applyDefiniteArticle(vocStem)
                }
            }
        }

        // Check safe single-letter proclitics: وَ / فَ / بِ / لِ / كَ
        if (stripped.length > 3) {
            val prefixChar = stripped[0]
            val prefixVoc = when (prefixChar) {
                'و' -> "وَ"
                'ف' -> "فَ"
                'ب' -> "بِ"
                'ل' -> "لِ"
                'ك' -> "كَ"
                else -> null
            }
            if (prefixVoc != null) {
                val remainder = stripped.substring(1)
                val remNorm = ArabicTextUtils.normalizeArabicForMatching(remainder)
                if (remNorm !in AMBIGUOUS_SKELETONS) {
                    if (remainder.startsWith("ال") && remainder.length > 3 && prefixChar != 'ل') {
                        val innerStem = remainder.substring(2)
                        val innerNorm = ArabicTextUtils.normalizeArabicForMatching(innerStem)
                        val vocStem = UNAMBIGUOUS_NOMINAL_STEMS[innerStem]
                            ?: UNAMBIGUOUS_STEMS_NORM_FALLBACK[innerNorm]
                        if (vocStem != null) {
                            return prefixVoc + applyDefiniteArticle(vocStem)
                        }
                    } else {
                        val vocStem = UNAMBIGUOUS_NOMINAL_STEMS[remainder]
                            ?: UNAMBIGUOUS_STEMS_NORM_FALLBACK[remNorm]
                        if (vocStem != null) {
                            return prefixVoc + vocStem
                        }
                    }
                }
            }
        }

        // Default safe behavior: preserve unvocalized token when uncertain
        return token
    }

    private fun applyDefiniteArticle(vocalizedStem: String): String {
        val firstLetter = vocalizedStem.firstOrNull() ?: return "ال$vocalizedStem"
        return if (firstLetter in SUN_LETTERS && (vocalizedStem.length < 2 || vocalizedStem[1] != '\u0651')) {
            "ال" + firstLetter + "\u0651" + vocalizedStem.substring(1)
        } else {
            "الْ$vocalizedStem"
        }
    }
}
