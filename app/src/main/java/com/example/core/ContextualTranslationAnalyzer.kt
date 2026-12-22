package com.example.core

import com.example.domain.model.ContextualWordChip
import com.example.domain.model.DetectedIdiom
import com.example.domain.model.PhraseDetailItem
import java.util.Locale

/**
 * Fast, 100% offline, deterministic semantic & contextual analyzer for EN <-> AR.
 * Identifies idioms, phrasal verbs, and polysemous collocations before and after
 * on-device ML Kit inference so contextual phrases (e.g., "running a company" -> "يدير شركة")
 * are never translated literally word-for-word.
 */
object ContextualTranslationAnalyzer {

    data class IdiomKnowledge(
        val phrase: String,
        val englishMeaning: String,
        val arabicMeaning: String,
        val example: String = "",
        val isPhrasalVerb: Boolean = false,
        val usageNote: String? = null,
        val explanationArabic: String = "",
        val exampleArabic: String = ""
    )

    private data class EnContextRewriteRule(
        val regex: Regex,
        val replacementBuilder: (MatchResult) -> String,
        val literalArBugRegex: Regex? = null,
        val fixedArabicVerb: String? = null
    )

    private data class ArContextRewriteRule(
        val regex: Regex,
        val englishEquivalent: String
    )

