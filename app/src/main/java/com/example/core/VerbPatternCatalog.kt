package com.example.core

import androidx.compose.runtime.Immutable

enum class VerbPatternType(val labelEn: String, val labelAr: String) {
    VERB_ING("verb + -ing", "فعل + -ing (مصدر مؤول / اسم فعل)"),
    TO_INFINITIVE("verb + to-infinitive", "فعل + to + المصدر"),
    BARE_INFINITIVE("verb + bare infinitive", "فعل + المصدر بدون to"),
    OBJECT_INFINITIVE("verb + object + infinitive", "فعل + مفعول + المصدر"),
    NONE("none (no gerund/infinitive complement)", "لا يأخذ مصدراً أو -ing")
}

@Immutable
data class VerbPatternEntry(
    val type: VerbPatternType,
    val formulaEn: String,
    val formulaAr: String,
    val meaningAr: String,
    val exampleEn: String,
    val exampleAr: String,
    val passiveFormulaEn: String? = null,
    val passiveFormulaAr: String? = null,
    val passiveExampleEn: String? = null,
    val passiveExampleAr: String? = null,
    val noteEn: String? = null,
    val noteAr: String? = null
)

/**
 * Attested English verb complementation patterns (open-licensed grammar facts; CC-BY-SA / public
 * pedagogical grammar conventions). Returns emptyList() for any verb not explicitly attested here —
 * NEVER guesses a pattern.
 */
object VerbPatternCatalog {

    fun lookup(verb: String): List<VerbPatternEntry> {
        val key = verb.trim().lowercase()
        if (key.isBlank()) return emptyList()
        return CATALOG[key].orEmpty()
    }

    fun hasPatterns(verb: String): Boolean = lookup(verb).isNotEmpty()

    fun allDocumentedVerbs(): Set<String> = CATALOG.keys

