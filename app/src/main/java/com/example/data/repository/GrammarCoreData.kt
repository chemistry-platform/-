package com.example.data.repository

import com.example.domain.model.GrammarExample
import com.example.domain.model.GrammarLesson
import com.example.domain.model.GrammarQuestion
import com.example.domain.model.GrammarRuleUse
import com.example.domain.model.GrammarWordPattern

object GrammarCoreData {

    fun getCoreLessons(): List<GrammarLesson> = listOf(
        GrammarLesson(
            id = "cond_first",
            titleEn = "First Conditional",
            titleAr = "الحالة الشرطية الأولى",
            category = "Conditionals and wishes",
            level = "B1",
            curriculum = "Egyptian Secondary",
            overviewEn = "The first conditional is used to talk about actions or events in the future that are likely or possible to happen.",
            overviewAr = "تُستخدم الحالة الشرطية الأولى للتعبير عن أحداث أو مواقف محتملة الوقوع في المستقبل.",
            formEn = "If + Present Simple, Future Simple (will + base verb)",
            formAr = "If + مضارع بسيط، مستقبل بسيط (will + المصدر)",
            rules = listOf(
                GrammarRuleUse(1, "Used for real and realistic future possibilities.", "تُستخدم للإمكانيات الواقعية والمحتملة في المستقبل."),
                GrammarRuleUse(2, "The comma is used when the 'If' clause comes first.", "تُستخدم الفاصلة عندما تبدأ الجملة بأداة الشرط If.")
            ),
            examples = listOf(
                GrammarExample("If it rains, we will stay at home.", "لو تمطر، سنبقى في المنزل.", "If it rains, we will stay at home.", "إذا أمطرت، سنبقى في المنزل.", "rains"),
                GrammarExample("If you study hard, you will pass the exam.", "إذا درست بجد، ستنجح في الامتحان.", "If you study hard, you will pass the exam.", "إذا درست بجد، ستجتاز الامتحان.", "study"),
                GrammarExample("She will be late if she misses the bus.", "ستتأخر إذا فاتتها الحافلة.", "She will be late if she misses the bus.", "ستتأخر إذا فاتها الأتوبيس.", "misses"),
                GrammarExample("If they invite me, I will go.", "إذا دعوني، سأذهب.", "If they invite me, I will go.", "إذا دعوني، فسأذهب.", "invite"),
                GrammarExample("We will buy a car if we save enough money.", "سنشتري سيارة إذا وفرنا نقوداً كافية.", "We will buy a car if we save enough money.", "سنشتري سيارة إذا ادخرنا ما يكفي من المال.", "save"),
                GrammarExample("If you don't hurry, you will miss the train.", "إذا لم تتعجل، سيفوتك القطار.", "If you don't hurry, you will miss the train.", "إذا لم تستعجل، فسيفوتك القطار.", "hurry"),
                GrammarExample("He will help us if he has time.", "سيساعدنا إذا كان لديه وقت.", "He will help us if he has time.", "سيساعدنا إذا كان لديه وقت.", "has"),
                GrammarExample("If the weather is good, we will go out.", "إذا كان الطقس جميلاً، سنخرج.", "If the weather is good, we will go out.", "إذا كان الطقس جيداً، سنخرج.", "is")
            ),
            comparisonNotesEn = "Unlike the second conditional, the first conditional refers to real, probable future events.",
            comparisonNotesAr = "على عكس الحالة الثانية، تشير الحالة الأولى إلى أحداث حقيقية ومحتملة في المستقبل.",
            commonMistakesEn = listOf("Don't use 'will' in the if-clause (Incorrect: If it will rain... -> Correct: If it rains...)."),
            commonMistakesAr = listOf("لا تستخدم 'will' في جملة الشرط (خطأ: If it will rain... -> صحيح: If it rains...)."),
            watchOutEn = "Modals like can, may, or must can replace 'will' in the main clause.",
            watchOutAr = "يمكن استخدام الأفعال الناقصة مثل can أو may أو must بدلاً من will في جواب الشرط.",
            arabicVsEnglishEn = "Arabic uses المضارع (Present) after 'إذا' or 'لو', followed by المستقبل or الماضي.",
            arabicVsEnglishAr = "تستخدم العربية الفعل المضارع بعد 'إذا' أو 'لو'، يليه الفعل المستقبل أو الماضي.",
            aliasesEn = listOf("first conditional", "if clauses", "real conditionals"),
            aliasesAr = listOf("الحالة الشرطية الأولى", "أداة الشرط", "لو", "شرط")
        ),
        GrammarLesson(
            id = "reported_speech",
            titleEn = "Direct and Indirect Speech",
            titleAr = "الكلام المباشر وغير المباشر",
            category = "Direct and indirect speech",
            level = "B2",
            curriculum = "Egyptian Secondary",
            overviewEn = "Reported speech is used to communicate what someone else said without quoting them directly.",
            overviewAr = "يُستخدم الكلام غير المباشر لنقل ما قاله شخص آخر دون استخدام اقتباس مباشر.",
            formEn = "Reporting Verb + (that) + Backshifted Tense",
            formAr = "فعل القول + (that) + رجوع الزمن للماضي",
            rules = listOf(
                GrammarRuleUse(1, "Shift tenses one step back into the past when the reporting verb is in the past.", "نرجع الأزمان خطوة للوراء في الماضي عندما يكون فعل القول في الماضي."),
                GrammarRuleUse(2, "Change pronouns and time/place adverbs accordingly.", "تغيير الضمائر وأظرف الزمان والمكان تبعاً لذلك.")
            ),
            examples = listOf(
                GrammarExample("He said, 'I am happy.' -> He said that he was happy.", "قال: 'أنا سعيد' -> قال إنه كان سعيداً.", "He said that he was happy.", "قال إنه كان سعيداً.", "was"),
                GrammarExample("She said, 'I will call you.' -> She said that she would call me.", "قالت: 'سأتصل بك' -> قالت إنها ستتصل بي.", "She said that she would call me.", "قالت إنها ستتصل بي.", "would"),
                GrammarExample("They said, 'We are working.' -> They said they were working.", "قالوا: 'نحن نعمل' -> قالوا إنهم كانوا يعملون.", "They said they were working.", "قالوا إنهم كانوا يعملون.", "were"),
                GrammarExample("He said, 'I finished my homework.' -> He said he had finished his homework.", "قال: 'أنهيت واجباتي' -> قال إنه أنهى واجباته.", "He said he had finished his homework.", "قال إنه أنهى واجباته.", "had"),
                GrammarExample("She asked, 'Where do you live?' -> She asked where I lived.", "سألت: 'أين تسكن؟' -> سألت أين أكن.", "She asked where I lived.", "سألت أين كنت أعيش.", "lived"),
                GrammarExample("He asked, 'Are you ready?' -> He asked if I was ready.", "سأل: 'هل أنت مستعد؟' -> سأل عما إذا كنت مستعداً.", "He asked if I was ready.", "سأل عما إذا كنت مستعداً.", "if"),
                GrammarExample("She told me, 'Open the door.' -> She told me to open the door.", "قالت لي: 'افتح الباب' -> طالبتني بفتح الباب.", "She told me to open the door.", "أخبرتني أن أفتح الباب.", "to open"),
                GrammarExample("He said, 'Don't be late.' -> He told me not to be late.", "قال: 'لا تتأخر' -> أخبرني ألا أتأخر.", "He told me not to be late.", "أخبرني ألا أتأخر.", "not to be")
            ),
            comparisonNotesEn = "Direct speech quotes exact words using quotation marks; indirect speech reports the meaning.",
            comparisonNotesAr = "الكلام المباشر ينقل الكلمات بحرفيتها بين علامات التنصيص؛ بينما غير المباشر ينقل المعنى.",
            commonMistakesEn = listOf("Forgetting to shift pronouns and time expressions (e.g., 'today' to 'that day')."),
            commonMistakesAr = listOf("نسيان تغيير الضمائر وتعبيرات الوقت (مثل تحويل today إلى that day)."),
            watchOutEn = "If the reporting verb is in the present tense (e.g., he says), do not backshift tenses.",
            watchOutAr = "إذا كان فعل القول في المضارع (مثل he says)، فلا يتم تغيير الأزمنة للماضي.",
            wordList = listOf(
                GrammarWordPattern("tell", "يخبر", "tell + object + to-infinitive", "يخبر + مفعول + أن يفعل", "He told me to wait.", "أخبرني أن أنتظر."),
                GrammarWordPattern("ask", "يسأل / يطلب", "ask + object + to-infinitive", "يطلب من + مفعول + أن يفعل", "She asked him to help.", "طلبت منه أن يساعد."),
                GrammarWordPattern("suggest", "يقترح", "suggest + -ing / that + subject + bare infinitive", "يقترح + فعل مضاف إليه ing أو that", "He suggested going out.", "اقترح الخروج."),
                GrammarWordPattern("promise", "يعد", "promise + to-infinitive / that", "يعد أن يفعل", "She promised to be on time.", "وعدت بأن تكون في الموعد.")
            ),
            aliasesEn = listOf("reported speech", "indirect speech", "reporting verbs"),
            aliasesAr = listOf("الكلام غير المباشر", "الكلام المباشر", "أفعال القول")
        )
    )