    // Curated high-frequency idioms & phrasal verbs used for offline contextual recognition
    // and sentence-level disambiguation alongside live Wiktionary lookups.
    private val CURATED_EN_IDIOMS: List<IdiomKnowledge> = listOf(
        IdiomKnowledge(
            phrase = "in the long run",
            englishMeaning = "over a long period of time; ultimately",
            arabicMeaning = "على المدى الطويل؛ في نهاية المطاف",
            example = "Investing in education pays off in the long run.",
            explanationArabic = "يصف النتائج أو العواقب التي تتجلى بعد مرور فترة زمنية ممتدة لا في اللحظة الراهنة.",
            exampleArabic = "الاستثمار في التعليم يؤتي ثماره على المدى الطويل."
        ),
        IdiomKnowledge(
            phrase = "in the short run",
            englishMeaning = "over a brief period of time; immediately",
            arabicMeaning = "على المدى القصير",
            example = "The plan looks costly in the short run.",
            explanationArabic = "يشير إلى الآثار أو التكاليف القريبة التي تظهر خلال فترة وجيزة قبل استقرار النتائج النهائية.",
            exampleArabic = "تبدو الخطة مكلفة على المدى القصير."
        ),
        IdiomKnowledge(
            phrase = "on the run",
            englishMeaning = "fleeing from the authorities or continually busy",
            arabicMeaning = "هاربٌ؛ في حالة فِرار أو انشغال دائم",
            example = "The suspect was on the run for weeks.",
            explanationArabic = "يُستعمل لوصف شخص يتوارى هرباً من الملاحقة أو يتحرك على عجل دون توقف.",
            exampleArabic = "ظلّ المشتبه به هارباً لعدة أسابيع."
        ),
        IdiomKnowledge(
            phrase = "run out of",
            englishMeaning = "to exhaust the supply of something; have none left",
            arabicMeaning = "يَنْفَدُ مِنْ؛ يَسْتَنْفِدُ",
            example = "We are running out of time.",
            isPhrasalVerb = true,
            explanationArabic = "يعني استهلاك المخزون أو الوقت أو الطاقة حتى لا يتبقى منه شيء.",
            exampleArabic = "الوقت ينفد منا."
        ),
        IdiomKnowledge(
            phrase = "run into",
            englishMeaning = "to meet someone unexpectedly or encounter a problem",
            arabicMeaning = "يُصَادِفُ (شخصاً)؛ يَوَاجِهُ (مشكلة)",
            example = "I ran into an old friend at the station.",
            isPhrasalVerb = true,
            explanationArabic = "يدل على الالتقاء العرضي بشخص دون موعد أو الاصطدام بعقبة غير متوقعة.",
            exampleArabic = "صادفت صديقاً قديماً في المحطة."
        ),
        IdiomKnowledge(
            phrase = "run across",
            englishMeaning = "to find or meet by chance",
            arabicMeaning = "يَعْثُرُ عَلَى صُدْفَةً؛ يُصَادِفُ",
            example = "She ran across an interesting article yesterday.",
            isPhrasalVerb = true,
            explanationArabic = "يشير إلى العثور على شيء أو مقابلة شخص بالمصادفة البحتة أثناء البحث أو التجوال.",
            exampleArabic = "عثرتْ بالصدفة على مقالٍ شيّق أمس."
        ),
        IdiomKnowledge(
            phrase = "run over",
            englishMeaning = "to exceed a time limit, review quickly, or hit with a vehicle",
            arabicMeaning = "يَتَجَاوَزُ (الوقت)؛ يُرَاجِعُ سَرِيعاً؛ يَدْهَسُ",
            example = "The meeting ran over by twenty minutes.",
            isPhrasalVerb = true,
            explanationArabic = "يتغيّر معناه بحسب السياق بين تجاوز الوقت المحدد أو مراجعة النقاط بسرعة أو الدهس.",
            exampleArabic = "تجاوز الاجتماع وقته المحدد بعشرين دقيقة."
        ),
        IdiomKnowledge(
            phrase = "run out of steam",
            englishMeaning = "to lose energy, momentum, or enthusiasm before finishing",
            arabicMeaning = "تَخُورُ قُوَاهُ؛ يَفْقِدُ حَمَاسَهُ أَوْ زَخَمَهُ",
            example = "The campaign ran out of steam halfway through the month.",
            explanationArabic = "يصف تراجع الاندفاع أو النشاط وتلاشي الزخم قبل بلوغ الغاية.",
            exampleArabic = "فقدت الحملة زخمها في منتصف الشهر."
        ),
        IdiomKnowledge(
            phrase = "run wild",
            englishMeaning = "to behave without control or restraint",
            arabicMeaning = "يَنْفَلِتُ؛ يَسْرَحُ دُونَ رَقِيبٍ أَوْ قَيْدٍ",
            example = "Her imagination ran wild after reading the story.",
            explanationArabic = "يصف جموح الخيال أو التصرف بحرية تامة دون ضابط أو كابح.",
            exampleArabic = "سرح خيالها بعيداً بعد قراءة القصة."
        ),
        IdiomKnowledge(
            phrase = "run the risk",
            englishMeaning = "to do something that might result in a bad outcome or loss",
            arabicMeaning = "يُخَاطِرُ بِـ؛ يُعَرِّضُ نَفْسَهُ لِخَطَرِ",
            example = "If you skip backups, you run the risk of losing your files.",
            explanationArabic = "يعني الإقدام على فعل قد يترتب عليه ضرر أو خسارة محتملة.",
            exampleArabic = "إذا أهملت النسخ الاحتياطي، فإنك تخاطر بفقدان ملفاتك."
        ),
        IdiomKnowledge(
            phrase = "dry run",
            englishMeaning = "a rehearsal or practice session before the actual event",
            arabicMeaning = "تَجْرِبَةٌ تَمْهِيدِيَّةٌ؛ بَرُوفَا قَبْلَ التَّنْفِيذِ الفِعْلِيِّ",
            example = "Let's do a dry run of the presentation before tomorrow.",
            explanationArabic = "يشير إلى إجراء تدريب أو اختبار عملي مسبق لاكتشاف الأخطاء قبل التنفيذ الحقيقي.",
            exampleArabic = "لنجرِ تجربة تمهيدية للعرض التقديمي قبل الغد."
        ),
        IdiomKnowledge(
            phrase = "hit and run",
            englishMeaning = "a road accident in which the driver flees without stopping, or a brief sudden attack",
            arabicMeaning = "حَادِثُ دَهْسٍ وَفِرَارٍ؛ هُجُومٌ خَاطِفٌ",
            example = "Police are investigating a hit and run near the square.",
            explanationArabic = "يصف اصطدام مركبة ولاذ سائقها بالفرار فوراً، كما يُطلق على ضربة سريعة يتبعها انسحاب.",
            exampleArabic = "تحقق الشرطة في حادث صدم وفرار قرب الميدان."
        ),
        IdiomKnowledge(
            phrase = "cut and run",
            englishMeaning = "to leave a difficult situation suddenly in order to escape trouble",
            arabicMeaning = "يَلُوذُ بِالْفِرَارِ؛ يَنْسَحِبُ سَرِيعاً عِنْدَ الأَزْمَةِ",
            example = "Instead of solving the crisis, the partner decided to cut and run.",
            explanationArabic = "يعبّر عن التخلّي المفاجئ عن الموقف الصعب والانسحاب هرباً من تبعاته.",
            exampleArabic = "بدلاً من حلّ الأزمة، قرر الشريك الانسحاب والهرب."
        ),
        IdiomKnowledge(
            phrase = "in the running",
            englishMeaning = "having a realistic chance of winning or being selected",
            arabicMeaning = "فِي دَائِرَةِ الْمُنَافَسَةِ؛ مُرَشَّحٌ بِقُوَّةٍ",
            example = "Three candidates are still in the running for the award.",
            explanationArabic = "يُقال عمّن لا يزال يحتفظ بفرصة حقيقية للفوز أو الاختيار في سباق أو منصب.",
            exampleArabic = "لا يزال ثلاثة مرشحين في دائرة المنافسة على الجائزة."
        ),
        IdiomKnowledge(
            phrase = "spring into action",
            englishMeaning = "to suddenly become active and start working or responding quickly",
            arabicMeaning = "يَنْطَلِقُ لِلْعَمَلِ فَوْراً؛ يَتَحَرَّكُ بِسُرْعَةٍ",
            example = "Firefighters sprang into action as soon as the alarm rang.",
            explanationArabic = "يصف هذا التعبير الانتقال المفاجئ من السكون أو الانتظار إلى الاستجابة السريعة والحاسمة فور وقوع حدث أو طارئ.",
            exampleArabic = "انطلق رجال الإطفاء إلى العمل فور رنين جرس الإنذار."
        ),
        IdiomKnowledge(
            phrase = "spring up",
            englishMeaning = "to appear, grow, or develop suddenly and often unexpectedly",
            arabicMeaning = "يَظْهَرُ فَجْأَةً؛ يَنْشَأُ بِسُرْعَةٍ",
            example = "New cafes have sprung up all across the neighborhood.",
            explanationArabic = "يُستعمل لوصف ظهور أو نشوء مبانٍ أو مشاريع أو أفكار جديدة بشكل مفاجئ وسريع.",
            exampleArabic = "ظهرت مقاهٍ جديدة في مختلف أنحاء الحي."
        ),
        IdiomKnowledge(
            phrase = "spring on",
            englishMeaning = "to surprise someone with news, a request, or a question unexpectedly",
            arabicMeaning = "يُفَاجِئُ شَخْصاً بـِ",
            example = "Please don't spring extra tasks on the team right before closing.",
            explanationArabic = "يعني مباغتة شخص بطلب أو خبر أو سؤال لم يكن مستعداً له.",
            exampleArabic = "يرجى عدم مفاجأة الفريق بمهام إضافية قبيل نهاية الدوام."
        ),
        IdiomKnowledge(
            phrase = "spring back",
            englishMeaning = "to recover quickly or return to an original position or shape",
            arabicMeaning = "يَرْتَدُّ؛ يَتَعَافَى بِسُرْعَةٍ",
            example = "The branch sprang back once he let go of it.",
            explanationArabic = "يعبّر عن الارتداد الفوري إلى الوضع الأصلي أو التعافي السريع بعد صدمة أو ضغط.",
            exampleArabic = "ارتدّ الغصن إلى مكانه بمجرد أن أفْلته."
        ),
        IdiomKnowledge(
            phrase = "spring from",
            englishMeaning = "to originate from or be caused by something",
            arabicMeaning = "يَنْبُعُ مِنْ؛ يَنْشَأُ عَنْ",
            example = "Many misunderstandings spring from poor communication.",
            explanationArabic = "يدل على أن شيئاً ما له أصل أو سبب مباشر ينبع منه.",
            exampleArabic = "تنشأ كثير من حالات سوء الفهم عن ضعف التواصل."
        ),
        IdiomKnowledge(
            phrase = "spring for",
            englishMeaning = "to generously pay for something, especially as a treat",
            arabicMeaning = "يَتَكَرَّمُ بِدَفْعِ ثَمَنِ؛ يَعْزِمُ عَلَى",
            example = "She decided to spring for dinner to celebrate the promotion.",
            explanationArabic = "تعبير غير رسمي يعني التبرّع بسخاء لدفع تكلفة شيء كضيافة أو مكافأة.",
            exampleArabic = "قرّرت أن تتكرم بدفع حساب العشاء احتفالاً بالترقية."
        ),
        IdiomKnowledge(
            phrase = "spring a leak",
            englishMeaning = "to develop a hole or crack through which liquid or air escapes",
            arabicMeaning = "يَثْقُبُ وَيُسَرِّبُ؛ يَبْدَأُ بِالتَّسَرُّبِ",
            example = "The wooden boat sprang a leak miles from shore.",
            explanationArabic = "يصف حدوث ثقب أو شق مفاجئ في إناء أو قارب أو إطار يسمح بتسرّب السائل أو الهواء.",
            exampleArabic = "بدأ القارب الخشبي يُسرّب الماء على بُعد أميال من الشاطئ."
        ),
        IdiomKnowledge(
            phrase = "spring chicken",
            englishMeaning = "a young or inexperienced person (usually used negatively)",
            arabicMeaning = "شَابٌّ يَافِعٌ؛ صَغِيرُ السِّنِّ",
            example = "My grandfather is no spring chicken, yet he jogs every morning.",
            explanationArabic = "يُقال غالباً في صيغة النفي للإشارة بأسلوب لطيف إلى أن الشخص لم يعد صغيراً في السن.",
            exampleArabic = "لم يعد جدي شاباً يافعاً، ومع ذلك يركض كل صباح."
        ),
        IdiomKnowledge(
            phrase = "no spring chicken",
            englishMeaning = "no longer young",
            arabicMeaning = "لَمْ يَعُدْ صَغِيرَ السِّنِّ",
            example = "He is no spring chicken, so he prefers resting after lunch.",
            explanationArabic = "تعبير اصطلاحي يعني أن المرء تقدّم به العمر ولم يعد في سن الشباب.",
            exampleArabic = "لم يعد صغير السن، لذا يفضّل الاستراحة بعد الغداء."
        ),
        IdiomKnowledge(
            phrase = "spring cleaning",
            englishMeaning = "a thorough cleaning of a house or room, traditionally in spring",
            arabicMeaning = "التَّنْظِيفُ الرَّبِيعِيُّ؛ تَنْظِيفٌ شَامِلٌ",
            example = "We spent Saturday doing a deep spring cleaning of the kitchen.",
            explanationArabic = "يشير إلى تنظيف وترتيب شامل وعميق للمنزل أو المكتب يُجرى عادةً في مطلع فصل الربيع.",
            exampleArabic = "أمضينا يوم السبت في تنظيف المطبخ تنظيفاً شاملاً."
        ),
        IdiomKnowledge(
            phrase = "spring to mind",
            englishMeaning = "to come suddenly into one's thoughts or memory",
            arabicMeaning = "يَتَبَادَرُ إِلَى الذِّهْنِ؛ يَخْطُرُ بِالْبَالِ",
            example = "Cairo is the first city that springs to mind.",
            explanationArabic = "يُستخدم عندما تخطر فكرة أو اسم أو ذكرى في ذهن الشخص بشكل تلقائي وفوري.",
            exampleArabic = "القاهرة هي أول مدينة تتبادر إلى الذهن."
        ),
        IdiomKnowledge(
            phrase = "spring to life",
            englishMeaning = "to suddenly become active, lively, or animated",
            arabicMeaning = "يَدِبُّ فِيهِ النَّشَاطُ؛ يَنْبِضُ بِالْحَيَاةِ",
            example = "The quiet market springs to life right after sunrise.",
            explanationArabic = "يعني تحوّل مكان أو شخص أو آلة من الهدوء أو السكون إلى الحيوية والنشاط فجأة.",
            exampleArabic = "يدبّ النشاط في السوق الهادئة فور شروق الشمس."
        ),
        IdiomKnowledge(
            phrase = "hope springs eternal",
            englishMeaning = "people always continue to hope even in difficult circumstances",
            arabicMeaning = "الأَمَلُ يَبْقَى مُتَجَدِّداً دَائِماً",
            example = "Although the team lost again, hope springs eternal among the fans.",
            explanationArabic = "مثل يعني أن الإنسان يظل متمسكاً بالأمل رغم الصعوبات والإخفاقات المتكررة.",
            exampleArabic = "رغم خسارة الفريق مجدداً، يظل الأمل متجدداً لدى المشجعين."
        ),
        IdiomKnowledge(
            phrase = "spring a surprise",
            englishMeaning = "to announce or do something completely unexpected",
            arabicMeaning = "يُفَجِّرُ مُفَاجَأَةً؛ يَأْتِي بِمُفَاجَأَةٍ",
            example = "The coach sprang a surprise by starting the rookie.",
            explanationArabic = "يعني القيام بخطوة أو إعلان أمر غير متوقع يُدهش الآخرين.",
            exampleArabic = "فجّر المدرب مفاجأة بإشراك اللاعب الناشئ في التشكيلة الأساسية."
        ),
        IdiomKnowledge(
            phrase = "spring in one's step",
            englishMeaning = "a cheerful, energetic, and confident way of walking",
            arabicMeaning = "خِفَّةٌ وَحَيَوِيَّةٌ فِي الْخُطْوَةِ",
            example = "After hearing the good news, she walked with a spring in her step.",
            explanationArabic = "يصف المشي بنشاط ومرح وثقة واضحة نتيجة شعور بالسعادة أو التفاؤل.",
            exampleArabic = "بعد سماع الأخبار السارة، مشت بخفة وحيوية في خطواتها."
        ),
        IdiomKnowledge(
            phrase = "take action",
            englishMeaning = "to do something official or decisive to deal with a situation",
            arabicMeaning = "يَتَّخِذُ إِجْرَاءً؛ يَتَحَرَّكُ لِمُعَالَجَةِ الأَمْرِ",
            example = "The committee must take action immediately.",
            explanationArabic = "يعني الانتقال من النقاش أو الانتظار إلى خطوة عملية أو رسمية لمعالجة الموقف.",
            exampleArabic = "يجب على اللجنة اتخاذ إجراء فوري."
        ),
        IdiomKnowledge(
            phrase = "actions speak louder than words",
            englishMeaning = "what people actually do matters more than what they say",
            arabicMeaning = "الأَفْعَالُ أَبْلَغُ مِنَ الأَقْوَالِ",
            example = "Don't just promise to help—actions speak louder than words.",
            explanationArabic = "يؤكد أن السلوك العملي وما ينفذه المرء على أرض الواقع أصدق دلالة من الوعود وحدها.",
            exampleArabic = "لا تكتفِ بالوعد بالمساعدة، فالأفعال أبلغ من الأقوال."
        ),
        IdiomKnowledge(
            phrase = "out of action",
            englishMeaning = "not working, broken, or unable to participate due to injury",
            arabicMeaning = "خَارِجَ الخِدْمَةِ؛ مُعَطَّلٌ أَوْ غَيْرُ قَادِرٍ عَلَى العَمَلِ",
            example = "The main elevator has been out of action all morning.",
            explanationArabic = "يُقال عن الآلة المعطلة التي توقفت عن التشغيل أو الشخص المصاب العاجز مؤقتاً عن المشاركة.",
            exampleArabic = "المصعد الرئيسي متعطّل طوال الصباح."
        ),
        IdiomKnowledge(
            phrase = "put into action",
            englishMeaning = "to start using a plan, idea, or system in practice",
            arabicMeaning = "يَضَعُ مَوْضِعَ التَّنْفِيذِ",
            example = "It is time to put our strategy into action.",
            explanationArabic = "يعني البدء الفعلي بتطبيق خطة أو فكرة ونقلها من حيّز التصور إلى الواقع.",
            exampleArabic = "حان الوقت لوضع استراتيجيتنا موضع التنفيذ."
        ),
        IdiomKnowledge(
            phrase = "call it a day",
            englishMeaning = "to stop working for the rest of the day",
            arabicMeaning = "يُنْهِي العَمَلَ لِهَذَا اليَوْمِ؛ يَكْتَفِي بِمَا أَنْجَزَ",
            example = "We've finished the report, so let's call it a day.",
            explanationArabic = "يُستخدم عند التوقف عن مواصلة العمل والاكتفاء بما أُنجز حتى نهاية اليوم.",
            exampleArabic = "لقد أنهينا التقرير، فلنكتفِ بهذا القدر لليوم."
        ),
        IdiomKnowledge(
            phrase = "under the weather",
            englishMeaning = "feeling slightly sick, tired, or unwell",
            arabicMeaning = "يَشْعُرُ بِتَوَعُّكٍ خَفِيفٍ؛ مُتْعَبٌ قَلِيلاً",
            example = "I am feeling a bit under the weather today.",
            explanationArabic = "يُقال عندما يشعر الشخص بإعياء بسيط أو إرهاق خفيف دون مرض خطير.",
            exampleArabic = "أشعر بتوعّك خفيف اليوم."
        ),
        IdiomKnowledge(
            phrase = "piece of cake",
            englishMeaning = "something very easy and effortless to accomplish",
            arabicMeaning = "أَمْرٌ سَهْلٌ لِلْغَايَةِ؛ فِي مُنْتَهَى السُّهُولَةِ",
            example = "The final exam was a piece of cake for her.",
            explanationArabic = "يُستخدم لوصف مهمة أو اختبار يمكن إنجازه بسهولة تامة وبلا جهد كبير.",
            exampleArabic = "كان الامتحان النهائي سهلاً للغاية بالنسبة لها."
        ),
        IdiomKnowledge(
            phrase = "once in a blue moon",
            englishMeaning = "very rarely; on extremely uncommon occasions",
            arabicMeaning = "نَادِراً جِدّاً؛ فِي النَّادِرِ",
            example = "We only see our cousins once in a blue moon.",
            explanationArabic = "يدل على حدث يقع على فترات متباعدة جداً ونادراً ما يتكرر.",
            exampleArabic = "لا نرى أبناء عمومتنا إلا نادراً جداً."
        ),
        IdiomKnowledge(
            phrase = "cost an arm and a leg",
            englishMeaning = "to be extremely expensive or require a huge amount of money",
            arabicMeaning = "يُكَلِّفُ مَبْلَغاً بَاهِظاً جِدّاً",
            example = "Repairing the transmission cost an arm and a leg.",
            explanationArabic = "يُعبّر عن ارتفاع السعر أو التكلفة بشكل مبالغ فيه.",
            exampleArabic = "كلّف إصلاح ناقل الحركة مبلغاً باهظاً جداً."
        ),
        IdiomKnowledge(
            phrase = "break a leg",
            englishMeaning = "used to wish a performer good luck",
            arabicMeaning = "حَظّاً مُوَفَّقاً (تُقَالُ تَمَنِّياً لِلنَّجَاحِ)",
            example = "Break a leg on stage tonight!",
            explanationArabic = "عبارة مسرحية مألوفة يُقصد بها الدعاء بالتوفيق والنجاح قبل العرض لا المعنى الحرفي.",
            exampleArabic = "حظاً موفقاً على خشبة المسرح الليلة!"
        ),
        IdiomKnowledge(
            phrase = "see eye to eye",
            englishMeaning = "to agree fully with someone",
            arabicMeaning = "يَتَّفِقُ تَمَاماً فِي الرَّأْيِ",
            example = "They don't always see eye to eye on politics.",
            explanationArabic = "يعني تطابق وجهات النظر والاتفاق الكامل بين شخصين حيال مسألة معينة.",
            exampleArabic = "لا يتفقان دائماً في الرأي حول السياسة."
        ),
        IdiomKnowledge(
            phrase = "at the end of the day",
            englishMeaning = "ultimately; when everything is considered",
            arabicMeaning = "فِي نِهَايَةِ المَطَافِ؛ فِي الخُلَاصَةِ",
            example = "At the end of the day, quality matters most.",
            explanationArabic = "يُستعمل لتلخيص الخلاصة الحاسمة أو الأمر الجوهري بعد الموازنة بين جميع التفاصيل.",
            exampleArabic = "في نهاية المطاف، الجودة هي الأهم."
        ),
        IdiomKnowledge(
            phrase = "take for granted",
            englishMeaning = "to fail to appreciate someone or something properly",
            arabicMeaning = "يَعْتَبِرُ الشَّيْءَ مُسَلَّماً بِهِ دُونَ تَقْدِيرٍ",
            example = "We often take clean water for granted.",
            explanationArabic = "يصف الاعتياد على نعمة أو معروف ما إلى حدّ إغفال قيمته الحقيقية أو عدم شكر صاحبه.",
            exampleArabic = "كثيراً ما نعتبر المياه النظيفة أمراً مُسلّماً به."
        ),
        IdiomKnowledge(
            phrase = "bear in mind",
            englishMeaning = "to remember and consider a fact when deciding",
            arabicMeaning = "يَضَعُ فِي الحُسْبَانِ؛ يَتَذَكَّرُ",
            example = "Bear in mind that traffic is heavy at 5 PM.",
            explanationArabic = "يعني إبقاء معلومة أو حقيقة مهمة حاضرة في الذهن ومراعاتها عند اتخاذ قرار.",
            exampleArabic = "ضع في الحسبان أن الازدحام شديد عند الخامسة مساءً."
        ),
        IdiomKnowledge(
            phrase = "make up one's mind",
            englishMeaning = "to make a firm decision",
            arabicMeaning = "يَحْسِمُ أَمْرَهُ؛ يَتَّخِذُ قَرَاراً",
            example = "She finally made up her mind to study medicine.",
            explanationArabic = "يدل على إنهاء التردد وحسم الاختيار والوصول إلى قرار نهائي واضح.",
            exampleArabic = "حسمت أمرها أخيراً على دراسة الطب."
        ),
        IdiomKnowledge(
            phrase = "figure out",
            englishMeaning = "to understand, solve, or discover by thinking",
            arabicMeaning = "يَسْتَنْتِجُ؛ يَحُلُّ؛ يَفْهَمُ",
            example = "I can't figure out how this device works.",
            isPhrasalVerb = true,
            explanationArabic = "يعني التوصل إلى حل لغز أو فهم آلية عمل شيء بالتفكير والتأمل.",
            exampleArabic = "لا أستطيع فهم كيفية عمل هذا الجهاز."
        ),
        IdiomKnowledge(
            phrase = "carry out",
            englishMeaning = "to conduct, perform, or complete a task or plan",
            arabicMeaning = "يُنَفِّذُ؛ يُجْرِي",
            example = "Researchers carried out a detailed study.",
            isPhrasalVerb = true,
            explanationArabic = "يُستخدم بمعنى إنجاز مهمة أو إجراء دراسة أو تنفيذ خطة على نحو منظم.",
            exampleArabic = "أجرى الباحثون دراسة تفصيلية."
        ),
        IdiomKnowledge(
            phrase = "give up",
            englishMeaning = "to stop trying or quit a habit",
            arabicMeaning = "يَسْتَسْلِمُ؛ يُقْلِعُ عَنْ",
            example = "Never give up on your goals.",
            isPhrasalVerb = true,
            explanationArabic = "يشير إلى التوقف عن المحاولة أو التخلي عن هدف أو الإقلاع عن عادة معينة.",
            exampleArabic = "لا تتخلَّ أبداً عن أهدافك."
        ),
        IdiomKnowledge(
            phrase = "look forward to",
            englishMeaning = "to feel excited and pleased about something that will happen",
            arabicMeaning = "يَتَطَلَّعُ بِشَوْقٍ إِلَى",
            example = "I look forward to hearing from you.",
            isPhrasalVerb = true,
            explanationArabic = "يعبّر عن الترقّب الممزوج بالسرور والحماس لحدثٍ قادم أو لقاء منتظر.",
            exampleArabic = "أتطلع بشوق إلى سماع أخبارك."
        ),
        IdiomKnowledge(
            phrase = "break the ice",
            englishMeaning = "to say or do something to relieve awkwardness or tension and start conversation",
            arabicMeaning = "يَكْسِرُ الجَلِيدَ؛ يُزِيلُ الحَوَاجِزَ فِي بَدْءِ الحَدِيثِ",
            example = "He told a joke to break the ice at the meeting.",
            explanationArabic = "يعني تلطيف الأجواء المشحونة أو الرسمية في بداية لقاء ليشعر الحاضرون بالارتياح.",
            exampleArabic = "ألقى مزحة ليكسر الحاجز في بداية الاجتماع."
        ),
        IdiomKnowledge(
            phrase = "bite the bullet",
            englishMeaning = "to force yourself to accept or do something difficult or unpleasant",
            arabicMeaning = "يَتَجَرَّعُ الصَّعْبَ؛ يُوَاجِهُ الأَمْرَ الصَّعْبَ بِشَجَاعَةٍ",
            example = "We have to bite the bullet and pay for the repair.",
            explanationArabic = "يعني تحمّل مشقةٍ لا مفرّ منها ومواجهتها بعزمٍ وثبات رغم صعوبتها.",
            exampleArabic = "علينا أن نتحمل الصعب وندفع تكلفة الإصلاح."
        ),
        IdiomKnowledge(
            phrase = "hit the nail on the head",
            englishMeaning = "to describe exactly what is causing a situation or problem",
            arabicMeaning = "يُصِيبُ كَبِدَ الحَقِيقَةِ؛ يُصِيبُ المَعْنَى تَمَاماً",
            example = "You hit the nail on the head with that analysis.",
            explanationArabic = "يصف تشخيص جوهر المشكلة أو قول الصواب الدقيق الذي يلامس الحقيقة مباشرة.",
            exampleArabic = "لقد أصبت كبد الحقيقة بهذا التحليل."
        ),
        IdiomKnowledge(
            phrase = "burn the midnight oil",
            englishMeaning = "to work or study late into the night",
            arabicMeaning = "يَسْهَرُ حَتَّى وَقْتٍ مُتَأَخِّرٍ فِي العَمَلِ أَوِ الدِّرَاسَةِ",
            example = "Students often burn the midnight oil before final exams.",
            explanationArabic = "يشير إلى مواصلة السهر والاجتهاد في العمل أو التحصيل العلمي حتى ساعات متأخرة من الليل.",
            exampleArabic = "غالباً ما يسهر الطلاب حتى وقت متأخر قبل الامتحانات النهائية."
        ),
        IdiomKnowledge(
            phrase = "spill the beans",
            englishMeaning = "to reveal a secret or surprise intentionally or by accident",
            arabicMeaning = "يُفْشِي السِّرَّ؛ يَكْشِفُ المَسْتُورَ",
            example = "Don't spill the beans about the surprise party.",
            explanationArabic = "يُستخدم عند كشف سر أو خطة مخفية قبل موعدها سواء عن قصد أو عن غير قصد.",
            exampleArabic = "لا تفشِ السر بشأن حفلة المفاجأة."
        ),
        IdiomKnowledge(
            phrase = "on the same page",
            englishMeaning = "having the same understanding and agreement about how to proceed",
            arabicMeaning = "عَلَى وِفَاقٍ تَامٍّ؛ مُتَّفِقُونَ فِي الفَهْمِ وَالتَّوَجُّهِ",
            example = "Let's review the plan so everyone is on the same page.",
            explanationArabic = "يشير إلى اتفاق جميع أعضاء الفريق على الخطوات والأهداف نفسها قبل البدء.",
            exampleArabic = "لنراجع الخطة حتى يكون الجميع على توافق تام."
        ),
        IdiomKnowledge(
            phrase = "get out of hand",
            englishMeaning = "to become chaotic and impossible to control",
            arabicMeaning = "يَخْرُجُ عَنِ السَّيْطَرَةِ",
            example = "The argument quickly got out of hand.",
            explanationArabic = "يصف تحوّل موقف أو خلاف إلى حالة فوضوية يصعب احتواؤها.",
            exampleArabic = "خرج الجدال عن السيطرة سريعاً."
        ),
        IdiomKnowledge(
            phrase = "hit the town",
            englishMeaning = "to go out and enjoy oneself enthusiastically at restaurants, entertainment venues, or city nightlife",
            arabicMeaning = "يَخْرُجُ لِلتَّنَزُّهِ وَالِاسْتِمْتَاعِ فِي المَدِينَةِ",
            example = "Let's hit the town tonight to celebrate your new job.",
            explanationArabic = "يُقصد به الخروج مساءً إلى وسط المدينة أو مطاعمها وأماكن الترفيه للاحتفال أو قضاء وقت ممتع.",
            exampleArabic = "هيا نخرج للتنزّه والاحتفال في المدينة الليلة بوظيفتك الجديدة."
        ),
        IdiomKnowledge(
            phrase = "hit the road",
            englishMeaning = "to begin a journey or leave a place",
            arabicMeaning = "يَنطَلِقُ فِي رِحْلَةٍ؛ يَبْدَأُ السَّفَرَ",
            example = "We should hit the road early before traffic builds up.",
            explanationArabic = "يعني المغادرة والشروع في السفر أو القيادة نحو وجهة معينة.",
            exampleArabic = "يجدر بنا الانطلاق في الطريق مبكراً قبل اشتداد الزحام."
        ),
        IdiomKnowledge(
            phrase = "hit the sack",
            englishMeaning = "to go to bed in order to sleep",
            arabicMeaning = "يَذْهَبُ إِلَى النَّوْمِ؛ يَأْوِي إِلَى فِرَاشِهِ",
            example = "I'm exhausted after work, so I'm going to hit the sack.",
            explanationArabic = "يُقال عند الشعور بالإرهاق والرغبة في الذهاب مباشرة إلى السرير للنوم.",
            exampleArabic = "أنا منهك بعد العمل، لذا سأذهب إلى النوم."
        ),
        IdiomKnowledge(
            phrase = "hit the books",
            englishMeaning = "to study very hard and seriously",
            arabicMeaning = "يَنْكَبُّ عَلَى الدِّرَاسَةِ وَالمُذَاكَرَةِ بِجِدٍّ",
            example = "Finals start next week, so it's time to hit the books.",
            explanationArabic = "يعبّر عن التفرغ التام للمذاكرة والقراءة المركّزة قبل الاختبارات.",
            exampleArabic = "تبدأ الامتحانات الأسبوع المقبل، لذا حان وقت الانكباب على الدراسة."
        ),
        IdiomKnowledge(
            phrase = "out of the blue",
            englishMeaning = "completely unexpectedly and without warning",
            arabicMeaning = "فَجْأَةً دُونَ سَابِقِ إِنْذَارٍ",
            example = "An old college friend called me out of the blue.",
            explanationArabic = "يصف وقوع أمر أو تواصل شخص على نحو مباغت لم يسبقه تمهيد أو توقّع.",
            exampleArabic = "اتصل بي صديق قديم من الجامعة فجأة دون سابق إنذار."
        ),
        IdiomKnowledge(
            phrase = "in the same boat",
            englishMeaning = "in the same difficult or unpleasant situation as others",
            arabicMeaning = "فِي نَفْسِ الوَضْعِ أَوِ المَأْزِقِ",
            example = "Everyone on the team is in the same boat before the deadline.",
            explanationArabic = "يدل على تشارك مجموعة من الأشخاص في الموقف الصعب أو التحدي ذاته.",
            exampleArabic = "جميع أفراد الفريق في نفس الوضع الصعب قبل الموعد النهائي."
        ),
        IdiomKnowledge(
            phrase = "cut corners",
            englishMeaning = "to do something in the easiest, cheapest, or fastest way by sacrificing quality",
            arabicMeaning = "يَخْتَصِرُ الجُهْدَ وَالتَّكْلِفَةَ عَلَى حِسَابِ الجَوْدَةِ",
            example = "Never cut corners when it comes to safety.",
            explanationArabic = "يصف تقليص الخطوات أو المصاريف بطريقة تضر بجودة العمل أو سلامته.",
            exampleArabic = "لا تفرّط في الجودة أبداً عندما يتعلق الأمر بالسلامة."
        ),
        IdiomKnowledge(
            phrase = "eat like a horse",
            englishMeaning = "to habitually eat very large amounts of food",
            arabicMeaning = "يَأْكُلُ بِشَرَاهَةٍ؛ يَأْكُلُ كَمِّيَّةً كَبِيرَةً مِنَ الطَّعَامِ",
            example = "After a three-hour hike, he eats like a horse.",
            explanationArabic = "تشبيه شائع في الإنجليزية يُقال عمّن يأكل بشهية مفتوحة وكميات كبيرة جداً من الطعام.",
            exampleArabic = "بعد مشيٍ استمر ثلاث ساعات، يأكل بكمية كبيرة جداً."
        ),
        IdiomKnowledge(
            phrase = "eat one's words",
            englishMeaning = "to be forced to admit that something you confidently said earlier was completely wrong",
            arabicMeaning = "يَتَرَاجَعُ عَنْ كَلَامِهِ؛ يَعْتَرِفُ بِخَطَأِ تَوَقُّعِهِ",
            example = "He had to eat his words when the project succeeded.",
            explanationArabic = "يُقال عندما تثبت الوقائع خطأ شخص جزم بفشل أمرٍ ما فيضطر إلى التراجع والاعتراف بالخطأ.",
            exampleArabic = "اضطر للتراجع عن كلامه عندما نجح المشروع."
        ),
        IdiomKnowledge(
            phrase = "have your cake and eat it too",
            englishMeaning = "to want to enjoy two desirable but mutually incompatible advantages at the same time",
            arabicMeaning = "يُرِيدُ الجَمْعَ بَيْنَ نَقِيضَيْنِ؛ يُرِيدُ المَكْسَبَيْنِ مَعاً دُونَ تَنَازُلٍ",
            example = "You cannot spend every penny and have your cake and eat it too.",
            explanationArabic = "مثل شائع يعني الرغبة في الاحتفاظ بميزة والتمتع بنقيضها في الوقت نفسه رغم استحالة الجمع بينهما.",
            exampleArabic = "لا يمكنك إنفاق كل ما تملك والاحتفاظ بمدخراتك في الوقت نفسه."
        ),
        IdiomKnowledge(
            phrase = "appetite comes with eating",
            englishMeaning = "the more one experiences or achieves something, the more one wants of it",
            arabicMeaning = "الشَّهِيَّةُ تَأْتِي مَعَ الأَكْلِ؛ كُلَّمَا نَالَ الإِنْسَانُ شَيْئاً طَلَبَ المَزِيدَ",
            example = "True to the proverb that appetite comes with eating, they planned a second trip.",
            explanationArabic = "مثل يدل على أن الانخراط في شيء أو تذوّق ثماره الأولى يفتح الرغبة في المزيد منه.",
            exampleArabic = "وكما يقول المثل إن الشهية تأتي مع الأكل، خططوا لرحلة ثانية."
        ),
        IdiomKnowledge(
            phrase = "big fish eat little fish",
            englishMeaning = "powerful organizations or people dominate and absorb weaker ones",
            arabicMeaning = "القَوِيُّ يَأْكُلُ الضَّعِيفَ؛ الكِبَارُ يَسْتَحْوِذُونَ عَلَى الصِّغَارِ",
            example = "In an unregulated market, big fish eat little fish.",
            explanationArabic = "يصف بيئة المنافسة القاسية التي تهيمن فيها الكيانات الكبرى على الصغيرة وتبتلعها.",
            exampleArabic = "في سوق بلا ضوابط، يبتلع الكبار الصغار."
        ),
        IdiomKnowledge(
            phrase = "let the cat out of the bag",
            englishMeaning = "to accidentally or carelessly reveal a secret",
            arabicMeaning = "يَفْضَحُ السِّرَّ دُونَ قَصْدٍ؛ يُفْلِتُ مِنْهُ السِّرُّ",
            example = "Sam let the cat out of the bag about our travel plans.",
            explanationArabic = "يُستخدم عندما يبوح أحدهم عن غير عمد بأمر كان يُفترض أن يبقى سرياً.",
            exampleArabic = "كشف سام خطط سفرنا عن طريق الخطأ."
        ),
        IdiomKnowledge(
            phrase = "the ball is in your court",
            englishMeaning = "it is now your turn and responsibility to make a decision or take the next step",
            arabicMeaning = "الكُرَةُ فِي مَلْعَبِكَ؛ القَرَارُ وَالمُبَادَرَةُ الآنَ عِنْدَكَ",
            example = "We sent the revised offer, so the ball is in your court.",
            explanationArabic = "تعبير مأخوذ من رياضة التنس يعني أن الطرف الآخر أدّى دوره وأصبح القرار أو التصرف بيدك أنت الآن.",
            exampleArabic = "لقد أرسلنا العرض المعدّل، فالقرار الآن بيدك."
        )
    )