    private val CATALOG: Map<String, List<VerbPatternEntry>> = mapOf(
        "make" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "make + sb + bare infinitive",
                formulaAr = "make + مفعول + المصدر بدون to",
                meaningAr = "يُجْبِر أو يَجْعَل شخصاً يفعل شيئاً",
                exampleEn = "The teacher made the students rewrite the essay.",
                exampleAr = "أَجْبَرَ الْمُعَلِّمُ الطُّلَّابَ عَلَى إِعَادَةِ كِتَابَةِ الْمَقَالِ.",
                passiveFormulaEn = "be made + to-infinitive",
                passiveFormulaAr = "be made + to + المصدر (مبني للمجهول)",
                passiveExampleEn = "The students were made to rewrite the essay.",
                passiveExampleAr = "أُجْبِرَ الطُّلَّابُ عَلَى إِعَادَةِ كِتَابَةِ الْمَقَالِ.",
                noteEn = "In the passive, 'to' is mandatory: make sb do -> be made to do.",
                noteAr = "في المبني للمجهول تعود to وجوباً: make sb do تصبح be made to do."
            )
        ),
        "let" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "let + sb + bare infinitive",
                formulaAr = "let + مفعول + المصدر بدون to",
                meaningAr = "يَسْمَح لشخص بفعل شيء",
                exampleEn = "They let me leave early yesterday.",
                exampleAr = "سَمَحُوا لِي بِالْمُغَادَرَةِ مُبَكِّراً أَمْسِ.",
                passiveFormulaEn = "be allowed + to-infinitive",
                passiveFormulaAr = "be allowed + to + المصدر (لا يُبنى let للمجهول عادةً)",
                passiveExampleEn = "I was allowed to leave early yesterday.",
                passiveExampleAr = "سُمِحَ لِي بِالْمُغَادَرَةِ مُبَكِّراً أَمْسِ.",
                noteEn = "'let' is rarely used in the passive; use 'be allowed to do'.",
                noteAr = "الفعل let نادراً ما يُستخدم في المبني للمجهول، ويُستبدل بـ be allowed to."
            )
        ),
        "help" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "help + (sb) + (to) infinitive",
                formulaAr = "help + (مفعول) + (to) + المصدر",
                meaningAr = "يُسَاعِد على فعل شيء (مع to أو بدونها)",
                exampleEn = "She helped him (to) carry the heavy boxes.",
                exampleAr = "سَاعَدَتْهُ فِي حَمْلِ الصَّنَادِيقِ الثَّقِيلَةِ.",
                passiveFormulaEn = "be helped + to-infinitive",
                passiveFormulaAr = "be helped + to + المصدر",
                passiveExampleEn = "He was helped to carry the heavy boxes.",
                passiveExampleAr = "تَمَّتْ مُسَاعَدَتُهُ فِي حَمْلِ الصَّنَادِيقِ الثَّقِيلَةِ."
            )
        ),
        "see" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "see + sb + bare infinitive / -ing",
                formulaAr = "see + مفعول + المصدر بدون to / -ing",
                meaningAr = "يرى الفعل كاملاً (مصدر) أو أثناء حدوثه (-ing)",
                exampleEn = "I saw her cross the street.",
                exampleAr = "رَأَيْتُهَا تَعْبُرُ الشَّارِعَ (مِنَ الْبِدَايَةِ لِلنِّهَايَةِ).",
                passiveFormulaEn = "be seen + to-infinitive / -ing",
                passiveFormulaAr = "be seen + to + المصدر / -ing",
                passiveExampleEn = "She was seen to cross the street.",
                passiveExampleAr = "شُوهِدَتْ وَهِيَ تَعْبُرُ الشَّارِعَ.",
                noteEn = "Passive restores 'to': see sb do -> be seen to do.",
                noteAr = "في المبني للمجهول تظهر to: see sb do تصبح be seen to do."
            )
        ),
        "hear" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "hear + sb + bare infinitive / -ing",
                formulaAr = "hear + مفعول + المصدر بدون to / -ing",
                meaningAr = "يسمع الحدث كاملاً (مصدر) أو جزءاً منه (-ing)",
                exampleEn = "We heard him sing the national anthem.",
                exampleAr = "سَمِعْنَاهُ يُغَنِّي النَّشِيدَ الْوَطَنِيَّ.",
                passiveFormulaEn = "be heard + to-infinitive / -ing",
                passiveFormulaAr = "be heard + to + المصدر / -ing",
                passiveExampleEn = "He was heard to sing the national anthem.",
                passiveExampleAr = "سُمِعَ وَهُوَ يُغَنِّي النَّشِيدَ الْوَطَنِيَّ."
            )
        ),
        "watch" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "watch + sb + bare infinitive / -ing",
                formulaAr = "watch + مفعول + المصدر بدون to / -ing",
                meaningAr = "يشاهد شخصاً يفعل شيئاً",
                exampleEn = "They watched the children play in the park.",
                exampleAr = "شَاهَدُوا الْأَطْفَالَ يَلْعَبُونَ فِي الْحَدِيقَةِ.",
                passiveFormulaEn = "be watched + -ing / to-infinitive",
                passiveFormulaAr = "be watched + -ing / to + المصدر",
                passiveExampleEn = "The children were watched playing in the park.",
                passiveExampleAr = "شُوهِدَ الْأَطْفَالُ أَثْنَاءَ اللَّعِبِ فِي الْحَدِيقَةِ."
            )
        ),
        "feel" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "feel + sth/sb + bare infinitive / -ing",
                formulaAr = "feel + مفعول + المصدر بدون to / -ing",
                meaningAr = "يشعر بشيء يحدث",
                exampleEn = "I felt the floor shake during the storm.",
                exampleAr = "شَعَرْتُ بِالْأَرْضِ تَهْتَزُّ أَثْنَاءَ الْعَاصِفَةِ.",
                passiveFormulaEn = "be felt + to-infinitive",
                passiveFormulaAr = "be felt + to + المصدر",
                passiveExampleEn = "The floor was felt to shake during the storm.",
                passiveExampleAr = "شُعِرَ بِاهْتِزَازِ الْأَرْضِ أَثْنَاءَ الْعَاصِفَةِ."
            )
        ),
        "have" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "have + sb + bare infinitive (causative)",
                formulaAr = "have + مفعول + المصدر بدون to (سببية)",
                meaningAr = "يَطْلُب أو يُكَلِّف شخصاً بفعل شيء",
                exampleEn = "I had the mechanic check the brakes.",
                exampleAr = "كَلَّفْتُ الْمِيكَانِيكِيَّ بِفَحْصِ الْفَرَامِلِ.",
                passiveFormulaEn = "have + sth + past participle",
                passiveFormulaAr = "have + الشيء + التصريف الثالث",
                passiveExampleEn = "I had the brakes checked.",
                passiveExampleAr = "قُمْتُ بِفَحْصِ الْفَرَامِلِ (لَدَى فَنِّيٍّ)."
            ),
            VerbPatternEntry(
                type = VerbPatternType.TO_INFINITIVE,
                formulaEn = "have to + bare infinitive (obligation)",
                formulaAr = "have to + المصدر (إلزام)",
                meaningAr = "يجب أن / مضطر أن",
                exampleEn = "We have to leave before sunset.",
                exampleAr = "يَجِبُ أَنْ نُغَادِرَ قَبْلَ غُرُوبِ الشَّمْسِ."
            )
        ),
        "get" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "get + sb + to-infinitive (persuade)",
                formulaAr = "get + مفعول + to + المصدر (إقناع)",
                meaningAr = "يُقْنِع شخصاً بفعل شيء",
                exampleEn = "She got her brother to fix the bike.",
                exampleAr = "أَقْنَعَتْ أَخَاهَا بِإِصْلَاحِ الدَّرَّاجَةِ.",
                passiveFormulaEn = "get + sth + past participle",
                passiveFormulaAr = "get + الشيء + التصريف الثالث",
                passiveExampleEn = "She got the bike fixed.",
                passiveExampleAr = "تَمَكَّنَتْ مِنْ إِصْلَاحِ الدَّرَّاجَةِ."
            )
        ),
        "force" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "force + sb + to-infinitive",
                formulaAr = "force + مفعول + to + المصدر",
                meaningAr = "يُجْبِر شخصاً على فعل شيء",
                exampleEn = "The rain forced us to cancel the picnic.",
                exampleAr = "أَجْبَرَنَا الْمَطَرُ عَلَى إِلْغَاءِ النُّزْهَةِ.",
                passiveFormulaEn = "be forced + to-infinitive",
                passiveFormulaAr = "be forced + to + المصدر",
                passiveExampleEn = "We were forced to cancel the picnic.",
                passiveExampleAr = "أُجْبِرْنَا عَلَى إِلْغَاءِ النُّزْهَةِ."
            )
        ),
        "allow" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "allow + sb + to-infinitive",
                formulaAr = "allow + مفعول + to + المصدر",
                meaningAr = "يَسْمَح لشخص بفعل شيء",
                exampleEn = "They allowed visitors to take photos.",
                exampleAr = "سَمَحُوا لِلزُّوَّارِ بِالْتِقَاطِ الصُّوَرِ.",
                passiveFormulaEn = "be allowed + to-infinitive",
                passiveFormulaAr = "be allowed + to + المصدر",
                passiveExampleEn = "Visitors were allowed to take photos.",
                passiveExampleAr = "سُمِحَ لِلزُّوَّارِ بِالْتِقَاطِ الصُّوَرِ."
            ),
            VerbPatternEntry(
                type = VerbPatternType.VERB_ING,
                formulaEn = "allow + -ing (no object)",
                formulaAr = "allow + -ing (بدون مفعول)",
                meaningAr = "يسمح بـ (عند عدم ذكر الشخص)",
                exampleEn = "They do not allow smoking inside.",
                exampleAr = "لَا يَسْمَحُونَ بِالتَّدْخِينِ فِي الدَّاخِلِ."
            )
        ),
        "permit" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "permit + sb + to-infinitive",
                formulaAr = "permit + مفعول + to + المصدر",
                meaningAr = "يَأْذَن لشخص بفعل شيء",
                exampleEn = "Rules permit guests to stay until ten.",
                exampleAr = "تَسْمَحُ الْقَوَاعِدُ لِلضُّيُوفِ بِالْبَقَاءِ حَتَّى الْعَاشِرَةِ.",
                passiveFormulaEn = "be permitted + to-infinitive",
                passiveFormulaAr = "be permitted + to + المصدر",
                passiveExampleEn = "Guests are permitted to stay until ten.",
                passiveExampleAr = "يُسْمَحُ لِلضُّيُوفِ بِالْبَقَاءِ حَتَّى الْعَاشِرَةِ."
            )
        ),
        "advise" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "advise + sb + to-infinitive",
                formulaAr = "advise + مفعول + to + المصدر",
                meaningAr = "يَنْصَح شخصاً بفعل شيء",
                exampleEn = "Doctors advise patients to walk daily.",
                exampleAr = "يَنْصَحُ الْأَطِبَّاءُ الْمَرْضَى بِالْمَشْيِ يَوْمِيّاً.",
                passiveFormulaEn = "be advised + to-infinitive",
                passiveFormulaAr = "be advised + to + المصدر",
                passiveExampleEn = "Patients are advised to walk daily.",
                passiveExampleAr = "يُنْصَحُ الْمَرْضَى بِالْمَشْيِ يَوْمِيّاً."
            ),
            VerbPatternEntry(
                type = VerbPatternType.VERB_ING,
                formulaEn = "advise + -ing (no object)",
                formulaAr = "advise + -ing (بدون مفعول)",
                meaningAr = "ينصح بـ",
                exampleEn = "Doctors advise walking daily.",
                exampleAr = "يَنْصَحُ الْأَطِبَّاءُ بِالْمَشْيِ يَوْمِيّاً."
            )
        ),
        "ask" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.TO_INFINITIVE,
                formulaEn = "ask + to-infinitive",
                formulaAr = "ask + to + المصدر",
                meaningAr = "يطلب أن يفعل شيئاً",
                exampleEn = "He asked to speak with the manager.",
                exampleAr = "طَلَبَ أَنْ يَتَحَدَّثَ مَعَ الْمُدِيرِ."
            ),
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "ask + sb + to-infinitive",
                formulaAr = "ask + مفعول + to + المصدر",
                meaningAr = "يطلب من شخص أن يفعل شيئاً",
                exampleEn = "She asked him to close the window.",
                exampleAr = "طَلَبَتْ مِنْهُ إِغْلَاقَ النَّافِذَةِ.",
                passiveFormulaEn = "be asked + to-infinitive",
                passiveFormulaAr = "be asked + to + المصدر",
                passiveExampleEn = "He was asked to close the window.",
                passiveExampleAr = "طُلِبَ مِنْهُ إِغْلَاقُ النَّافِذَةِ."
            )
        ),
        "tell" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.OBJECT_INFINITIVE,
                formulaEn = "tell + sb + to-infinitive",
                formulaAr = "tell + مفعول + to + المصدر",
                meaningAr = "يأمر أو يخبر شخصاً أن يفعل شيئاً",
                exampleEn = "I told him to wait outside.",
                exampleAr = "أَخْبَرْتُهُ أَنْ يَنْتَظِرَ فِي الْخَارِجِ.",
                passiveFormulaEn = "be told + to-infinitive",
                passiveFormulaAr = "be told + to + المصدر",
                passiveExampleEn = "He was told to wait outside.",
                passiveExampleAr = "أُمِرَ بِالِانْتِظَارِ فِي الْخَارِجِ."
            )
        ),
        "expect" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.TO_INFINITIVE,
                formulaEn = "expect + (sb) + to-infinitive",
                formulaAr = "expect + (مفعول) + to + المصدر",
                meaningAr = "يتوقع أن",
                exampleEn = "They expect her to arrive soon.",
                exampleAr = "يَتَوَقَّعُونَ وُصُولَهَا قَرِيباً.",
                passiveFormulaEn = "be expected + to-infinitive",
                passiveFormulaAr = "be expected + to + المصدر",
                passiveExampleEn = "She is expected to arrive soon.",
                passiveExampleAr = "مِنَ الْمُتَوَقَّعِ أَنْ تَصِلَ قَرِيباً."
            )
        ),
        "want" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.TO_INFINITIVE,
                formulaEn = "want + (sb) + to-infinitive",
                formulaAr = "want + (مفعول) + to + المصدر",
                meaningAr = "يريد أن",
                exampleEn = "I want to learn Arabic well.",
                exampleAr = "أُرِيدُ أَنْ أَتَعَلَّمَ الْعَرَبِيَّةَ جَيِّداً."
            )
        ),
        "need" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.TO_INFINITIVE,
                formulaEn = "need + to-infinitive",
                formulaAr = "need + to + المصدر",
                meaningAr = "يحتاج أن",
                exampleEn = "You need to rest after the trip.",
                exampleAr = "تَحْتَاجُ أَنْ تَسْتَرِيحَ بَعْدَ الرِّحْلَةِ."
            ),
            VerbPatternEntry(
                type = VerbPatternType.VERB_ING,
                formulaEn = "need + -ing (passive meaning)",
                formulaAr = "need + -ing (بمعنى مبني للمجهول)",
                meaningAr = "يحتاج إلى أن يُفعل به شيء",
                exampleEn = "The roof needs repairing.",
                exampleAr = "يَحْتَاجُ السَّقْفُ إِلَى إِصْلَاحٍ.",
                passiveFormulaEn = "need + to be + past participle",
                passiveFormulaAr = "need + to be + التصريف الثالث",
                passiveExampleEn = "The roof needs to be repaired.",
                passiveExampleAr = "يَحْتَاجُ السَّقْفُ إِلَى أَنْ يُصْلَحَ."
            )
        ),
        "enjoy" to singleIng("يستمتع بـ", "I enjoy reading before bed.", "أَسْتَمْتِعُ بِالْقِرَاءَةِ قَبْلَ النَّوْمِ."),
        "avoid" to singleIng("يتجنب", "Avoid driving when you feel sleepy.", "تَجَنَّبِ الْقِيَادَةَ عِنْدَمَا تَشْعُرُ بِالنُّعَاسِ."),
        "finish" to singleIng("ينهي / ينتهي من", "She finished writing the report.", "أَنْهَتْ كِتَابَةَ التَّقْرِيرِ."),
        "mind" to singleIng("يمانع", "Would you mind opening the door?", "هَلْ تُمَانِعُ فِي فَتْحِ الْبَابِ؟"),
        "keep" to singleIng("يستمر في", "Keep practicing every morning.", "اسْتَمِرَّ فِي التَّدَرُّبِ كُلَّ صَبَاحٍ."),
        "suggest" to singleIng("يقترح", "He suggested taking the train.", "اقْتَرَحَ اسْتِقْلَالَ الْقِطَارِ."),
        "consider" to singleIng("يفكر في", "We are considering moving abroad.", "نُفَكِّرُ فِي الِانْتِقَالِ إِلَى الْخَارِجِ."),
        "admit" to singleIng("يعترف بـ", "He admitted breaking the vase.", "اعْتَرَفَ بِكَسْرِ الْمَزْهَرِيَّةِ."),
        "deny" to singleIng("ينكر", "She denied taking the keys.", "أَنْكَرَتْ أَخْذَ الْمَفَاتِيحِ."),
        "practice" to singleIng("يتدرب على", "Practice speaking out loud.", "تَدَرَّبْ عَلَى التَّحَدُّثِ بِصَوْتٍ عَالٍ."),
        "practise" to singleIng("يتدرب على", "Practise speaking out loud.", "تَدَرَّبْ عَلَى التَّحَدُّثِ بِصَوْتٍ عَالٍ."),
        "risk" to singleIng("يخاطر بـ", "Don't risk losing your data.", "لَا تُخَاطِرْ بِفُقْدَانِ بَيَانَاتِكَ."),
        "miss" to singleIng("يفتقد", "I miss walking by the sea.", "أَفْتَقِدُ الْمَشْيَ بِجَانِبِ الْبَحْرِ."),
        "give up" to singleIng("يقلع عن", "He gave up smoking last year.", "أَقْلَعَ عَنِ التَّدْخِينِ الْعَامَ الْمَاضِي."),
        "decide" to singleTo("يقرر أن", "We decided to stay another week.", "قَرَّرْنَا أَنْ نَبْقَى أُسْبُوعاً آخَرَ."),
        "plan" to singleTo("يخطط لـ", "They plan to open a café.", "يُخَطِّطُونَ لِافْتِتَاحِ مَقْهًى."),
        "hope" to singleTo("يأمل أن", "I hope to visit Luxor soon.", "آملُ أَنْ أَزُورَ الْأُقْصُرَ قَرِيباً."),
        "promise" to singleTo("يعد أن", "She promised to call tonight.", "وَعَدَتْ أَنْ تَتَّصِلَ اللَّيْلَةَ."),
        "refuse" to singleTo("يرفض أن", "He refused to sign the paper.", "رَفَضَ أَنْ يَقُومَ بِتَوْقِيعِ الْوَرَقَةِ."),
        "agree" to singleTo("يوافق أن", "They agreed to meet at noon.", "وَافَقُوا عَلَى اللِّقَاءِ ظُهْراً."),
        "offer" to singleTo("يعرض أن", "He offered to drive us home.", "عَرَضَ أَنْ يُوصِلَنَا إِلَى الْمَنْزِلِ."),
        "manage" to singleTo("يتمكن من", "She managed to solve the puzzle.", "تَمَكَّنَتْ مِنْ حَلِّ اللُّغْزِ."),
        "fail" to singleTo("يفشل في", "He failed to notice the sign.", "فَشِلَ فِي مُلَاحَظَةِ اللَّافِتَةِ."),
        "learn" to singleTo("يتعلم أن", "Children learn to read early.", "يَتَعَلَّمُ الْأَطْفَالُ الْقِرَاءَةَ مُبَكِّراً."),
        "choose" to singleTo("يختار أن", "She chose to study medicine.", "اخْتَارَتْ أَنْ تَدْرُسَ الطِّبَّ."),
        "afford" to singleTo("يستطيع تحمّل تكلفة", "I can't afford to buy a new car.", "لَا أَسْتَطِيعُ تَحَمُّلَ ثَمَنِ سَيَّارَةٍ جَدِيدَةٍ."),
        "pretend" to singleTo("يتظاهر بـ", "He pretended to sleep.", "تَظَاهَرَ بِالنَّوْمِ."),
        "seem" to singleTo("يبدو أن", "She seems to know the answer.", "يَبْدُو أَنَّهَا تَعْرِفُ الْإِجَابَةَ."),
        "appear" to singleTo("يظهر / يبدو أن", "They appear to have left.", "يَبْدُو أَنَّهُمْ غَادَرُوا."),
        "tend" to singleTo("يميل إلى أن", "Prices tend to rise in summer.", "تَمِيلُ الْأَسْعَارُ إِلَى الِارْتِفَاعِ صَيْفاً."),
        "stop" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.VERB_ING,
                formulaEn = "stop + -ing",
                formulaAr = "stop + -ing (توقُّف عن فعل)",
                meaningAr = "يتوقف عن فعل شيء كان يفعله",
                exampleEn = "He stopped drinking coffee at night.",
                exampleAr = "تَوَقَّفَ عَنْ شُرْبِ الْقَهْوَةِ لَيْلاً."
            ),
            VerbPatternEntry(
                type = VerbPatternType.TO_INFINITIVE,
                formulaEn = "stop + to-infinitive",
                formulaAr = "stop + to + المصدر (توقُّف لِغَرَض)",
                meaningAr = "يتوقف مؤقتاً لكي يفعل شيئاً آخر",
                exampleEn = "He stopped to drink a cup of coffee.",
                exampleAr = "تَوَقَّفَ لِكَيْ يَشْرَبَ فِنْجَانَ قَهْوَةٍ."
            )
        ),
        "remember" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.VERB_ING,
                formulaEn = "remember + -ing (past memory)",
                formulaAr = "remember + -ing (ذكرى سابقة)",
                meaningAr = "يتذكر شيئاً حدث في الماضي",
                exampleEn = "I remember locking the door.",
                exampleAr = "أَتَذَكَّرُ أَنَّنِي أَقْفَلْتُ الْبَابَ."
            ),
            VerbPatternEntry(
                type = VerbPatternType.TO_INFINITIVE,
                formulaEn = "remember + to-infinitive (task)",
                formulaAr = "remember + to + المصدر (مهمة واجبة)",
                meaningAr = "لا ينسى أن يفعل شيئاً",
                exampleEn = "Remember to lock the door.",
                exampleAr = "تَذَكَّرْ أَنْ تُقْفِلَ الْبَابَ."
            )
        ),
        "forget" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.VERB_ING,
                formulaEn = "forget + -ing (past event)",
                formulaAr = "forget + -ing (حدث ماضٍ)",
                meaningAr = "ينسى حدثاً وقع بالفعل",
                exampleEn = "I'll never forget visiting Alexandria.",
                exampleAr = "لَنْ أَنْسَى زِيَارَةَ الْإِسْكَنْدَرِيَّةِ أَبَداً."
            ),
            VerbPatternEntry(
                type = VerbPatternType.TO_INFINITIVE,
                formulaEn = "forget + to-infinitive (omitted task)",
                formulaAr = "forget + to + المصدر (نسيان أداء مهمة)",
                meaningAr = "ينسى أن يفعل شيئاً",
                exampleEn = "Don't forget to send the email.",
                exampleAr = "لَا تَنْسَ إِرْسَالَ الْبَرِيدِ الْإِلِكْتُرُونِيِّ."
            )
        ),
        "try" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.TO_INFINITIVE,
                formulaEn = "try + to-infinitive (effort)",
                formulaAr = "try + to + المصدر (محاولة ببذل جهد)",
                meaningAr = "يحاول فعل شيء صعب",
                exampleEn = "I tried to open the jar, but it was stuck.",
                exampleAr = "حَاوَلْتُ فَتْحَ الْبَرْطَمَانِ لَكِنَّهُ كَانَ عَالِقاً."
            ),
            VerbPatternEntry(
                type = VerbPatternType.VERB_ING,
                formulaEn = "try + -ing (experiment)",
                formulaAr = "try + -ing (تجربة حل)",
                meaningAr = "يجرّب حلاً ليرى نتيجته",
                exampleEn = "Try restarting the phone.",
                exampleAr = "جَرِّبْ إِعَادَةَ تَشْغِيلِ الْهَاتِفِ."
            )
        ),
        "regret" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.VERB_ING,
                formulaEn = "regret + -ing (past action)",
                formulaAr = "regret + -ing (ندم على الماضي)",
                meaningAr = "يندم على فعل شيء في الماضي",
                exampleEn = "She regrets selling her old house.",
                exampleAr = "تَنْدَمُ عَلَى بَيْعِ مَنْزِلِهَا الْقَدِيمِ."
            ),
            VerbPatternEntry(
                type = VerbPatternType.TO_INFINITIVE,
                formulaEn = "regret + to-infinitive (formal news)",
                formulaAr = "regret + to + المصدر (إبلاغ بخبر سيئ)",
                meaningAr = "يأسف لإبلاغ شخص بخبر",
                exampleEn = "We regret to inform you of the delay.",
                exampleAr = "نَأْسَفُ لِإِبْلَاغِكُمْ بِالتَّأْخِيرِ."
            )
        ),
        "run" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.NONE,
                formulaEn = "run (intransitive / object noun)",
                formulaAr = "لا يأخذ مصدراً أو -ing كمفعول مباشر",
                meaningAr = "يجري / يدير (يتبعه ظرف أو حرف جر أو اسم)",
                exampleEn = "He runs five kilometers every morning.",
                exampleAr = "يَجْرِي خَمْسَةَ كِيلُومِتْرَاتٍ كُلَّ صَبَاحٍ.",
                noteEn = "Note: 'run to + verb' is rare; usually use 'run + adverb/preposition' or 'run + noun (manage)'.",
                noteAr = "يأتي غالباً متبوعاً بظرف أو اسم مباشر مثل run a company."
            )
        ),
        "go" to listOf(
            VerbPatternEntry(
                type = VerbPatternType.VERB_ING,
                formulaEn = "go + -ing (activities)",
                formulaAr = "go + -ing (أنشطة وهوايات)",
                meaningAr = "يذهب لممارسة نشاط (مثل السباحة أو التسوق)",
                exampleEn = "We go swimming on Fridays.",
                exampleAr = "نَذْهَبُ لِلسِّبَاحَةِ يَوْمَ الْجُمُعَةِ."
            )
        ),
        "arrive" to singleNone("يصل (لازم، يتبعه at/in)", "The train arrived at noon.", "وَصَلَ الْقِطَارُ ظُهْراً."),
        "sleep" to singleNone("ينام (فعل لازم)", "The baby sleeps peacefully.", "يَنَامُ الطِّفْلُ بِهُدُوءٍ."),
        "die" to singleNone("يموت (فعل لازم)", "The flowers died without water.", "ذَبُلَتِ الزُّهُورُ وَمَاتَتْ بِدُونِ مَاءٍ."),
        "happen" to singleNone("يحدث (فعل لازم، لا يُبنى للمجهول)", "Mistakes happen to everyone.", "تَحْدُثُ الْأَخْطَاءُ مَعَ الْجَمِيعِ."),
        "exist" to singleNone("يوجد (فعل لازم)", "Simple solutions still exist.", "لَا تَزَالُ هُنَاكَ حُلُولٌ بَسِيطَةٌ."),
        "fall" to singleNone("يسقط (فعل لازم)", "Leaves fall in autumn.", "تَتَسَاقَطُ الْأَوْرَاقُ فِي الْخَرِيفِ."),
        "sit" to singleNone("يجلس (فعل لازم)", "Please sit near the window.", "مِنْ فَضْلِكَ اجْلِسْ بِقُرْبِ النَّافِذَةِ."),
        "stand" to singleNone("يقف (فعل لازم)", "They stood for ten minutes.", "وَقَفُوا لِمُدَّةِ عَشْرِ دَقَائِقَ."),
        "wait" to singleNone("ينتظر (يتبعه for أو to-infinitive للغرض)", "We waited for the bus.", "انْتَظَرْنَا الْحَافِلَةَ."),
        "listen" to singleNone("يستمع (يتبعه to + اسم)", "She listens to classical music.", "تَسْتَمِعُ إِلَى الْمُوسِيقَى الْكِلَاسِيكِيَّةِ."),
        "belong" to singleNone("ينتمي إلى (يتبعه to + اسم)", "This book belongs to Omar.", "هَذَا الْكِتَابُ يَخُصُّ عُمَرَ.")
    )

    private fun singleIng(meaningAr: String, exEn: String, exAr: String) = listOf(
        VerbPatternEntry(
            type = VerbPatternType.VERB_ING,
            formulaEn = "verb + -ing",
            formulaAr = "فعل + -ing",
            meaningAr = meaningAr,
            exampleEn = exEn,
            exampleAr = exAr
        )
    )

    private fun singleTo(meaningAr: String, exEn: String, exAr: String) = listOf(
        VerbPatternEntry(
            type = VerbPatternType.TO_INFINITIVE,
            formulaEn = "verb + to-infinitive",
            formulaAr = "فعل + to + المصدر",
            meaningAr = meaningAr,
            exampleEn = exEn,
            exampleAr = exAr
        )
    )

    private fun singleNone(meaningAr: String, exEn: String, exAr: String) = listOf(
        VerbPatternEntry(
            type = VerbPatternType.NONE,
            formulaEn = "none (intransitive)",
            formulaAr = "فعل لازم — لا يأخذ مصدراً أو -ing",
            meaningAr = meaningAr,
            exampleEn = exEn,
            exampleAr = exAr
        )
    )
}
