package com.example.core

import com.example.domain.model.VerbFormDetail
import java.util.Locale

object VerbFormsGenerator {
    fun generateEnglishVerbForms(baseWord: String): List<VerbFormDetail> {
        val lower = baseWord.trim().lowercase(Locale.US)
        return when (lower) {
            "eat" -> listOf(
                VerbFormDetail("Base form", "المصدر / الفعل المجرد", "eat", "يأكل", "Present simple", "I eat rice every day.", "آكل الأرز كل يوم."),
                VerbFormDetail("Third person singular", "المفرد الغائب", "eats", "يأكل", "Present simple", "He eats breakfast at 7 AM.", "يتناول طعام الإفطار في السابعة صباحاً."),
                VerbFormDetail("Past simple", "الماضي البسيط (V2)", "ate", "أكل", "Past simple", "She ate lunch an hour ago.", "أكلت الغداء قبل ساعة."),
                VerbFormDetail("Past participle", "التصريف الثالث (V3)", "eaten", "مأكول / تم أكله", "Present perfect / Passive", "I have eaten already.", "لقد أكلت بالفعل."),
                VerbFormDetail("Present participle", "اسم الفاعل / المضارع المستمر", "eating", "يأكل / أكل", "Present continuous", "They are eating dinner now.", "هم يأكلون العشاء الآن.")
            )
            "run" -> listOf(
                VerbFormDetail("Base form", "المصدر / الفعل المجرد", "run", "يجري", "Present simple", "I run in the park every morning.", "أجري في الحديقة كل صباح."),
                VerbFormDetail("Third person singular", "المفرد الغائب", "runs", "يجري", "Present simple", "He runs very fast.", "يجري بسرعة كبيرة."),
                VerbFormDetail("Past simple", "الماضي البسيط (V2)", "ran", "جَرَى", "Past simple", "She ran a marathon last year.", "جرت ماراثون العام الماضي."),
                VerbFormDetail("Past participle", "التصريف الثالث (V3)", "run", "مجري / تم الجري", "Present perfect", "He has run three miles today.", "لقد جرى ثلاثة أميال اليوم."),
                VerbFormDetail("Present participle", "اسم الفاعل / المضارع المستمر", "running", "يجري", "Present continuous", "They are running outside.", "هم يجرون في الخارج.")
            )
            "put" -> listOf(
                VerbFormDetail("Base form", "المصدر / الفعل المجرد", "put", "يضع", "Present simple", "I put my keys on the table.", "أضع مفاتيح على الطاولة."),
                VerbFormDetail("Third person singular", "المفرد الغائب", "puts", "يضع", "Present simple", "She puts sugar in her tea.", "تضع السكر في الشاي."),
                VerbFormDetail("Past simple", "الماضي البسيط (V2)", "put", "وَضَعَ", "Past simple", "He put the book on the shelf.", "وضع الكتاب على الرف."),
                VerbFormDetail("Past participle", "التصريف الثالث (V3)", "put", "موضوع / تم وضعه", "Present perfect", "The package has been put there.", "تم وضع الطرد هناك."),
                VerbFormDetail("Present participle", "اسم الفاعل / المضارع المستمر", "putting", "يضع", "Present continuous", "She is putting on her coat.", "هي ترتدي معطفها.")
            )
            "cut" -> listOf(
                VerbFormDetail("Base form", "المصدر / الفعل المجرد", "cut", "يقص / يقطع", "Present simple", "I cut paper with scissors.", "أقص الورق بالمقص."),
                VerbFormDetail("Third person singular", "المفرد الغائب", "cuts", "يقص", "Present simple", "He cuts the grass weekly.", "يقص العشب أسبوعياً."),
                VerbFormDetail("Past simple", "الماضي البسيط (V2)", "cut", "قَطَعَ", "Past simple", "She cut the cake into pieces.", "قطعت الكعكة إلى قطع."),
                VerbFormDetail("Past participle", "التصريف الثالث (V3)", "cut", "مقطوع / تم قطعه", "Present perfect", "The rope has been cut.", "تم قطع الحبل."),
                VerbFormDetail("Present participle", "اسم الفاعل / المضارع المستمر", "cutting", "يقص / يقطع", "Present continuous", "He is cutting vegetables.", "هو يقطع الخضروات.")
            )
            else -> {
                val sForm = lower + "s"
                val edForm = lower + "ed"
                val ingForm = lower + "ing"
                listOf(
                    VerbFormDetail("Base form", "المصدر / الفعل المجرد", lower, "فعل", "Present simple", "I $lower every day.", "أنا أفعل ذلك كل يوم."),
                    VerbFormDetail("Third person singular", "المفرد الغائب", sForm, "يفعل", "Present simple", "He $sForm regularly.", "هو يفعل ذلك بانتظام."),
                    VerbFormDetail("Past simple", "الماضي البسيط (V2)", edForm, "فعلَ", "Past simple", "She $edForm yesterday.", "هي فعلت ذلك أمس."),
                    VerbFormDetail("Past participle", "التصريف الثالث (V3)", edForm, "مفعول به / تم", "Present perfect", "It has been $edForm.", "لقد تم ذلك."),
                    VerbFormDetail("Present participle", "اسم الفاعل / المضارع المستمر", ingForm, "يفعل", "Present continuous", "They are $ingForm now.", "هم يفعلون ذلك الآن.")
                )
            }
        }
    }

    fun generateArabicVerbForms(arabicWord: String): List<VerbFormDetail> {
        val clean = ArabicTextUtils.stripArabicDiacriticsKeepHamza(arabicWord)
        return listOf(
            VerbFormDetail("Past", "الماضي", clean, "فعلَ", "Past simple", "كَتَبَ الرسالة.", "He wrote the letter."),
            VerbFormDetail("Present", "المضارع", "يَكْتُبُ", "يفعلُ", "Present simple", "يَكْتُبُ درساً.", "He writes a lesson."),
            VerbFormDetail("Imperative", "الأمر", "اُكْتُبْ", "افعلْ", "Imperative", "اُكْتُبْ بخط واضح.", "Write clearly."),
            VerbFormDetail("Masdar", "المصدر", "كِتَابَة", "حدث الكتابة", "Verbal Noun", "حُبُّ القراءة والكتابة.", "Love of reading and writing."),
            VerbFormDetail("Active participle", "اسم الفاعل", "كَاتِب", "فعل الفعل", "Participle", "هذا كَاتِب مشهور.", "This is a famous writer."),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَكْتُوب", "فعل به", "Participle", "كل شيء مَكْتُوب.", "Everything is written.")
        )
    }

    fun resolveEnglishDerivativeBase(query: String): Pair<String, String>? {
        return when (query.trim().lowercase(Locale.US)) {
            "ate", "eaten", "eating", "eats" -> "eat" to "past / form of eat"
            "ran", "running", "runs" -> "run" to "past / form of run"
            "put", "puts", "putting" -> "put" to "past / form of put"
            "cut", "cuts", "cutting" -> "cut" to "past / form of cut"
            "wrote", "written", "writing", "writes" -> "write" to "past / form of write"
            "saw", "seen", "seeing", "sees" -> "see" to "past / form of see"
            "went", "gone", "going", "goes" -> "go" to "past / form of go"
            else -> null
        }
    }
}