    private val CURATED_AR_IDIOMS: List<IdiomKnowledge> = listOf(
        IdiomKnowledge(
            phrase = "على قدم وساق",
            englishMeaning = "in full swing; actively underway",
            arabicMeaning = "تَجْرِي بِجِدٍّ وَنَشَاطٍ مُتَوَاصِلٍ",
            example = "التحضيرات للمؤتمر تجري على قدم وساق.",
            explanationArabic = "يشير إلى سير العمل بنشاطٍ متواصل واستعدادٍ كامل على أعلى وتيرة."
        ),
        IdiomKnowledge(
            phrase = "في نهاية المطاف",
            englishMeaning = "in the long run; ultimately",
            arabicMeaning = "أَخِيراً؛ بَعْدَ كُلِّ شَيْءٍ",
            example = "في نهاية المطاف، الحقيقة ستظهر.",
            explanationArabic = "يُستخدم لتلخيص النتيجة التي تؤول إليها الأمور بعد مرور الوقت وظهور المعطيات."
        ),
        IdiomKnowledge(
            phrase = "بين عشية وضحاها",
            englishMeaning = "overnight; very suddenly",
            arabicMeaning = "فِي وَقْتٍ قَصِيرٍ جِدّاً؛ فَجْأَةً",
            example = "لا يتحقق النجاح بين عشية وضحاها.",
            explanationArabic = "يدل على التحول السريع المفاجئ الذي يحدث في زمن وجيز بين المساء والصباح."
        ),
        IdiomKnowledge(
            phrase = "ضرب عصفورين بحجر واحد",
            englishMeaning = "to kill two birds with one stone",
            arabicMeaning = "حَقَّقَ هَدَفَيْنِ بِعَمَلٍ وَاحِدٍ",
            example = "بالتعلم أثناء السفر، ضرب عصفورين بحجر واحد.",
            explanationArabic = "يعبّر عن بلوغ غايتين مفيدتين في آنٍ واحد من خلال خطوة أو جهد واحد."
        ),
        IdiomKnowledge(
            phrase = "أخذ بعين الاعتبار",
            englishMeaning = "to take into consideration; bear in mind",
            arabicMeaning = "رَاعَى؛ حَسَبَ حِسَابَ",
            example = "يجب أخذ الظروف المحيطة بعين الاعتبار.",
            explanationArabic = "يعني مراعاة عاملٍ مؤثرٍ وإدخاله في التقدير عند الحكم أو التخطيط."
        ),
        IdiomKnowledge(
            phrase = "في متناول اليد",
            englishMeaning = "within reach; accessible and available",
            arabicMeaning = "قَرِيبٌ وَسَهْلُ المَنَالِ",
            example = "أصبحت المعلومات اليوم في متناول اليد.",
            explanationArabic = "يصف الشيء القريب الميسور الذي يسهل الحصول عليه أو الوصول إليه دون عناء."
        ),
        IdiomKnowledge(
            phrase = "يدير شركة",
            englishMeaning = "to manage or run a company",
            arabicMeaning = "يَتَوَلَّى إِدَارَةَ شَرِكَةٍ وَتَسْيِيرَ أَعْمَالِهَا",
            example = "هذا الرجل يدير شركة بنجاح.",
            explanationArabic = "يُقصد به الإشراف على أعمال مؤسسة وتنظيم شؤونها المالية والإدارية."
        ),
        IdiomKnowledge(
            phrase = "على أحر من الجمر",
            englishMeaning = "on tenterhooks; eagerly and anxiously waiting",
            arabicMeaning = "فِي غَايَةِ الشَّوْقِ وَالتَّرَقُّبِ وَالقَلَقِ",
            example = "ننتظر نتائج الاختبار على أحر من الجمر.",
            explanationArabic = "يصف لهفة الانتظار والقلق المتوتر ترقّباً لخبر مهم أو نتيجة حاسمة."
        ),
        IdiomKnowledge(
            phrase = "في غمضة عين",
            englishMeaning = "in the blink of an eye; instantaneously",
            arabicMeaning = "بِسُرْعَةٍ فَائِقَةٍ؛ فِي لَحْظَةٍ خَاطِفَةٍ",
            example = "تغيّرت الأحوال في غمضة عين.",
            explanationArabic = "يشير إلى حدوث أمرٍ في لحظةٍ خاطفة أسرع من طرفة العين."
        ),
        IdiomKnowledge(
            phrase = "لا يمت بصلة",
            englishMeaning = "to have nothing to do with; completely unrelated",
            arabicMeaning = "لَا عَلَاقَةَ لَهُ بِالأَمْرِ إِطْلَاقاً",
            example = "هذا الادعاء لا يمت بصلة إلى الحقيقة.",
            explanationArabic = "يُستعمل لنفي أي رابط أو علاقة منطقية أو واقعية بين أمرين."
        ),
        IdiomKnowledge(
            phrase = "يصب الزيت على النار",
            englishMeaning = "to add fuel to the fire; worsen a conflict",
            arabicMeaning = "يُزِيدُ الأَزْمَةَ اشْتِعَالاً وَتَفَاقُماً",
            example = "تصريحاته لم تهدّئ الموقف بل صبّت الزيت على النار.",
            explanationArabic = "يصف تصرفاً أو قولاً يؤجّج الخلاف القائم ويزيد حدة التوتر بدلاً من تهدئته."
        ),
        IdiomKnowledge(
            phrase = "من باب أولى",
            englishMeaning = "all the more so; even more importantly",
            arabicMeaning = "بِطَرِيقَةِ الأَحْرَى وَالأَجْدَرِ",
            example = "إذا احترمت القوانين الصغيرة فمن باب أولى احترام الكبرى.",
            explanationArabic = "يدل على أن ما ثبت للأدنى أو الأقل يكون وجوبه للأعلى أو الأهم أشدّ وأحق."
        )
    )

