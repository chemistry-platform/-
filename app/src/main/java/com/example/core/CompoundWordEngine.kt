package com.example.core

import com.example.domain.model.ArabicVocalizedGroup
import com.example.domain.model.CompoundPart
import com.example.domain.model.CompoundSummaryItem
import com.example.domain.model.CompoundWordInfo
import com.example.domain.model.PosSenseGroup
import com.example.domain.model.ReverseEnglishMatch
import com.example.domain.model.SenseItem
import com.example.domain.model.SenseSource
import com.example.domain.model.TatoebaSentence
import com.example.domain.model.WordEntry
import java.util.Locale

object CompoundWordEngine {

    private val UNICODE_HYPHENS = Regex("[‐‑‒–—−]")
    private val MULTI_SPACE = Regex("\\s+")
    private val HYPHEN_SPACES = Regex("\\s*-\\s*")

    fun normalizeCompoundKey(raw: String): String {
        return raw.trim()
            .lowercase(Locale.US)
            .replace(UNICODE_HYPHENS, "-")
            .replace(MULTI_SPACE, " ")
            .replace(HYPHEN_SPACES, "-")
            .trim('.', ',', ';', ':', '!', '?', '"', '\'', '(', ')')
    }

    fun collapseCompoundKey(raw: String): String {
        return normalizeCompoundKey(raw)
            .replace("-", "")
            .replace(" ", "")
    }

    data class GoldenCompoundRecord(
        val info: CompoundWordInfo,
        val rank: Int,
        val arTriggers: List<String> = emptyList()
    )