    fun getCoreQuestions(): List<GrammarQuestion> = listOf(
        GrammarQuestion(
            id = "q_cond_1",
            lessonId = "cond_first",
            questionType = "MCQ",
            promptEn = "If it ____, we will stay at home.",
            promptAr = "إذا ____، سنبقى في المنزل.",
            options = listOf("rains", "rained", "will rain", "rain"),
            correctAnswer = "rains",
            explanationEn = "First conditional uses Present Simple in the if-clause ('rains').",
            explanationAr = "تستخدم الحالة الشرطية الأولى مضارع بسيط في جملة الشرط (rains).",
            curriculumTag = "Egyptian Secondary"
        ),
        GrammarQuestion(
            id = "q_cond_2",
            lessonId = "cond_first",
            questionType = "MCQ",
            promptEn = "If you study hard, you ____ pass the exam.",
            promptAr = "إذا درست بجد، ____ في الامتحان.",
            options = listOf("will", "would", "passed", "pass"),
            correctAnswer = "will",
            explanationEn = "Main clause of first conditional takes Future Simple ('will + base verb').",
            explanationAr = "جواب الشرط في الحالة الأولى يأخذ مستقبل بسيط (will + المصدر).",
            curriculumTag = "British"
        ),
        GrammarQuestion(
            id = "q_rep_1",
            lessonId = "reported_speech",
            questionType = "MCQ",
            promptEn = "He said, 'I am happy.' -> He said that he ____ happy.",
            promptAr = "قال: 'أنا سعيد' -> قال إنه ____ سعيداً.",
            options = listOf("is", "was", "be", "has been"),
            correctAnswer = "was",
            explanationEn = "Tenses backshift from present ('am') to past ('was') after past reporting verb.",
            explanationAr = "يتم إرجاع الزمن من المضارع (am) إلى الماضي (was) بعد فعل القول الماضي.",
            curriculumTag = "Egyptian Secondary"
        )
    )
}