    private val EN_FULL_IDIOM_OVERRIDES: Map<String, String> = mapOf(
        "actions speak louder than words" to "الأفعال أبلغ من الأقوال.",
        "in the long run" to "على المدى الطويل",
        "spring into action" to "ينطلق للعمل فوراً",
        "out of action" to "خارج الخدمة",
        "break the ice" to "يكسر الحاجز ويمهّد للحديث",
        "bite the bullet" to "يتجرّع الصعب بشجاعة",
        "hit the nail on the head" to "أصاب كبد الحقيقة",
        "hit the town" to "يَخْرُجُ لِلتَّنَزُّهِ وَالِاسْتِمْتَاعِ فِي المَدِينَةِ",
        "hit the road" to "ينطلق في رحلة",
        "hit the sack" to "يذهب إلى النوم",
        "hit the books" to "ينكبّ على الدراسة",
        "spill the beans" to "يفشي السر",
        "burn the midnight oil" to "يسهر في العمل أو الدراسة"
    )

    private val AR_FULL_IDIOM_OVERRIDES: Map<String, String> = mapOf(
        "الافعال ابلغ من الاقوال" to "Actions speak louder than words.",
        "ضرب عصفورين بحجر واحد" to "Kill two birds with one stone.",
        "على قدم وساق" to "In full swing.",
        "بين عشية وضحاها" to "Overnight.",
        "في نهاية المطاف" to "In the long run.",
        "على احر من الجمر" to "Waiting eagerly on tenterhooks.",
        "في غمضة عين" to "In the blink of an eye.",
        "لا يمت بصلة" to "Has nothing to do with it."
    ).mapKeys { ArabicTextUtils.normalizeArabicForMatching(it.key) }