    private val GOLDEN_RECORDS: List<GoldenCompoundRecord> = listOf(
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "hand-made",
                variants = listOf("handmade", "hand made"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + past participle",
                formulaAr = "اسم + اسم مفعول",
                parts = listOf(
                    CompoundPart("hand", "يَد", "noun"),
                    CompoundPart("made", "مَصْنُوع", "past participle")
                ),
                arabicMeaning = "مَصْنُوعٌ يَدَوِيّاً؛ صُنْعٌ يَدَوِيٌّ",
                englishDefinition = "Made by hand rather than by a machine.",
                explanationArabic = "مَصْنُوعٌ بِالْيَدِ وَلَيْسَ بِالْآلَةِ.",
                example = "She bought a hand-made ceramic vase.",
                exampleArabic = "اِشْتَرَتْ مَزْهَرِيَّةً خَزَفِيَّةً مَصْنُوعَةً يَدَوِيّاً."
            ),
            rank = 1200,
            arTriggers = listOf("مصنوع يدويا", "صنع يدوي", "مصنوع باليد")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "human-made",
                variants = listOf("human made", "humanmade"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + past participle",
                formulaAr = "اسم + اسم مفعول",
                parts = listOf(
                    CompoundPart("human", "بَشَرِيّ", "noun"),
                    CompoundPart("made", "مَصْنُوع", "past participle")
                ),
                arabicMeaning = "مِنْ صُنْعِ الْإِنْسَانِ؛ اصْطِنَاعِيٌّ",
                englishDefinition = "Created or caused by humans rather than occurring naturally.",
                explanationArabic = "مُحْدَثٌ أَوْ مَصْنُوعٌ بِفِعْلِ الْبَشَرِ وَلَيْسَ طَبِيعِيّاً.",
                example = "Climate scientists study both natural and human-made changes.",
                exampleArabic = "يَدْرُسُ عُلَمَاءُ الْمُنَاخِ التَّغَيُّرَاتِ الطَّبِيعِيَّةَ وَالَّتِي مِنْ صُنْعِ الْإِنْسَانِ."
            ),
            rank = 1450,
            arTriggers = listOf("من صنع الانسان", "صنع الانسان", "بشري الصنع")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "breathtaking",
                variants = listOf("breath-taking", "breath taking"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + present participle",
                formulaAr = "اسم + اسم فاعل",
                parts = listOf(
                    CompoundPart("breath", "نَفَس", "noun"),
                    CompoundPart("taking", "آخِذ", "present participle")
                ),
                arabicMeaning = "يَخْطِفُ الْأَنْفَاسَ؛ خَلَّابٌ؛ مُذْهِلٌ",
                englishDefinition = "Astonishing, awe-inspiring, or extraordinarily beautiful.",
                explanationArabic = "شَدِيدُ الْجَمَالِ أَوِ الرَّوْعَةِ بِحَيْثُ يَخْطِفُ الْأَنْفَاسَ.",
                example = "The view from the mountain peak was breathtaking.",
                exampleArabic = "كَانَ الْمَنْظَرُ مِنْ قِمَّةِ الْجَبَلِ يَخْطِفُ الْأَنْفَاسَ."
            ),
            rank = 1500,
            arTriggers = listOf("يخطف الانفاس", "خاطف للانفاس", "خلاب")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "well-known",
                variants = listOf("well known"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "adverb + past participle",
                formulaAr = "ظرف + اسم مفعول",
                parts = listOf(
                    CompoundPart("well", "جَيِّداً", "adverb"),
                    CompoundPart("known", "مَعْرُوف", "past participle")
                ),
                arabicMeaning = "مَعْرُوفٌ جَيِّداً؛ مَشْهُورٌ",
                englishDefinition = "Widely or generally known and recognized by many people.",
                explanationArabic = "مَشْهُورٌ وَمَعْرُوفٌ عَلَى نِطَاقٍ وَاسِعٍ.",
                example = "He is a well-known author of historical novels.",
                exampleArabic = "هُوَ مُؤَلِّفٌ مَعْرُوفٌ لِلرِّوَايَاتِ التَّارِيخِيَّةِ."
            ),
            rank = 900,
            arTriggers = listOf("معروف جيدا", "مشهور جيدا")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "long-term",
                variants = listOf("long term"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "adjective + noun",
                formulaAr = "صفة + اسم",
                parts = listOf(
                    CompoundPart("long", "طَوِيل", "adjective"),
                    CompoundPart("term", "أَمَد", "noun")
                ),
                arabicMeaning = "طَوِيلُ الْأَمَدِ؛ بَعِيدُ الْمَدَى",
                englishDefinition = "Occurring over or relating to a long period of time.",
                explanationArabic = "مُمْتَدٌّ لِفَتْرَةٍ زَمَنِيَّةٍ طَوِيلَةٍ.",
                example = "Investing in education brings long-term benefits.",
                exampleArabic = "يُحَقِّقُ الِاسْتِثْمَارُ فِي التَّعْلِيمِ فَوَائِدَ طَوِيلَةَ الْأَمَدِ."
            ),
            rank = 850,
            arTriggers = listOf("طويل الامد", "طويل المدى", "بعيد المدى")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "eco-friendly",
                variants = listOf("eco friendly", "ecofriendly"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "prefix + adjective",
                formulaAr = "بادئة + صفة",
                parts = listOf(
                    CompoundPart("eco", "بِيئِيّ", "prefix"),
                    CompoundPart("friendly", "صَدِيق", "adjective")
                ),
                arabicMeaning = "صَدِيقٌ لِلْبِيئَةِ",
                englishDefinition = "Not harmful to the environment; environmentally safe.",
                explanationArabic = "غَيْرُ ضَارٍّ بِالْبِيئَةِ وَيُحَافِظُ عَلَيْهَا.",
                example = "They switched to eco-friendly packaging materials.",
                exampleArabic = "اِنْتَقَلُوا إِلَى مَوَادِّ تَغْلِيفٍ صَدِيقَةٍ لِلْبِيئَةِ."
            ),
            rank = 1600,
            arTriggers = listOf("صديق للبيئه", "صديقه للبيئه", "محافظ علي البيئه")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "short-term",
                variants = listOf("short term"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "adjective + noun",
                formulaAr = "صفة + اسم",
                parts = listOf(
                    CompoundPart("short", "قَصِير", "adjective"),
                    CompoundPart("term", "أَمَد", "noun")
                ),
                arabicMeaning = "قَصِيرُ الْأَمَدِ",
                englishDefinition = "Relating to or lasting for only a brief period.",
                explanationArabic = "مَقْصُورٌ عَلَى مُدَّةٍ زَمَنِيَّةٍ قَصِيرَةٍ.",
                example = "This is only a short-term solution.",
                exampleArabic = "هَذَا مُجَرَّدُ حَلٍّ قَصِيرِ الْأَمَدِ."
            ),
            rank = 1100,
            arTriggers = listOf("قصير الامد", "قصير المدى")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "up-to-date",
                variants = listOf("up to date"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "adverb + preposition + noun",
                formulaAr = "عبارة وصفية مركبة",
                parts = listOf(
                    CompoundPart("up", "حَتَّى", "adverb"),
                    CompoundPart("to", "إِلَى", "preposition"),
                    CompoundPart("date", "تَارِيخ", "noun")
                ),
                arabicMeaning = "مُحَدَّثٌ؛ مُوَاكِبٌ لِلْعَصْرِ",
                englishDefinition = "Incorporating the latest information, technology, or style.",
                explanationArabic = "مُتَضَمِّنٌ لِأَحْدَثِ الْمَعْلُومَاتِ أَوِ التَّطَوُّرَاتِ.",
                example = "Always keep your software up-to-date.",
                exampleArabic = "حَافِظْ دَائِماً عَلَى تَحْدِيثِ بَرَامِجِكَ."
            ),
            rank = 1300,
            arTriggers = listOf("مواكب للعصر", "محدث")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "open-minded",
                variants = listOf("open minded"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "adjective + noun-ed",
                formulaAr = "صفة + اسم",
                parts = listOf(
                    CompoundPart("open", "مُنْفَتِح", "adjective"),
                    CompoundPart("minded", "عَقْل", "noun-ed")
                ),
                arabicMeaning = "مُنْفَتِحُ الْعَقْلِ؛ مُتَقَبِّلٌ لِلْآرَاءِ",
                englishDefinition = "Willing to consider new ideas and different viewpoints.",
                explanationArabic = "مُسْتَعِدٌّ لِسَمَاعِ الْأَفْكَارِ الْجَدِيدَةِ وَمُنَاقَشَتِهَا دُونَ تَعَصُّبٍ.",
                example = "Try to stay open-minded during the debate.",
                exampleArabic = "حَاوِلْ أَنْ تَبْقَى مُنْفَتِحَ الْعَقْلِ أَثْنَاءَ النِّقَاشِ."
            ),
            rank = 1700,
            arTriggers = listOf("منفتح العقل", "متفتح الذهن")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "world-famous",
                variants = listOf("world famous"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + adjective",
                formulaAr = "اسم + صفة",
                parts = listOf(
                    CompoundPart("world", "عَالَم", "noun"),
                    CompoundPart("famous", "مَشْهُور", "adjective")
                ),
                arabicMeaning = "شَهِيرٌ عَالَمِيّاً",
                englishDefinition = "Known and admired throughout the entire world.",
                explanationArabic = "مَعْرُوفٌ وَمَشْهُورٌ فِي جَمِيعِ أَنْحَاءِ الْعَالَمِ.",
                example = "Cairo is home to world-famous ancient monuments.",
                exampleArabic = "تَضُمُّ الْقَاهِرَةُ آثَاراً قَدِيمَةً شَهِيرَةً عَالَمِيّاً."
            ),
            rank = 1800,
            arTriggers = listOf("شهير عالميا", "مشهور عالميا")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "ice-cold",
                variants = listOf("ice cold"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + adjective",
                formulaAr = "اسم + صفة",
                parts = listOf(
                    CompoundPart("ice", "ثَلْج", "noun"),
                    CompoundPart("cold", "بَارِد", "adjective")
                ),
                arabicMeaning = "بَارِدٌ كَالثَّلْجِ؛ مُثَلَّجٌ",
                englishDefinition = "Extremely cold, as cold as ice.",
                explanationArabic = "شَدِيدُ الْبُرُودَةِ مِثْلَ الثَّلْجِ.",
                example = "Nothing beats a glass of ice-cold water in summer.",
                exampleArabic = "لَا شَيْءَ يَعْدِلُ كُوباً مِنَ الْمَاءِ الْبَارِدِ كَالثَّلْجِ فِي الصَّيْفِ."
            ),
            rank = 2200,
            arTriggers = listOf("بارد كالثلج", "مثلج")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "brand-new",
                variants = listOf("brand new"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + adjective",
                formulaAr = "اسم + صفة",
                parts = listOf(
                    CompoundPart("brand", "نَار/وَسْم", "noun"),
                    CompoundPart("new", "جَدِيد", "adjective")
                ),
                arabicMeaning = "جَدِيدٌ تَمَاماً",
                englishDefinition = "Completely new and unused.",
                explanationArabic = "جَدِيدٌ كُلِّيّاً وَلَمْ يُسْتَعْمَلْ مِنْ قَبْلُ.",
                example = "They moved into a brand-new apartment.",
                exampleArabic = "اِنْتَقَلُوا إِلَى شَقَّةٍ جَدِيدَةٍ تَمَاماً."
            ),
            rank = 1150,
            arTriggers = listOf("جديد تماما")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "full-time",
                variants = listOf("full time"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "adjective + noun",
                formulaAr = "صفة + اسم",
                parts = listOf(
                    CompoundPart("full", "كَامِل", "adjective"),
                    CompoundPart("time", "دَوَام/وَقْت", "noun")
                ),
                arabicMeaning = "بِدَوَامٍ كَامِلٍ",
                englishDefinition = "Working or involving the full standard number of hours.",
                explanationArabic = "عَمَلٌ أَوْ دِرَاسَةٌ طِوَالَ سَاعَاتِ الدَّوَامِ الرَّسْمِيِّ.",
                example = "She found a full-time engineering job.",
                exampleArabic = "وَجَدَتْ وَظِيفَةَ هَنْدَسَةٍ بِدَوَامٍ كَامِلٍ."
            ),
            rank = 1050,
            arTriggers = listOf("بدوام كامل", "دوام كامل")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "part-time",
                variants = listOf("part time"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + noun",
                formulaAr = "اسم + اسم",
                parts = listOf(
                    CompoundPart("part", "جُزْء", "noun"),
                    CompoundPart("time", "دَوَام/وَقْت", "noun")
                ),
                arabicMeaning = "بِدَوَامٍ جُزْئِيٍّ",
                englishDefinition = "Working or occurring for only part of the normal working week.",
                explanationArabic = "عَمَلٌ لِسَاعَاتٍ أَقَلَّ مِنَ الدَّوَامِ الْكَامِلِ.",
                example = "Many students take a part-time job.",
                exampleArabic = "يَعْمَلُ كَثِيرٌ مِنَ الطُّلَّابِ فِي وَظِيفَةٍ بِدَوَامٍ جُزْئِيٍّ."
            ),
            rank = 1080,
            arTriggers = listOf("بدوام جزئي", "دوام جزئي")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "self-made",
                variants = listOf("self made"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "pronoun + past participle",
                formulaAr = "اسم + اسم مفعول",
                parts = listOf(
                    CompoundPart("self", "ذَات", "noun"),
                    CompoundPart("made", "مَصْنُوع", "past participle")
                ),
                arabicMeaning = "عِصَامِيٌّ؛ بَنَى نَفْسَهُ بِنَفْسِهِ",
                englishDefinition = "Having achieved success or wealth through one's own efforts.",
                explanationArabic = "مَنْ حَقَّقَ النَّجَاحَ بِجُهْدِهِ الذَّاتِيِّ دُونَ مُسَاعَدَةٍ.",
                example = "He is a self-made entrepreneur.",
                exampleArabic = "هُوَ رَائِدُ أَعْمَالٍ عِصَامِيٌّ."
            ),
            rank = 2300,
            arTriggers = listOf("عصامي", "بني نفسه بنفسه")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "sugar-free",
                variants = listOf("sugar free"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + adjective",
                formulaAr = "اسم + صفة",
                parts = listOf(
                    CompoundPart("sugar", "سُكَّر", "noun"),
                    CompoundPart("free", "خَالٍ مِنْ", "adjective")
                ),
                arabicMeaning = "خَالٍ مِنَ السُّكَّرِ",
                englishDefinition = "Containing no added or natural sugar.",
                explanationArabic = "لَا يَحْتَوِي عَلَى السُّكَّرِ.",
                example = "I prefer sugar-free tea.",
                exampleArabic = "أُفَضِّلُ الشَّايَ الْخَالِيَ مِنَ السُّكَّرِ."
            ),
            rank = 2100,
            arTriggers = listOf("خال من السكر", "خالي من السكر", "بدون سكر")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "user-friendly",
                variants = listOf("user friendly"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + adjective",
                formulaAr = "اسم + صفة",
                parts = listOf(
                    CompoundPart("user", "مُسْتَخْدِم", "noun"),
                    CompoundPart("friendly", "سَهْل/لَطِيف", "adjective")
                ),
                arabicMeaning = "سَهْلُ الِاسْتِخْدَامِ",
                englishDefinition = "Easy to understand, learn, and operate.",
                explanationArabic = "مُصَمَّمٌ بِبَسَاطَةٍ لِيَكُونَ سَهْلَ الِاسْتِعْمَالِ.",
                example = "The new interface is clean and user-friendly.",
                exampleArabic = "الْوَاجِهَةُ الْجَدِيدَةُ مُنَظَّمَةٌ وَسَهْلَةُ الِاسْتِخْدَامِ."
            ),
            rank = 2050,
            arTriggers = listOf("سهل الاستخدام", "سهل الاستعمال")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "water-resistant",
                variants = listOf("water resistant"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + adjective",
                formulaAr = "اسم + صفة",
                parts = listOf(
                    CompoundPart("water", "مَاء", "noun"),
                    CompoundPart("resistant", "مُقَاوِم", "adjective")
                ),
                arabicMeaning = "مُقَاوِمٌ لِلْمَاءِ",
                englishDefinition = "Able to resist the penetration of water to some degree.",
                explanationArabic = "يَمْنَعُ تَسَرُّبَ الْمَاءِ وَيَتَحَمَّلُ الرُّطُوبَةَ.",
                example = "This watch is water-resistant up to fifty meters.",
                exampleArabic = "هَذِهِ السَّاعَةُ مُقَاوِمَةٌ لِلْمَاءِ حَتَّى عُمْقِ خَمْسِينَ مِتْراً."
            ),
            rank = 2400,
            arTriggers = listOf("مقاوم للماء", "مقاوم للمياه")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "old-fashioned",
                variants = listOf("old fashioned"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "adjective + noun-ed",
                formulaAr = "صفة + اسم",
                parts = listOf(
                    CompoundPart("old", "قَدِيم", "adjective"),
                    CompoundPart("fashioned", "طِرَاز", "noun-ed")
                ),
                arabicMeaning = "قَدِيمُ الطِّرَازِ؛ تَقْلِيدِيٌّ",
                englishDefinition = "Outdated or belonging to an earlier style or era.",
                explanationArabic = "يَتْبَعُ أُسْلُوباً أَوْ مَوْضَةً قَدِيمَةً.",
                example = "She prefers old-fashioned handwritten letters.",
                exampleArabic = "تُفَضِّلُ الرَّسَائِلَ التَّقْلِيدِيَّةَ الْمَكْتُوبَةَ بِخَطِّ الْيَدِ."
            ),
            rank = 1950,
            arTriggers = listOf("قديم الطراز", "على الطراز القديم")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "heart-breaking",
                variants = listOf("heartbreaking", "heart breaking"),
                category = "compound adjective",
                categoryAr = "صفة مركبة",
                formula = "noun + present participle",
                formulaAr = "اسم + اسم فاعل",
                parts = listOf(
                    CompoundPart("heart", "قَلْب", "noun"),
                    CompoundPart("breaking", "كَاسِر/مُفْطِر", "present participle")
                ),
                arabicMeaning = "مُفْطِرٌ لِلْقَلْبِ؛ مَحْزِنٌ لِلْغَايَةِ",
                englishDefinition = "Causing overwhelming distress or deep sorrow.",
                explanationArabic = "مُؤْلِمٌ جِدّاً وَيَبْعَثُ عَلَى الْحُزْنِ الشَّدِيدِ.",
                example = "They received heart-breaking news about the storm.",
                exampleArabic = "تَلَقَّوْا أَخْبَاراً مُفْطِرَةً لِلْقَلْبِ عَنِ الْعَاصِفَةِ."
            ),
            rank = 2250,
            arTriggers = listOf("مفطر للقلب", "يفطر القلب")
        ),
        // Extra high-value compound nouns & verbs for rich base-word B3 sections
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "human being",
                variants = listOf("human-being"),
                category = "compound noun",
                categoryAr = "اسم مركب",
                formula = "adjective + noun",
                formulaAr = "صفة + اسم",
                parts = listOf(
                    CompoundPart("human", "إِنْسَانِيّ", "adjective"),
                    CompoundPart("being", "كَائِن", "noun")
                ),
                arabicMeaning = "إِنْسَانٌ؛ كَائِنٌ بَشَرِيٌّ",
                englishDefinition = "A man, woman, or child of the species Homo sapiens; a person.",
                explanationArabic = "فَرْدٌ مِنَ الْبَشَرِ؛ إِنْسَانٌ.",
                example = "Every human being deserves dignity and respect.",
                exampleArabic = "يَسْتَحِقُّ كُلُّ إِنْسَانٍ الْكَرَامَةَ وَالِاحْتِرَامَ."
            ),
            rank = 800,
            arTriggers = listOf("كائن بشري", "بني ادم")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "human rights",
                variants = listOf("human-rights"),
                category = "compound noun",
                categoryAr = "اسم مركب",
                formula = "adjective + noun",
                formulaAr = "صفة + اسم",
                parts = listOf(
                    CompoundPart("human", "إِنْسَان", "noun"),
                    CompoundPart("rights", "حُقُوق", "noun")
                ),
                arabicMeaning = "حُقُوقُ الْإِنْسَانِ",
                englishDefinition = "The basic rights and freedoms belonging to every person in the world.",
                explanationArabic = "الْحُقُوقُ وَالْحُرِّيَّاتُ الْأَسَاسِيَّةُ الَّتِي يَسْتَحِقُّهَا كُلُّ إِنْسَانٍ.",
                example = "The charter protects fundamental human rights.",
                exampleArabic = "يَحْمِي الْمِيثَاقُ حُقُوقَ الْإِنْسَانِ الْأَسَاسِيَّةَ."
            ),
            rank = 950,
            arTriggers = listOf("حقوق الانسان")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "human nature",
                variants = listOf("human-nature"),
                category = "compound noun",
                categoryAr = "اسم مركبة",
                formula = "adjective + noun",
                formulaAr = "صفة + اسم",
                parts = listOf(
                    CompoundPart("human", "بَشَرِيّ", "adjective"),
                    CompoundPart("nature", "طَبِيعَة", "noun")
                ),
                arabicMeaning = "الطَّبِيعَةُ الْبَشَرِيَّةُ؛ الْفِطْرَةُ الْإِنْسَانِيَّةُ",
                englishDefinition = "The general psychological characteristics, feelings, and behavioral traits of humankind.",
                explanationArabic = "الصِّفَاتُ وَالسُّلُوكِيَّاتُ الْفِطْرِيَّةُ الْمُشْتَرَكَةُ بَيْنَ الْبَشَرِ.",
                example = "Curiosity is a fundamental part of human nature.",
                exampleArabic = "الْفُضُولُ جُزْءٌ أَسَاسِيٌّ مِنَ الطَّبِيعَةِ الْبَشَرِيَّةِ."
            ),
            rank = 1400,
            arTriggers = listOf("الطبيعه البشريه", "طبيعه الانسان")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "handwriting",
                variants = listOf("hand-writing", "hand writing"),
                category = "compound noun",
                categoryAr = "اسم مركب",
                formula = "noun + noun",
                formulaAr = "اسم + اسم",
                parts = listOf(
                    CompoundPart("hand", "يَد", "noun"),
                    CompoundPart("writing", "كِتَابَة", "noun")
                ),
                arabicMeaning = "خَطُّ الْيَدِ",
                englishDefinition = "Writing done with a pen or pencil by hand.",
                explanationArabic = "الْكِتَابَةُ بِخَطِّ الْيَدِ بِاسْتِخْدَامِ الْقَلَمِ.",
                example = "Her handwriting is neat and easy to read.",
                exampleArabic = "خَطُّ يَدِهَا أَنِيقٌ وَسَهْلُ الْقِرَاءَةِ."
            ),
            rank = 1650,
            arTriggers = listOf("خط اليد")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "handshake",
                variants = listOf("hand-shake", "hand shake"),
                category = "compound noun",
                categoryAr = "اسم مركب",
                formula = "noun + noun",
                formulaAr = "اسم + اسم",
                parts = listOf(
                    CompoundPart("hand", "يَد", "noun"),
                    CompoundPart("shake", "مُصَافَحَة", "noun")
                ),
                arabicMeaning = "مُصَافَحَةٌ",
                englishDefinition = "A greeting or agreement gesture in which two people grasp each other's hands.",
                explanationArabic = "مُصَافَحَةُ الْيَدِ عِنْدَ التَّحِيَّةِ أَوِ الِاتِّفَاقِ.",
                example = "They sealed the agreement with a firm handshake.",
                exampleArabic = "خَتَمَا الِاتِّفَاقَ بِمُصَافَحَةٍ قَوِيَّةٍ."
            ),
            rank = 1750,
            arTriggers = listOf("مصافحه")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "double-check",
                variants = listOf("double check", "doublecheck"),
                category = "compound verb",
                categoryAr = "فعل مركب",
                formula = "adverb + verb",
                formulaAr = "ظرف + فعل",
                parts = listOf(
                    CompoundPart("double", "مَرَّتَيْنِ / مُضَاعَف", "adverb"),
                    CompoundPart("check", "يَفْحَصُ / يَتَحَقَّقُ", "verb")
                ),
                arabicMeaning = "يَتَحَقَّقُ مَرَّتَيْنِ؛ يُعِيدُ التَّدْقِيقَ",
                englishDefinition = "To check or verify something carefully a second time.",
                explanationArabic = "مُرَاجَعَةُ الشَّيْءِ مَرَّةً ثَانِيَةً لِلتَّأَكُّدِ مِنْ صِحَّتِهِ.",
                example = "Always double-check the numbers before sending the report.",
                exampleArabic = "تَحَقَّقْ دَائِماً مِنَ الْأَرْقَامِ مَرَّتَيْنِ قَبْلَ إِرْسَالِ التَّقْرِيرِ."
            ),
            rank = 1900,
            arTriggers = listOf("يتحقق مرتين", "يعيد التدقيق")
        ),
        GoldenCompoundRecord(
            info = CompoundWordInfo(
                word = "proofread",
                variants = listOf("proof-read", "proof read"),
                category = "compound verb",
                categoryAr = "فعل مركب",
                formula = "noun + verb",
                formulaAr = "اسم + فعل",
                parts = listOf(
                    CompoundPart("proof", "نُسْخَة تَجْرِيبِيَّة", "noun"),
                    CompoundPart("read", "يَقْرَأُ / يُدَقِّقُ", "verb")
                ),
                arabicMeaning = "يُدَقِّقُ لُغَوِيّاً؛ يُصَحِّحُ الطِّبَاعَةَ",
                englishDefinition = "To read written or printed text and mark any errors for correction.",
                explanationArabic = "قِرَاءَةُ النَّصِّ لِاكْتِشَافِ الْأَخْطَاءِ الْإِمْلَائِيَّةِ وَاللُّغَوِيَّةِ وَتَصْحِيحِهَا.",
                example = "Please proofread the essay before submitting it.",
                exampleArabic = "يُرْجَى تَدْقِيقُ الْمَقَالِ لُغَوِيّاً قَبْلَ تَسْلِيمِهِ."
            ),
            rank = 2350,
            arTriggers = listOf("يدقق لغويا", "تدقيق لغوي")
        )
    )

    private data class SuffixPattern(
        val suffix: String,
        val role: String,
        val arTemplate: String,
        val defTemplate: String,
        val expArTemplate: String,
        val formula: String,
        val formulaAr: String
    )

    private val SUFFIX_PATTERNS: List<SuffixPattern> = listOf(
        SuffixPattern("free", "adjective", "خَالٍ مِنْ %s", "Free from or without %s.", "خَالٍ مِنْ %s تَمَاماً.", "noun + adjective", "اسم + صفة"),
        SuffixPattern("friendly", "adjective", "مُلَائِمٌ لِـ%s", "Friendly, suitable, or helpful for %s.", "مُصَمَّمٌ لِيَكُونَ مُلَائِماً لِـ%s.", "noun + adjective", "اسم + صفة"),
        SuffixPattern("made", "past participle", "مَصْنُوعٌ بِـ%s", "Made or produced by or using %s.", "مَصْنُوعٌ بِوَاسِطَةِ %s.", "noun + past participle", "اسم + اسم مفعول"),
        SuffixPattern("like", "adjective", "شَبِيهٌ بِـ%s", "Having the appearance or qualities of %s.", "يُشْبِهُ %s فِي شَكْلِهِ أَوْ صِفَاتِهِ.", "noun + adjective", "اسم + صفة"),
        SuffixPattern("proof", "adjective", "مُقَاوِمٌ لِـ%s", "Impervious to or protected against %s.", "مَحْمِيٌّ وَمُقَاوِمٌ لِتَأْثِيرِ %s.", "noun + adjective", "اسم + صفة"),
        SuffixPattern("based", "past participle", "قَائِمٌ عَلَى %s", "Based on or derived from %s.", "يَعْتَمِدُ أَسَاساً عَلَى %s.", "noun + past participle", "اسم + اسم مفعول"),
        SuffixPattern("related", "adjective", "مُرْتَبِطٌ بِـ%s", "Connected with or relating to %s.", "ذُو صِلَةٍ وَارْتِبَاطٍ بِـ%s.", "noun + past participle", "اسم + اسم مفعول"),
        SuffixPattern("resistant", "adjective", "مُقَاوِمٌ لِـ%s", "Able to withstand or resist %s.", "يَمْتَلِكُ قُدْرَةً عَلَى مُقَاوَمَةِ %s.", "noun + adjective", "اسم + صفة"),
        SuffixPattern("powered", "past participle", "يَعْمَلُ بِـ%s", "Powered or driven by %s.", "يَسْتَمِدُّ طَاقَتَهُ مِنْ %s.", "noun + past participle", "اسم + اسم مفعول"),
        SuffixPattern("rich", "adjective", "غَنِيٌّ بِـ%s", "Containing a high proportion of %s.", "يَحْتَوِي عَلَى نِسْبَةٍ عَالِيَةٍ مِنْ %s.", "noun + adjective", "اسم + صفة"),
        SuffixPattern("minded", "noun-ed", "مُهْتَمٌّ بِـ%s", "Focused on or inclined toward %s.", "مُهْتَمٌّ وَمُوَجَّهٌ نَحْوَ %s.", "noun + noun-ed", "اسم + اسم"),
        SuffixPattern("safe", "adjective", "آمِنٌ لِـ%s", "Safe for use with or around %s.", "آمِنٌ وَلَا يُسَبِّبُ ضَرَراً لِـ%s.", "noun + adjective", "اسم + صفة"),
        SuffixPattern("oriented", "adjective", "مُوَجَّهٌ نَحْوَ %s", "Directed or focused toward %s.", "مُخَصَّصٌ وَمُوَجَّهٌ نَحْوَ %s.", "noun + past participle", "اسم + اسم مفعول"),
        SuffixPattern("specific", "adjective", "خَاصٌّ بِـ%s", "Specific or particular to %s.", "مُخَصَّصٌ لِحَالَةِ %s دُونَ غَيْرِهَا.", "noun + adjective", "اسم + صفة"),
        SuffixPattern("driven", "past participle", "مَدْفُوعٌ بِـ%s", "Driven, motivated, or operated by %s.", "يَتَحَرَّكُ أَوْ يُدَارُ بِفِعْلِ %s.", "noun + past participle", "اسم + اسم مفعول")
    )

    private val BASE_STEM_ARABIC: Map<String, String> = mapOf(
        "human" to "الْإِنْسَان",
        "hand" to "الْيَد",
        "water" to "الْمَاء",
        "sugar" to "السُّكَّر",
        "oil" to "الزَّيْت",
        "salt" to "الْمِلْح",
        "fat" to "الدُّهون",
        "gluten" to "الْغْلُوتِين",
        "smoke" to "التَّدْخِين",
        "duty" to "الرُّسُومِ الْجُمْرُكِيَّة",
        "tax" to "الضَّرَائِب",
        "child" to "الْأَطْفَال",
        "family" to "الْعَائِلَة",
        "user" to "الْمُسْتَخْدِم",
        "eco" to "الْبِيئَة",
        "earth" to "الْكَوْكَب",
        "sun" to "الشَّمْس",
        "wind" to "الرِّيَاح",
        "solar" to "الطَّاقَة الشَّمْسِيَّة",
        "electric" to "الْكَهْرَبَاء",
        "data" to "الْبَيَانَات",
        "cloud" to "السَّحَابَة",
        "web" to "الْوِيب",
        "home" to "الْمَنْزِل",
        "bullet" to "الرَّصَاص",
        "fire" to "النَّار / الْحَرِيق",
        "sound" to "الصَّوْت",
        "dust" to "الْغُبَار",
        "shock" to "الصَّدَمَات",
        "rust" to "الصَّدَأ",
        "weather" to "الطَّقْس",
        "childlike" to "الطُّفُولَة",
        "life" to "الْحَيَاة",
        "protein" to "الْبْرُوتِين",
        "vitamin" to "الْفِيتَامِينَات",
        "iron" to "الْحَدِيد",
        "fiber" to "الْأَلْيَاف",
        "customer" to "الْعُمَلَاء",
        "goal" to "الْأَهْدَاف",
        "result" to "النَّتَائِج",
        "age" to "الْعُمْر",
        "time" to "الْوَقْت",
        "work" to "الْعَمَل"
    )

    private val EN_KEY_INDEX: Map<String, GoldenCompoundRecord> = buildMap {
        for (rec in GOLDEN_RECORDS) {
            put(normalizeCompoundKey(rec.info.word), rec)
            put(collapseCompoundKey(rec.info.word), rec)
            for (v in rec.info.variants) {
                put(normalizeCompoundKey(v), rec)
                put(collapseCompoundKey(v), rec)
            }
        }
    }

    private val AR_KEY_INDEX: Map<String, List<GoldenCompoundRecord>> = buildMap<String, MutableList<GoldenCompoundRecord>> {
        for (rec in GOLDEN_RECORDS) {
            val keys = LinkedHashSet<String>()
            keys.addAll(rec.arTriggers)
            rec.info.arabicMeaning.split('؛', ';').forEach { part ->
                val norm = ArabicTextUtils.normalizeArabicForMatching(part)
                if (norm.length >= 4) keys.add(norm)
            }
            for (k in keys) {
                val normKey = ArabicTextUtils.normalizeArabicForMatching(k)
                if (normKey.isNotEmpty()) {
                    getOrPut(normKey) { mutableListOf() }.add(rec)
                }
            }
        }
    }

    fun isKnownCompoundQuery(query: String): Boolean {
        return findCompound(query) != null
    }

    fun findCompound(query: String): CompoundWordInfo? {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null
        if (ArabicTextUtils.containsArabicLetters(trimmed)) {
            val normAr = ArabicTextUtils.normalizeArabicForMatching(trimmed)
            return AR_KEY_INDEX[normAr]?.firstOrNull()?.info
        }
        val normEn = normalizeCompoundKey(trimmed)
        val collapsed = collapseCompoundKey(trimmed)
        EN_KEY_INDEX[normEn]?.let { return it.info }
        EN_KEY_INDEX[collapsed]?.let { return it.info }

        // Compositional pattern check (e.g. "oil-free", "sun-made", "water-based", "bullet-proof")
        val hyphenParts = normEn.split('-').filter { it.isNotBlank() }
        if (hyphenParts.size == 2) {
            val (stem, suf) = hyphenParts[0] to hyphenParts[1]
            val pat = SUFFIX_PATTERNS.firstOrNull { it.suffix == suf }
            val stemAr = BASE_STEM_ARABIC[stem]
            if (pat != null && stemAr != null) {
                return CompoundWordInfo(
                    word = "$stem-$suf",
                    variants = listOf("$stem $suf"),
                    category = "compound adjective",
                    categoryAr = "صفة مركبة",
                    formula = pat.formula,
                    formulaAr = pat.formulaAr,
                    parts = listOf(
                        CompoundPart(stem, stemAr, "noun"),
                        CompoundPart(suf, suf, pat.role)
                    ),
                    arabicMeaning = pat.arTemplate.format(stemAr),
                    englishDefinition = pat.defTemplate.format(stem),
                    explanationArabic = pat.expArTemplate.format(stemAr),
                    example = "This product is $stem-$suf for daily use.",
                    exampleArabic = ""
                )
            }
        }
        return null
    }

    fun findArabicReverseCompoundEntries(query: String): List<CompoundWordInfo> {
        val normAr = ArabicTextUtils.normalizeArabicForMatching(query.trim())
        if (normAr.isBlank()) return emptyList()
        val exact = AR_KEY_INDEX[normAr]?.map { it.info }.orEmpty()
        if (exact.isNotEmpty()) return exact.distinctBy { it.word }
        return GOLDEN_RECORDS
            .filter { rec ->
                ArabicTextUtils.normalizeArabicForMatching(rec.info.arabicMeaning).contains(normAr) ||
                    rec.arTriggers.any { ArabicTextUtils.normalizeArabicForMatching(it).contains(normAr) }
            }
            .sortedBy { it.rank }
            .map { it.info }
            .take(8)
    }

    fun searchCompoundsForQuery(query: String, limit: Int = 8): List<CompoundSummaryItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (ArabicTextUtils.containsArabicLetters(trimmed)) {
            val normAr = ArabicTextUtils.normalizeArabicForMatching(trimmed)
            return GOLDEN_RECORDS
                .filter { rec ->
                    val meaningNorm = ArabicTextUtils.normalizeArabicForMatching(rec.info.arabicMeaning)
                    meaningNorm.contains(normAr) ||
                        rec.arTriggers.any { ArabicTextUtils.normalizeArabicForMatching(it).contains(normAr) }
                }
                .sortedBy { it.rank }
                .take(limit)
                .map { rec ->
                    CompoundSummaryItem(
                        word = rec.info.word,
                        arabicMeaning = rec.info.arabicMeaning,
                        englishDefinition = rec.info.englishDefinition,
                        category = rec.info.category
                    )
                }
        }

        val norm = normalizeCompoundKey(trimmed)
        val collapsed = collapseCompoundKey(trimmed)
        val spaceForm = norm.replace('-', ' ')
        return GOLDEN_RECORDS
            .filter { rec ->
                val wNorm = normalizeCompoundKey(rec.info.word)
                val wCol = collapseCompoundKey(rec.info.word)
                wNorm.startsWith(norm) ||
                    wCol.startsWith(collapsed) ||
                    wNorm.replace('-', ' ').startsWith(spaceForm) ||
                    rec.info.variants.any { v ->
                        val vn = normalizeCompoundKey(v)
                        vn.startsWith(norm) || collapseCompoundKey(v).startsWith(collapsed)
                    } ||
                    rec.info.parts.any { it.text.equals(norm, ignoreCase = true) }
            }
            .sortedWith(
                compareBy<GoldenCompoundRecord>(
                    { if (normalizeCompoundKey(it.info.word) == norm || collapseCompoundKey(it.info.word) == collapsed) 0 else 1 },
                    { if (normalizeCompoundKey(it.info.word).startsWith(norm)) 0 else 1 },
                    { it.rank }
                )
            )
            .take(limit)
            .map { rec ->
                CompoundSummaryItem(
                    word = rec.info.word,
                    arabicMeaning = rec.info.arabicMeaning,
                    englishDefinition = rec.info.englishDefinition,
                    category = rec.info.category
                )
            }
    }

    fun findCompoundsForBaseWord(
        baseWord: String
    ): Triple<List<CompoundSummaryItem>, List<CompoundSummaryItem>, List<CompoundSummaryItem>> {
        val base = normalizeCompoundKey(baseWord)
        if (base.isBlank() || base.contains(' ')) {
            return Triple(emptyList(), emptyList(), emptyList())
        }
        val adj = LinkedHashMap<String, CompoundSummaryItem>()
        val noun = LinkedHashMap<String, CompoundSummaryItem>()
        val verb = LinkedHashMap<String, CompoundSummaryItem>()

        for (rec in GOLDEN_RECORDS) {
            val matchesPart = rec.info.parts.any { it.text.equals(base, ignoreCase = true) } ||
                rec.info.word.startsWith("$base-") ||
                rec.info.word.startsWith("$base ") ||
                rec.info.word.endsWith("-$base") ||
                rec.info.word.endsWith(" $base")
            if (!matchesPart) continue
            val item = CompoundSummaryItem(
                word = rec.info.word,
                arabicMeaning = rec.info.arabicMeaning,
                englishDefinition = rec.info.englishDefinition,
                category = rec.info.category
            )
            when {
                rec.info.category.contains("verb", ignoreCase = true) -> verb.putIfAbsent(item.word, item)
                rec.info.category.contains("noun", ignoreCase = true) -> noun.putIfAbsent(item.word, item)
                else -> adj.putIfAbsent(item.word, item)
            }
        }

        // Also include curated compositional adjectives if base word has a verified Arabic gloss
        val stemAr = BASE_STEM_ARABIC[base]
        if (stemAr != null && adj.size < 12) {
            for (pat in SUFFIX_PATTERNS) {
                val cand = "$base-${pat.suffix}"
                if (adj.containsKey(cand)) continue
                adj[cand] = CompoundSummaryItem(
                    word = cand,
                    arabicMeaning = pat.arTemplate.format(stemAr),
                    englishDefinition = pat.defTemplate.format(base),
                    category = "compound adjective"
                )
                if (adj.size >= 15) break
            }
        }

        return Triple(adj.values.toList(), noun.values.toList(), verb.values.toList())
    }

    fun buildWordEntryFromCompound(info: CompoundWordInfo, rank: Int = 1500): WordEntry {
        val sense = SenseItem(
            index = 1,
            partOfSpeech = info.category,
            partOfSpeechArabic = info.categoryAr.ifBlank { StaticLabels.posArabic(info.category) },
            definition = info.englishDefinition,
            definitionArabic = info.arabicMeaning,
            explanationArabic = info.explanationArabic.takeIf { it.isNotBlank() },
            definitionArabicIsMachine = false,
            examples = listOfNotNull(info.example.takeIf { it.isNotBlank() }),
            exampleTranslations = if (info.example.isNotBlank() && info.exampleArabic.isNotBlank()) {
                mapOf(info.example to info.exampleArabic)
            } else emptyMap(),
            source = SenseSource.OFFLINE_PACK
        )
        val posGroup = PosSenseGroup(
            partOfSpeech = info.category,
            partOfSpeechArabic = info.categoryAr.ifBlank { StaticLabels.posArabic(info.category) },
            senses = listOf(sense)
        )
        val sentences = if (info.example.isNotBlank()) {
            listOf(TatoebaSentence(english = info.example, arabic = info.exampleArabic))
        } else emptyList()

        return WordEntry(
            word = info.word,
            displayWord = info.word,
            isArabicWord = false,
            lang = "en",
            frequencyRank = rank,
            posGroups = listOf(posGroup),
            compoundInfo = info,
            compoundExpressions = info.variants,
            tatoebaSentences = sentences,
            relatedWords = info.parts.map { it.text }.distinct(),
            isFromOfflinePack = true
        )
    }

    fun buildArabicReverseCompoundEntry(arabicQuery: String, compounds: List<CompoundWordInfo>): WordEntry {
        val primary = compounds.first()
        val groups = compounds.map { c ->
            ArabicVocalizedGroup(
                vocalizedForm = c.arabicMeaning.split('؛', ';').firstOrNull()?.trim().orEmpty()
                    .ifBlank { arabicQuery.trim() },
                normalizedForm = ArabicTextUtils.normalizeArabicForMatching(arabicQuery),
                matches = listOf(
                    ReverseEnglishMatch(
                        englishWord = c.word,
                        partOfSpeech = c.category,
                        englishDefinition = c.englishDefinition,
                        source = "compound"
                    )
                )
            )
        }
        val sense = SenseItem(
            index = 1,
            partOfSpeech = primary.category,
            partOfSpeechArabic = primary.categoryAr.ifBlank { "تعبير مركب" },
            definition = "${primary.word}: ${primary.englishDefinition}",
            definitionArabic = primary.arabicMeaning,
            explanationArabic = primary.explanationArabic.takeIf { it.isNotBlank() },
            definitionArabicIsMachine = false,
            examples = listOfNotNull(primary.exampleArabic.takeIf { it.isNotBlank() }),
            exampleTranslations = if (primary.exampleArabic.isNotBlank() && primary.example.isNotBlank()) {
                mapOf(primary.exampleArabic to primary.example)
            } else emptyMap(),
            source = SenseSource.OFFLINE_PACK
        )
        val sentences = if (primary.example.isNotBlank()) {
            listOf(TatoebaSentence(english = primary.example, arabic = primary.exampleArabic))
        } else emptyList()

        return WordEntry(
            word = arabicQuery.trim(),
            displayWord = primary.arabicMeaning.split('؛', ';').firstOrNull()?.trim().orEmpty()
                .ifBlank { arabicQuery.trim() },
            isArabicWord = true,
            lang = "ar",
            vocalizedForms = listOf(primary.arabicMeaning.split('؛', ';').firstOrNull()?.trim().orEmpty())
                .filter { it.isNotBlank() },
            reverseArabicGroups = groups,
            posGroups = listOf(
                PosSenseGroup(
                    partOfSpeech = primary.category,
                    partOfSpeechArabic = primary.categoryAr.ifBlank { "تعبير مركب" },
                    senses = listOf(sense)
                )
            ),
            compoundInfo = primary,
            synonyms = compounds.flatMap { listOf(it.word) + it.variants }.distinct(),
            tatoebaSentences = sentences,
            isFromOfflinePack = true
        )
    }

    fun allGoldenCompounds(): List<GoldenCompoundRecord> = GOLDEN_RECORDS
}