    // Bilingual proper/first-names table so ML Kit never translates person names literally
    // (e.g. "بيتي بيتر" -> "Betty Peter", not "My house Peter"; "بوتر" -> "Botter", not "potter").
    val COMMON_FIRST_NAMES_AR_TO_EN: Map<String, String> = mapOf(
        "بيتر" to "Peter",
        "بوتر" to "Botter",
        "بيتى" to "Betty",
        "بيتي" to "Betty",
        "أحمد" to "Ahmed",
        "احمد" to "Ahmed",
        "محمد" to "Mohammed",
        "علي" to "Ali",
        "عمر" to "Omar",
        "يوسف" to "Youssef",
        "خالد" to "Khaled",
        "كريم" to "Karim",
        "حسن" to "Hassan",
        "إبراهيم" to "Ibrahim",
        "ابراهيم" to "Ibrahim",
        "آدم" to "Adam",
        "ادم" to "Adam",
        "سارة" to "Sarah",
        "ساره" to "Sarah",
        "فاطمة" to "Fatima",
        "فاطمه" to "Fatima",
        "مريم" to "Mariam",
        "ليلى" to "Layla",
        "ليلي" to "Layla",
        "جون" to "John",
        "ماري" to "Mary",
        "ديفيد" to "David",
        "مايكل" to "Michael",
        "إيما" to "Emma",
        "ايما" to "Emma",
        "روبرت" to "Robert",
        "ويليام" to "William",
        "أليس" to "Alice",
        "اليس" to "Alice",
        "أوليفر" to "Oliver",
        "اوليفر" to "Oliver",
        "صوفيا" to "Sophia"
    )

    val COMMON_FIRST_NAMES_EN_TO_AR: Map<String, String> = mapOf(
        "betty" to "بيتي",
        "peter" to "بيتر",
        "botter" to "بوتر",
        "ahmed" to "أحمد",
        "mohammed" to "محمد",
        "ali" to "علي",
        "omar" to "عمر",
        "youssef" to "يوسف",
        "khaled" to "خالد",
        "karim" to "كريم",
        "hassan" to "حسن",
        "ibrahim" to "إبراهيم",
        "adam" to "آدم",
        "sarah" to "سارة",
        "fatima" to "فاطمة",
        "mariam" to "مريم",
        "layla" to "ليلى",
        "john" to "جون",
        "mary" to "ماري",
        "david" to "ديفيد",
        "michael" to "مايكل",
        "emma" to "إيما",
        "robert" to "روبرت",
        "william" to "ويليام",
        "alice" to "أليس",
        "oliver" to "أوليفر",
        "sophia" to "صوفيا"
    )

    private val AR_TASTE_CULINARY_CONTEXT = setOf(
        "زبده", "زبد", "طعم", "مذاق", "حليب", "لبن", "قهوه", "شاي", "دواء", "عصير",
        "مر", "مراره", "مرير", "شوكولاته", "ليمون", "حلو", "سكر", "ملح", "طعام", "اكل", "عجين", "خليط"
    )
    private val AR_FREQUENCY_CONTEXT = setOf(
        "واحده", "اخري", "ثانيه", "اولي", "مرات", "كم", "كل", "هذه", "تلك"
    )
    private val AR_HOUSE_POSSESSIVE_CONTEXT = setOf(
        "في", "الي", "من", "امام", "خلف", "داخل", "خارج", "غرفه", "باب", "شارع", "منزل", "كبير", "صغير", "جديد", "قديم"
    )

    private val MANAGEMENT_OBJECTS =
        "company|companies|business|businesses|firm|firms|corporation|enterprise|startup|factory|factories|organization|organisation|department|school|shop|store|hotel|restaurant|clinic|hospital|team|project|projects|campaign|operation|operations|agency|office|plant|bank|branch"
    private val COMPUTING_OBJECTS =
        "program|programs|software|app|apps|application|script|scripts|code|command|test|tests|simulation|scan|query|server|system|systems|tool|engine|model|process"
    private val ELECTION_TARGETS =
        "president|office|mayor|governor|parliament|congress|senate|council|election|re-election|reelection|chair|seat"
    private val FLUID_SUBJECTS =
        "water|river|stream|tap|faucet|tears|tear|nose|blood|paint|ink|sweat|liquid"
    private val EXHAUSTION_OBJECTS =
        "time|money|cash|fuel|gas|petrol|water|food|milk|sugar|battery|power|patience|luck|ideas|options|space|stock|supplies"

    private val EN_CONTEXT_RULES: List<EnContextRewriteRule> = listOf(
        // "run/runs/running/ran + management object" -> manage/manages/managing/managed
        EnContextRewriteRule(
            regex = Regex(
                "\\b(run|runs|running|ran)\\s+((?:a|an|the|this|that|my|your|his|her|our|their|several|many|multiple|large|small|successful|own)\\s+)*(?:$MANAGEMENT_OBJECTS)\\b",
                RegexOption.IGNORE_CASE
            ),
            replacementBuilder = { match ->
                val verb = match.groupValues[1]
                val middle = match.value.substring(verb.length)
                mapVerbPreservingTense(verb, base = "manage", third = "manages", ing = "managing", past = "managed") + middle
            },
            literalArBugRegex = Regex("(?<=^|\\s)(يجري|تجري|يركض|تركض|أجري|جرى|ركض)(\\s+(?:هذا|هذه|شركة|شركات|عمل|مؤسسة|مشروع|مصنع))"),
            fixedArabicVerb = "يدير"
        ),
        // "run/runs/running/ran + software/program/test" -> execute/launch/operate
        EnContextRewriteRule(
            regex = Regex(
                "\\b(run|runs|running|ran)\\s+((?:a|an|the|this|that|my|your|his|her|our|their|new|latest)\\s+)*(?:$COMPUTING_OBJECTS)\\b",
                RegexOption.IGNORE_CASE
            ),
            replacementBuilder = { match ->
                val verb = match.groupValues[1]
                val middle = match.value.substring(verb.length)
                mapVerbPreservingTense(verb, base = "execute", third = "executes", ing = "executing", past = "executed") + middle
            }
        ),
        // "run/runs/running/ran + for + office/president/..." -> campaign for
        EnContextRewriteRule(
            regex = Regex(
                "\\b(run|runs|running|ran)\\s+for\\s+(?:the\\s+)?(?:$ELECTION_TARGETS)\\b",
                RegexOption.IGNORE_CASE
            ),
            replacementBuilder = { match ->
                val verb = match.groupValues[1]
                val rest = match.value.substring(verb.length)
                mapVerbPreservingTense(verb, base = "campaign", third = "campaigns", ing = "campaigning", past = "campaigned") + rest
            }
        ),
        // "run/runs/running/ran + out of + ..." -> deplete / run short of
        EnContextRewriteRule(
            regex = Regex(
                "\\b(run|runs|running|ran)\\s+out\\s+of\\s+(?:$EXHAUSTION_OBJECTS)\\b",
                RegexOption.IGNORE_CASE
            ),
            replacementBuilder = { match ->
                val verb = match.groupValues[1]
                val rest = match.value.substring(verb.length + " out of".length)
                mapVerbPreservingTense(verb, base = "lack", third = "lacks", ing = "lacking", past = "lacked") + " enough" + rest
            }
        ),
        // Fluid subject + "is/are/was/were running" -> flowing
        EnContextRewriteRule(
            regex = Regex(
                "\\b($FLUID_SUBJECTS)\\s+(is|are|was|were|keeps?|kept)\\s+running\\b",
                RegexOption.IGNORE_CASE
            ),
            replacementBuilder = { match ->
                "${match.groupValues[1]} ${match.groupValues[2]} flowing"
            }
        ),
        // Idioms inside longer English sentences
        EnContextRewriteRule(
            regex = Regex("\\bspring\\s+into\\s+action\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "immediately start taking action" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bsprang\\s+into\\s+action\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "immediately started taking action" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bout\\s+of\\s+action\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "out of service and not working" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bin\\s+the\\s+long\\s+run\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "over the long term" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bon\\s+the\\s+run\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "fleeing from the authorities" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bunder\\s+the\\s+weather\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "feeling slightly unwell" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bpiece\\s+of\\s+cake\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "very easy task" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bonce\\s+in\\s+a\\s+blue\\s+moon\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "very rarely" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bcost\\s+an\\s+arm\\s+and\\s+a\\s+leg\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "cost a huge amount of money" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bsee\\s+eye\\s+to\\s+eye\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "completely agree" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bat\\s+the\\s+end\\s+of\\s+the\\s+day\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "ultimately" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bbear\\s+in\\s+mind\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "remember and consider" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bbreak(?:s|ing)?\\s+the\\s+ice\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "ease tension and start friendly conversation" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bbroke\\s+the\\s+ice\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "eased tension and started friendly conversation" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bbite\\s+the\\s+bullet\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "accept and endure a difficult situation" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bhit\\s+the\\s+nail\\s+on\\s+the\\s+head\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "state the exact truth about the issue" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bburn(?:s|ing|ed|t)?\\s+the\\s+midnight\\s+oil\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "work late into the night" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bspill(?:s|ing|ed|t)?\\s+the\\s+beans\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "reveal the secret" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bon\\s+the\\s+same\\s+page\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "in full agreement and understanding" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bget(?:s|ting)?\\s+out\\s+of\\s+hand\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "become out of control" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bgot\\s+out\\s+of\\s+hand\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "became out of control" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\brun(?:s|ning)?\\s+out\\s+of\\s+steam\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "lose momentum and energy" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bran\\s+out\\s+of\\s+steam\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "lost momentum and energy" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\brun(?:s|ning)?\\s+wild\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "go completely out of restraint" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bran\\s+wild\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "went completely out of restraint" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bhit(?:s|ting)?\\s+the\\s+town\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "go out to enjoy the nightlife and entertainment in the city" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bhit(?:s|ting)?\\s+the\\s+road\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "begin the journey" }
        ),
        EnContextRewriteRule(
            regex = Regex("\\bhit(?:s|ting)?\\s+the\\s+sack\\b", RegexOption.IGNORE_CASE),
            replacementBuilder = { "go to bed to sleep" }
        )
    )

    private val AR_CONTEXT_RULES: List<ArContextRewriteRule> = listOf(
        ArContextRewriteRule(
            regex = Regex("على\\s+قدم\\s+وساق"),
            englishEquivalent = "in full swing"
        ),
        ArContextRewriteRule(
            regex = Regex("بين\\s+عشية\\s+وضحاها"),
            englishEquivalent = "overnight"
        ),
        ArContextRewriteRule(
            regex = Regex("في\\s+نهاية\\s+المطاف"),
            englishEquivalent = "in the long run"
        ),
        ArContextRewriteRule(
            regex = Regex("أخذ\\s+بعين\\s+الاعتبار|يأخذ\\s+بعين\\s+الاعتبار"),
            englishEquivalent = "take into consideration"
        ),
        ArContextRewriteRule(
            regex = Regex("في\\s+متناول\\s+اليد"),
            englishEquivalent = "within reach"
        ),
        ArContextRewriteRule(
            regex = Regex("ضرب\\s+عصفورين\\s+بحجر\\s+واحد"),
            englishEquivalent = "killed two birds with one stone"
        ),
        ArContextRewriteRule(
            regex = Regex("على\\s+أحر\\s+من\\s+الجمر"),
            englishEquivalent = "on tenterhooks with eager anticipation"
        ),
        ArContextRewriteRule(
            regex = Regex("في\\s+غمضة\\s+عين"),
            englishEquivalent = "in the blink of an eye"
        ),
        ArContextRewriteRule(
            regex = Regex("لا\\s+يمت\\s+بصلة"),
            englishEquivalent = "is completely unrelated"
        ),
        ArContextRewriteRule(
            regex = Regex("يصب\\s+الزيت\\s+على\\s+النار"),
            englishEquivalent = "adds fuel to the fire"
        ),
        ArContextRewriteRule(
            regex = Regex("من\\s+باب\\s+أولى"),
            englishEquivalent = "all the more reason"
        )
    )

    /**
     * Checks if the entire short input matches a curated idiom/proverb directly.
     * Used before invoking ML Kit on standalone proverbs or idioms.
     */
    fun findDirectContextualOverride(text: String, sourceCode: String, targetCode: String): String? {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return null
        if (sourceCode == "en" && targetCode == "ar") {
            val normalized = cleaned.lowercase(Locale.US).replace(Regex("\\s+"), " ").trimEnd('.', '!', '?')
            EN_FULL_IDIOM_OVERRIDES[normalized]?.let { return it }
            if (normalized.contains("betty botter bought some butter") && normalized.contains("bitter")) {
                return if (normalized.contains("batter")) {
                    "اشترت بيتي بوتر بعض الزبدة، لكنها قالت إن الزبدة مُرّة؛ ولو وضعتها في العجين لجعله مُرّاً."
                } else {
                    "اشترت بيتي بوتر بعض الزبدة، لكنها قالت إن الزبدة مُرّة."
                }
            }
            if (normalized.contains("betty peter bought some butter") && normalized.contains("bitter")) {
                return "اشترى بيتي بيتر بعض الزبدة، لكن الزبدة كانت مُرّة."
            }
            return null
        }
        if (sourceCode == "ar" && targetCode == "en") {
            val normalized = ArabicTextUtils.normalizeArabicForMatching(cleaned).trimEnd('.', '!', '؟')
            AR_FULL_IDIOM_OVERRIDES[normalized]?.let { return it }
            if (normalized == "بيتي بيتر اشتري بعض الزبده لكن الزبده كانت مره") {
                return "Betty Peter bought some butter, but the butter was bitter."
            }
            if (normalized == "بيتي بوتر اشترت بعض الزبده لكن الزبده كانت مره") {
                return "Betty Botter bought some butter, but the butter was bitter."
            }
            return null
        }
        return null
    }

    /**
     * Checks whether the polysemous Arabic word "مرة" should be resolved as "bitter" (taste adjective)
     * rather than "once" (frequency adverb) given the sentence tokens.
     */
    fun isArabicMurrahBitterContext(sentence: String): Boolean {
        val normTokens = ArabicTextUtils.extractWordTokens(sentence)
            .map { ArabicTextUtils.normalizeArabicForMatching(it) }
            .toSet()
        if ("مره" !in normTokens && "مره".dropLast(1) + "ة" !in normTokens && !sentence.contains("مرة") && !sentence.contains("مرّة")) {
            return false
        }
        val stripped = ArabicTextUtils.stripArabicDiacriticsKeepHamza(sentence)
        val hasDamma = sentence.contains("مُرَّة") || sentence.contains("مُرّة")
        if (hasDamma) return true
        val tasteScore = normTokens.count { it in AR_TASTE_CULINARY_CONTEXT } * 2 +
            if (Regex("(?:كانت|كان|أصبحت|صارت|إنها|طعمها|مذاقها)\\s+(?:[\\u0621-\\u064A]+\\s+){0,2}(?:مُرَّة|مرّة|مرة)").containsMatchIn(stripped)) 2 else 0
        val freqScore = normTokens.count { it in AR_FREQUENCY_CONTEXT } * 2
        return tasteScore > freqScore
    }

    /**
     * Checks whether "بيتي" is used as the proper first name "Betty" rather than "my house".
     */
    fun isArabicBettyPersonContext(sentence: String): Boolean {
        val rawTokens = ArabicTextUtils.extractWordTokens(sentence)
        val normTokens = rawTokens.map { ArabicTextUtils.normalizeArabicForMatching(it) }
        val idx = normTokens.indexOf("بيتي")
        if (idx < 0) return false
        val next = normTokens.getOrNull(idx + 1).orEmpty()
        val prev = normTokens.getOrNull(idx - 1).orEmpty()
        if (next in setOf("بيتر", "بوتر", "اشتري", "اشترت", "قال", "قالت", "تقول", "يقول", "ذهب", "ذهبت")) {
            return true
        }
        if (prev in setOf("قالت", "قال", "اخبرت", "اسمها", "اسمه")) {
            return true
        }
        val hasHouseCue = prev in AR_HOUSE_POSSESSIVE_CONTEXT || next in AR_HOUSE_POSSESSIVE_CONTEXT
        return !hasHouseCue && (next in COMMON_FIRST_NAMES_AR_TO_EN.keys || normTokens.size >= 3 && idx == 0)
    }

    /**
     * Rewrites ambiguous polysemous English collocations and idioms into semantically
     * explicit English phrasing before ML Kit inference while preserving grammar & tense.
     */
    fun prepareEnglishForTranslation(text: String): String {
        val trimmed = text.trim()
        // Never alter dictionary definition prompts ("word: definition") or single words
        if (trimmed.isEmpty() || !trimmed.contains(' ') || trimmed.contains(':')) return text
        var current = trimmed
        for (rule in EN_CONTEXT_RULES) {
            if (rule.regex.containsMatchIn(current)) {
                current = rule.regex.replace(current) { match -> rule.replacementBuilder(match) }
            }
        }
        return current
    }

    /**
     * Rewrites Arabic idiomatic expressions, person names (in name context), and taste vs frequency
     * senses (e.g. "كانت مرة" -> "was bitter") into clear hints before ML Kit AR->EN translation.
     */
    fun prepareArabicForTranslation(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !trimmed.contains(' ')) return text
        var strippedWorking = ArabicTextUtils.stripArabicDiacriticsKeepHamza(trimmed)

        if (isArabicBettyPersonContext(trimmed)) {
            strippedWorking = strippedWorking.replace(Regex("(?<=^|\\s)بيتي(?=\\s|$)"), "Betty")
        }
        strippedWorking = strippedWorking
            .replace(Regex("(?<=^|\\s)بيتر(?=\\s|$)"), "Peter")
            .replace(Regex("(?<=^|\\s)بوتر(?=\\s|$)"), "Botter")

        if (isArabicMurrahBitterContext(trimmed)) {
            strippedWorking = strippedWorking
                .replace(Regex("كانت\\s+(?:مرّة|مرة)"), "was bitter")
                .replace(Regex("كان\\s+(?:مرّة|مرة)"), "was bitter")
                .replace(Regex("(?<=^|\\s)(?:مرّة|مرة)(?=\\s|[.،!؟]|$)"), "bitter")
        }

        for (rule in AR_CONTEXT_RULES) {
            if (rule.regex.containsMatchIn(strippedWorking)) {
                strippedWorking = rule.regex.replace(strippedWorking, rule.englishEquivalent)
            }
        }
        return strippedWorking
    }

    /**
     * Post-processes ML Kit Arabic output to fix known literal mistranslations of polysemous
     * verbs/collocations and person names.
     */
    fun refineArabicTranslation(sourceEnglish: String, rawArabic: String): String {
        val ar = rawArabic.trim()
        if (ar.isEmpty()) return ar
        val enLower = sourceEnglish.lowercase(Locale.US)

        var refined = ar
        if (enLower.contains("betty") && enLower.contains("botter")) {
            refined = refined
                .replace(Regex("\\bبيتي\\s+الخزاف\\b"), "بيتي بوتر")
                .replace(Regex("\\bبوتر\\b"), "بوتر")
        }
        if (enLower.contains("bitter") && (enLower.contains("butter") || enLower.contains("batter"))) {
            refined = refined
                .replace("كانت مرة واحدة", "كانت مُرّة")
                .replace("كانت ذات مرة", "كانت مُرّة")
        }

        val hasCompanyObj = Regex("\\b(?:$MANAGEMENT_OBJECTS)\\b", RegexOption.IGNORE_CASE).containsMatchIn(enLower)
        if (hasCompanyObj) {
            refined = refined
                .replace(Regex("(?<=^|\\s)يركض\\s+(?=شركة|مؤسسة|عملاً|عمل|مشروعاً|مشروع|فريقاً|مصنعاً)"), "يدير ")
                .replace(Regex("(?<=^|\\s)يجري\\s+(?=شركة|مؤسسة|عملاً|عمل|مشروعاً|مشروع|فريقاً|مصنعاً)"), "يدير ")
                .replace(Regex("(?<=^|\\s)تركض\\s+(?=شركة|مؤسسة|عملاً|عمل|مشروعاً|مشروع|فريقاً|مصنعاً)"), "تدير ")
                .replace(Regex("(?<=^|\\s)تجري\\s+(?=شركة|مؤسسة|عملاً|عمل|مشروعاً|مشروع|فريقاً|مصنعاً)"), "تدير ")
                .replace(Regex("(?<=^|\\s)ركض\\s+(?=شركة|مؤسسة|عملاً|عمل|مشروعاً|مشروع|فريقاً|مصنعاً)"), "أدار ")
                .replace(Regex("(?<=^|\\s)جرى\\s+(?=شركة|مؤسسة|عملاً|عمل|مشروعاً|مشروع|فريقاً|مصنعاً)"), "أدار ")
                .replace(Regex("^يجري(\\s+\\S+\\s+\\S+\\s+(?:شركة|مؤسسة|مصنع|مشروع))"), "يدير$1")
                .replace(Regex("^يركض(\\s+\\S+\\s+\\S+\\s+(?:شركة|مؤسسة|مصنع|مشروع))"), "يدير$1")
        }

        return refined.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Post-processes ML Kit English output for naturalness and proper-name / contextual sense fixes.
     */
    fun refineEnglishTranslation(sourceArabic: String, rawEnglish: String): String {
        val en = rawEnglish.trim()
        if (en.isEmpty()) return en
        val arNorm = ArabicTextUtils.normalizeArabicForMatching(sourceArabic)
        var refined = en
        if (isArabicBettyPersonContext(sourceArabic)) {
            refined = refined
                .replace(Regex("\\bmy house\\b", RegexOption.IGNORE_CASE), "Betty")
                .replace(Regex("\\bPetit\\b", RegexOption.IGNORE_CASE), "Betty")
                .replace(Regex("\\bPetite\\b", RegexOption.IGNORE_CASE), "Betty")
                .replace(Regex("\\bPatti\\b", RegexOption.IGNORE_CASE), "Betty")
        }
        if (isArabicMurrahBitterContext(sourceArabic)) {
            refined = refined
                .replace(Regex("\\b(?:was|were|is)\\s+once\\b", RegexOption.IGNORE_CASE)) { m ->
                    m.value.substringBeforeLast(" ").trim() + " bitter"
                }
                .replace(Regex("\\bonce\\b$", RegexOption.IGNORE_CASE), "bitter")
        }
        if (arNorm.contains("يدير شرك") || arNorm.contains("تدير شرك")) {
            refined = refined.replace(Regex("\\brunning a company\\b", RegexOption.IGNORE_CASE), "running a company")
        }
        return refined.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Simple Lesk overlap scorer: measures context match between a dictionary sense definition
     * and surrounding words in the sentence (returns higher score for better contextual fit).
     */
    fun scoreSenseInContext(definitionText: String, contextTokens: Set<String>): Int {
        if (definitionText.isBlank() || contextTokens.isEmpty()) return 0
        val defWords = definitionText.lowercase(Locale.US)
            .split(Regex("[^a-z\\u0621-\\u064a]+"))
            .filter { it.length >= 3 }
            .toSet()
        return defWords.count { it in contextTokens }
    }

    /**
     * Builds context-aware word breakdown chips for sentences in BOTH directions (EN<->AR),
     * resolving proper names and contextual senses ("مرة" -> "bitter" instead of "once").
     */
    fun analyzeSentenceWordsInContext(
        sentence: String,
        isArabic: Boolean,
        chipMeanings: Map<String, String>
    ): List<ContextualWordChip> {
        val tokens = ArabicTextUtils.extractWordTokens(sentence)
        if (tokens.isEmpty()) return emptyList()
        val bettyCtx = isArabic && isArabicBettyPersonContext(sentence)
        val bitterCtx = isArabic && isArabicMurrahBitterContext(sentence)
        val arNormFull = if (isArabic) ArabicTextUtils.normalizeArabicForMatching(sentence) else ""
        val enLowerFull = if (!isArabic) sentence.lowercase(Locale.US) else ""

        return tokens.map { token ->
            val clean = token.trim()
            val keyLower = clean.lowercase(Locale.US)
            if (isArabic) {
                val stripped = ArabicTextUtils.stripArabicDiacriticsKeepHamza(clean)
                val norm = ArabicTextUtils.normalizeArabicForMatching(clean)
                val (contextualMeaning, hint) = when {
                    norm == "بيتي" && bettyCtx -> "Betty" to "Betty"
                    stripped in COMMON_FIRST_NAMES_AR_TO_EN ->
                        (COMMON_FIRST_NAMES_AR_TO_EN[stripped] ?: "") to COMMON_FIRST_NAMES_AR_TO_EN[stripped]
                    norm == "مره" && bitterCtx -> "bitter" to "bitter"
                    norm == "مره" && !bitterCtx -> "once؛ time" to "once"
                    norm == "الزبده" || norm == "زبده" -> "butter" to "butter"
                    norm == "اشتري" && (arNormFull.contains("زبده") || bettyCtx) -> "bought" to "buy"
                    norm == "اشترت" -> "bought" to "buy"
                    norm == "بعض" -> "some" to null
                    norm == "لكن" -> "but" to null
                    norm == "كانت" -> "was" to null
                    else -> {
                        val fallback = chipMeanings[keyLower].orEmpty()
                        fallback to null
                    }
                }
                ContextualWordChip(
                    word = clean,
                    meaning = contextualMeaning,
                    preferredSenseHint = hint
                )
            } else {
                val (contextualMeaning, hint) = when {
                    keyLower in COMMON_FIRST_NAMES_EN_TO_AR ->
                        (COMMON_FIRST_NAMES_EN_TO_AR[keyLower] ?: "") to null
                    keyLower == "bitter" -> "مُرّ" to "bitter"
                    keyLower == "batter" && enLowerFull.contains("butter") -> "عجين سائل" to "batter"
                    keyLower == "butter" -> "زُبْدة" to "butter"
                    else -> {
                        val fallback = chipMeanings[keyLower].orEmpty()
                        fallback to null
                    }
                }
                ContextualWordChip(
                    word = clean,
                    meaning = contextualMeaning,
                    preferredSenseHint = hint
                )
            }
        }
    }

    /**
     * Offline recognition of idioms and phrasal verbs inside any English or Arabic sentence.
     * Supports inflected verb forms (run/runs/running/ran, spring/sprang/sprung, take/takes/took/taken).
     */
    fun detectKnownIdiomsInSentence(sentence: String, isArabic: Boolean): List<DetectedIdiom> {
        val trimmed = sentence.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (isArabic) {
            val norm = ArabicTextUtils.normalizeArabicForMatching(trimmed)
            return CURATED_AR_IDIOMS.mapNotNull { item ->
                val normPhrase = ArabicTextUtils.normalizeArabicForMatching(item.phrase)
                if (norm.contains(normPhrase)) {
                    DetectedIdiom(
                        phrase = item.phrase,
                        englishMeaning = item.englishMeaning,
                        arabicMeaning = item.arabicMeaning,
                        isArabicMachine = false,
                        example = item.example,
                        isPhrasalVerb = item.isPhrasalVerb,
                        usageNote = item.usageNote
                    )
                } else {
                    null
                }
            }
        }

        val lower = trimmed.lowercase(Locale.US)
        val detected = ArrayList<DetectedIdiom>()
        for (item in CURATED_EN_IDIOMS) {
            val matched = if (lower.contains(item.phrase)) {
                true
            } else {
                buildInflectedPhraseRegex(item.phrase)?.containsMatchIn(lower) == true
            }
            if (matched) {
                detected.add(
                    DetectedIdiom(
                        phrase = item.phrase,
                        englishMeaning = item.englishMeaning,
                        arabicMeaning = item.arabicMeaning,
                        isArabicMachine = false,
                        example = item.example,
                        isPhrasalVerb = item.isPhrasalVerb,
                        usageNote = item.usageNote
                    )
                )
            }
        }
        return detected.distinctBy { it.phrase.lowercase(Locale.US) }
    }

    private val NOISE_MNEMONIC_PHRASES: Set<String> = setOf(
        "all cows eat grass",
        "every good boy does fine",
        "every good boy deserves fudge",
        "every good boy deserves fun",
        "every good boy deserves favour",
        "every good boy deserves favor",
        "good boys do fine always",
        "good boys deserve fudge always",
        "leopards eating people's faces party",
        "leopards ate my face",
        "dogs eat dogs",
        "dog eat dog world",
        "eat sleep rave repeat",
        "eating humble pie",
        "man bites dog",
        "pigs might fly"
    )

    private val NOISE_DEF_PATTERNS = listOf(
        Regex("\\bmnemonic\\b", RegexOption.IGNORE_CASE),
        Regex("\\bmusical\\s+(?:notes?|staff|stave|clef|treble|bass)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(?:internet\\s+)?meme\\b", RegexOption.IGNORE_CASE),
        Regex("\\brock\\s+band\\b|\\bpop\\s+band\\b|\\bmetal\\s+band\\b", RegexOption.IGNORE_CASE),
        Regex("\\bvideo\\s+game\\b|\\bboard\\s+game\\b", RegexOption.IGNORE_CASE),
        Regex("\\bpolitical\\s+party\\b|\\bsatirical\\b", RegexOption.IGNORE_CASE)
    )

    private val CONVERSATIONAL_PHRASE_PREFIXES = listOf(
        "i don't ", "i do not ", "i can't ", "i cannot ", "i want to ", "i need to ",
        "i would like ", "do you ", "did you ", "have you ", "can you ", "could you ",
        "what do you ", "where do you ", "how do you ", "let's ", "please "
    )

    data class UsefulPhraseSeed(
        val headwords: Set<String>,
        val arabicKeywords: Set<String>,
        val phrase: PhraseDetailItem
    )

    private val CURATED_USEFUL_PHRASES: List<UsefulPhraseSeed> = listOf(
        UsefulPhraseSeed(
            headwords = setOf("eat", "beef", "meat", "food"),
            arabicKeywords = setOf("أكل", "يأكل", "لحم", "بقر"),
            phrase = PhraseDetailItem(
                phrase = "I don't eat beef",
                englishMeaning = "Used politely at meals or restaurants to say you avoid beef.",
                arabicMeaning = "أنا لا آكل لحم البقر",
                isArabicMachine = false,
                example = "Excuse me, I don't eat beef — do you have chicken or fish?",
                exampleArabic = "عذراً، أنا لا آكل لحم البقر — هل لديكم دجاج أو سمك؟",
                exampleIsMachine = false,
                isIdiom = false,
                category = "USEFUL_PHRASE",
                usageExplanation = "عبارة يومية عملية تُستخدم عند طلب الطعام أو توضيح النظام الغذائي."
            )
        ),
        UsefulPhraseSeed(
            headwords = setOf("eat", "fish", "food"),
            arabicKeywords = setOf("أكل", "يأكل", "سمك"),
            phrase = PhraseDetailItem(
                phrase = "I don't eat fish",
                englishMeaning = "Used to politely decline fish or seafood.",
                arabicMeaning = "أنا لا آكل السمك",
                isArabicMachine = false,
                example = "I don't eat fish, so could I order the vegetable dish instead?",
                exampleArabic = "أنا لا آكل السمك، فهل يمكنني طلب طبق الخضروات بدلاً منه؟",
                exampleIsMachine = false,
                isIdiom = false,
                category = "USEFUL_PHRASE",
                usageExplanation = "عبارة مفيدة في المطاعم والدعوات للتعبير عن تفضيلات الطعام."
            )
        ),
        UsefulPhraseSeed(
            headwords = setOf("eat", "meat", "vegetarian", "food"),
            arabicKeywords = setOf("أكل", "يأكل", "لحم", "نباتي"),
            phrase = PhraseDetailItem(
                phrase = "I don't eat meat",
                englishMeaning = "Used to say that you follow a vegetarian diet or avoid all meat.",
                arabicMeaning = "أنا لا آكل اللحم",
                isArabicMachine = false,
                example = "I don't eat meat, so I usually cook lentils and salads.",
                exampleArabic = "أنا لا آكل اللحم، لذلك أطبخ العدس والسلطات عادةً.",
                exampleIsMachine = false,
                isIdiom = false,
                category = "USEFUL_PHRASE",
                usageExplanation = "عبارة شائعة للنباتيين أو عند اختيار قائمة الطعام."
            )
        ),
        UsefulPhraseSeed(
            headwords = setOf("eat", "pork", "meat", "food"),
            arabicKeywords = setOf("أكل", "يأكل", "خنزير", "لحم"),
            phrase = PhraseDetailItem(
                phrase = "I don't eat pork",
                englishMeaning = "Used to state clearly that pork is not part of your diet.",
                arabicMeaning = "أنا لا آكل لحم الخنزير",
                isArabicMachine = false,
                example = "I don't eat pork, so please make sure the soup is made without bacon.",
                exampleArabic = "أنا لا آكل لحم الخنزير، لذا يُرجى التأكد من خلوّ الحساء منه.",
                exampleIsMachine = false,
                isIdiom = false,
                category = "USEFUL_PHRASE",
                usageExplanation = "عبارة واضحة ومهذبة تُقال في السفر والمطاعم."
            )
        ),
        UsefulPhraseSeed(
            headwords = setOf("speak", "arabic", "english", "language"),
            arabicKeywords = setOf("تحدث", "يتحدث", "عربي", "انجليزي"),
            phrase = PhraseDetailItem(
                phrase = "Do you speak Arabic?",
                englishMeaning = "Polite everyday question asking whether someone speaks Arabic.",
                arabicMeaning = "هل تتحدث العربية؟",
                isArabicMachine = false,
                example = "Excuse me, do you speak Arabic or English?",
                exampleArabic = "عذراً، هل تتحدث العربية أم الإنجليزية؟",
                exampleIsMachine = false,
                isIdiom = false,
                category = "USEFUL_PHRASE",
                usageExplanation = "عبارة أساسية في التعارف والسفر."
            )
        ),
        UsefulPhraseSeed(
            headwords = setOf("run", "late", "time"),
            arabicKeywords = setOf("تأخر", "وقت"),
            phrase = PhraseDetailItem(
                phrase = "I'm running a little late",
                englishMeaning = "Polite phrase to let someone know you will arrive later than planned.",
                arabicMeaning = "سأتأخر قليلاً عن الموعد",
                isArabicMachine = false,
                example = "Traffic is heavy today, so I'm running a little late.",
                exampleArabic = "حركة المرور مزدحمة اليوم، لذا سأتأخر قليلاً عن الموعد.",
                exampleIsMachine = false,
                isIdiom = false,
                category = "USEFUL_PHRASE",
                usageExplanation = "تعبير يومي مهذب للاعتذار عن التأخر البسيط."
            )
        )
    )

    fun isNoiseOrMnemonicIdiom(phrase: String, engDef: String = ""): Boolean {
        val clean = phrase.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return true
        if (clean in NOISE_MNEMONIC_PHRASES) return true
        if (clean.startsWith("all cows ") || clean.startsWith("every good boy ")) return true
        if (clean.contains("leopards eating") || clean.contains("leopards ate")) return true
        if (NOISE_DEF_PATTERNS.any { it.containsMatchIn(engDef) }) return true
        return false
    }

    fun isUsefulConversationalPhrase(phrase: String, engDef: String = ""): Boolean {
        val clean = phrase.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
        if (CONVERSATIONAL_PHRASE_PREFIXES.any { clean.startsWith(it) }) return true
        val defLower = engDef.lowercase(Locale.US)
        if ("sentence" in defLower && ("i don't" in clean || "do you" in clean)) return true
        return false
    }

    fun getUsefulPhrasesForHeadword(word: String, isArabic: Boolean): List<PhraseDetailItem> {
        val trimmed = word.trim()
        if (trimmed.length < 2) return emptyList()
        return if (isArabic) {
            val norm = ArabicTextUtils.normalizeArabicForMatching(trimmed)
            CURATED_USEFUL_PHRASES
                .filter { seed -> seed.arabicKeywords.any { ArabicTextUtils.normalizeArabicForMatching(it) == norm } }
                .map { it.phrase }
        } else {
            val lower = trimmed.lowercase(Locale.US)
            CURATED_USEFUL_PHRASES
                .filter { lower in it.headwords }
                .map { it.phrase }
        }
    }

    /**
     * Exposes curated idiomatic/phrasal knowledge associated with a headword (used to enrich
     * dictionary results when free APIs return only partial lists, without ever inventing fake entries).
     */
    fun getCuratedPhrasesForHeadword(word: String, isArabic: Boolean): List<IdiomKnowledge> {
        if (isArabic) {
            val norm = ArabicTextUtils.normalizeArabicForMatching(word)
            if (norm.length < 2) return emptyList()
            val arMatches = CURATED_AR_IDIOMS.filter {
                ArabicTextUtils.normalizeArabicForMatching(it.phrase).split(' ').any { tok -> tok == norm }
            }
            val enReverseMatches = CURATED_EN_IDIOMS.filter {
                ArabicTextUtils.normalizeArabicForMatching(it.arabicMeaning).split(Regex("[\\s؛،]+"))
                    .any { tok -> tok == norm }
            }
            return (arMatches + enReverseMatches).distinctBy { it.phrase.lowercase(Locale.US) }
        }
        val lower = word.trim().lowercase(Locale.US)
        if (lower.length < 2) return emptyList()
        return CURATED_EN_IDIOMS.filter { item ->
            val words = item.phrase.lowercase(Locale.US).split(Regex("\\s+"))
            words.any { w ->
                w == lower ||
                    (lower == "action" && w == "actions") ||
                    (lower == "eat" && (w == "eating" || w == "eats" || w == "ate"))
            }
        }
    }

    fun lookupCuratedIdiom(phrase: String, isArabic: Boolean): IdiomKnowledge? {
        if (isArabic) {
            val norm = ArabicTextUtils.normalizeArabicForMatching(phrase).trimEnd('.', '!', '؟')
            return CURATED_AR_IDIOMS.firstOrNull {
                ArabicTextUtils.normalizeArabicForMatching(it.phrase) == norm
            }
        }
        val lower = phrase.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ").trimEnd('.', '!', '?')
        return CURATED_EN_IDIOMS.firstOrNull { it.phrase.lowercase(Locale.US) == lower }
    }

    private fun buildInflectedPhraseRegex(phrase: String): Regex? {
        val words = phrase.lowercase(Locale.US).split(Regex("\\s+"))
        if (words.isEmpty()) return null
        val first = when (words[0]) {
            "run" -> "(?:run|runs|running|ran)"
            "spring" -> "(?:spring|springs|springing|sprang|sprung)"
            "take" -> "(?:take|takes|taking|took|taken)"
            "give" -> "(?:give|gives|giving|gave|given)"
            "break" -> "(?:break|breaks|breaking|broke|broken)"
            "carry" -> "(?:carry|carries|carrying|carried)"
            "look" -> "(?:look|looks|looking|looked)"
            "make" -> "(?:make|makes|making|made)"
            "bear" -> "(?:bear|bears|bearing|bore|borne)"
            "put" -> "(?:put|puts|putting)"
            "see" -> "(?:see|sees|seeing|saw|seen)"
            "figure" -> "(?:figure|figures|figuring|figured)"
            "bite" -> "(?:bite|bites|biting|bit|bitten)"
            "hit" -> "(?:hit|hits|hitting)"
            "burn" -> "(?:burn|burns|burning|burned|burnt)"
            "spill" -> "(?:spill|spills|spilling|spilled|spilt)"
            "get" -> "(?:get|gets|getting|got|gotten)"
            "cost" -> "(?:cost|costs|costing)"
            else -> Regex.escape(words[0])
        }
        val rest = words.drop(1).joinToString("\\s+") { tok ->
            if (tok == "one's") "(?:my|your|his|her|our|their|one's)" else Regex.escape(tok)
        }
        val pattern = if (rest.isEmpty()) "\\b$first\\b" else "\\b$first\\s+$rest\\b"
        return Regex(pattern, RegexOption.IGNORE_CASE)
    }

    private fun mapVerbPreservingTense(
        original: String,
        base: String,
        third: String,
        ing: String,
        past: String
    ): String {
        val mapped = when (original.lowercase(Locale.US)) {
            "runs" -> third
            "running" -> ing
            "ran" -> past
            else -> base
        }
        return if (original.firstOrNull()?.isUpperCase() == true) {
            mapped.replaceFirstChar { it.titlecase(Locale.US) }
        } else {
            mapped
        }
    }
}
