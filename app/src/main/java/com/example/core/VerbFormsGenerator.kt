package com.example.core

import com.example.domain.model.VerbFormDetail
import java.util.Locale

private data class IrregularVerbSpec(
    val v1: String,
    val v3s: String,
    val v2: String,
    val v3: String,
    val ving: String,
    val arV1: String,
    val arV2: String,
    val arV3: String,
    val exV1: String = "",
    val exV1Ar: String = "",
    val exV3s: String = "",
    val exV3sAr: String = "",
    val exV2: String = "",
    val exV2Ar: String = "",
    val exV3: String = "",
    val exV3Ar: String = "",
    val exVing: String = "",
    val exVingAr: String = ""
)

object VerbFormsGenerator {

    private val irregularSpecs: Map<String, IrregularVerbSpec> = listOf(
        IrregularVerbSpec(
            "eat", "eats", "ate", "eaten", "eating",
            "يَأْكُلُ", "أَكَلَ", "مَأْكُول / تَمَّ أَكْلُهُ",
            "I eat rice every day.", "آكل الأرز كل يوم.",
            "He eats breakfast at 7 AM.", "يتناول طعام الإفطار في السابعة صباحاً.",
            "She ate lunch an hour ago.", "أكلت الغداء قبل ساعة.",
            "I have eaten already. / The cake was eaten.", "لقد أكلت بالفعل. / تم أكل الكعكة.",
            "They are eating dinner now.", "هم يأكلون العشاء الآن."
        ),
        IrregularVerbSpec(
            "run", "runs", "ran", "run", "running",
            "يَجْرِي / يُدِيرُ", "جَرَى / أَدَارَ", "مُدَار / تَمَّ الجَرْيُ",
            "I run in the park every morning.", "أجري في الحديقة كل صباح.",
            "He runs very fast.", "يجري بسرعة كبيرة.",
            "She ran a marathon last year.", "جرت ماراثون العام الماضي.",
            "He has run three miles today.", "لقد جرى ثلاثة أميال اليوم.",
            "They are running outside.", "هم يجرون في الخارج."
        ),
        IrregularVerbSpec(
            "go", "goes", "went", "gone", "going",
            "يَذْهَبُ", "ذَهَبَ", "ذَاهِب / قَدْ ذَهَبَ",
            "I go to work by train.", "أذهب إلى العمل بالقطار.",
            "She goes to school early.", "تذهب إلى المدرسة مبكراً.",
            "They went to Cairo last week.", "ذهبوا إلى القاهرة الأسبوع الماضي.",
            "He has gone home already.", "لقد ذهب إلى المنزل بالفعل.",
            "We are going out tonight.", "نحن ذاهبون للخارج الليلة."
        ),
        IrregularVerbSpec(
            "write", "writes", "wrote", "written", "writing",
            "يَكْتُبُ", "كَتَبَ", "مَكْتُوب / تَمَّتْ كِتَابَتُهُ",
            "I write notes during class.", "أكتب ملاحظات أثناء الحصة.",
            "She writes articles every week.", "تكتب مقالات كل أسبوع.",
            "He wrote a letter yesterday.", "كتب رسالة أمس.",
            "The report has been written carefully.", "تمت كتابة التقرير بعناية.",
            "She is writing an email now.", "هي تكتب بريداً إلكترونياً الآن."
        ),
        IrregularVerbSpec(
            "see", "sees", "saw", "seen", "seeing",
            "يَرَى", "رَأَى", "مَرْئِيّ / تَمَّتْ رُؤْيَتُهُ",
            "I see my friends every weekend.", "أرى أصدقائي كل عطلة نهاية أسبوع.",
            "He sees the doctor monthly.", "يزور الطبيب شهرياً.",
            "We saw a great film last night.", "شاهدنا فيلماً رائعاً الليلة الماضية.",
            "I have never seen anything like this.", "لم أرَ شيئاً كهذا من قبل.",
            "She is seeing a client right now.", "هي تقابل عميلاً الآن."
        ),
        IrregularVerbSpec(
            "take", "takes", "took", "taken", "taking",
            "يَأْخُذُ", "أَخَذَ", "مَأْخُوذ / تَمَّ أَخْذُهُ",
            "I take the bus to university.", "أستقل الحافلة إلى الجامعة.",
            "He takes sugar in his coffee.", "يأخذ السكر في قهوته.",
            "She took my umbrella by mistake.", "أخذت مظلتي بالخطأ.",
            "All the seats have been taken.", "تم حجز جميع المقاعد.",
            "They are taking an exam right now.", "هم يؤدون امتحاناً الآن."
        ),
        IrregularVerbSpec(
            "give", "gives", "gave", "given", "giving",
            "يُعْطِي", "أَعْطَى", "مُعْطًى / تَمَّ إِعْطَاؤُهُ",
            "I give advice when asked.", "أعطي النصيحة عند السؤال.",
            "The teacher gives clear examples.", "يعطي المعلم أمثلة واضحة.",
            "He gave me his phone number.", "أعطاني رقم هاتفه.",
            "A prize was given to the winner.", "تم منح جائزة للفائز.",
            "She is giving a presentation today.", "هي تقدم عرضاً اليوم."
        ),
        IrregularVerbSpec(
            "make", "makes", "made", "made", "making",
            "يَصْنَعُ / يَجْعَلُ", "صَنَعَ / جَعَلَ", "مَصْنُوع / تَمَّ صُنْعُهُ",
            "I make coffee every morning.", "أعد القهوة كل صباح.",
            "She makes delicious bread.", "تصنع خبزاً لذيذاً.",
            "He made a wise decision.", "اتخذ قراراً حكيماً.",
            "This watch was made in Japan.", "صُنعت هذه الساعة في اليابان.",
            "We are making good progress.", "نحن نحرز تقدماً جيداً."
        ),
        IrregularVerbSpec(
            "come", "comes", "came", "come", "coming",
            "يَأْتِي", "أَتَى / جَاءَ", "قَادِم / قَدْ أَتَى",
            "I come home at 6 PM.", "آتي إلى المنزل في السادسة مساءً.",
            "Spring comes after winter.", "يأتي الربيع بعد الشتاء.",
            "They came to visit us yesterday.", "جاءوا لزيارتنا أمس.",
            "Has the package come yet?", "هل وصل الطرد بعد؟",
            "Winter is coming soon.", "الشتاء قادم قريباً."
        ),
        IrregularVerbSpec(
            "know", "knows", "knew", "known", "knowing",
            "يَعْرِفُ / يَعْلَمُ", "عَرَفَ / عَلِمَ", "مَعْرُوف",
            "I know the answer.", "أعرف الإجابة.",
            "She knows three languages.", "تعرف ثلاث لغات.",
            "I knew him when we were children.", "عرفته عندما كنا أطفالاً.",
            "He is known around the world.", "هو معروف في جميع أنحاء العالم.",
            "Knowing the rules helps everyone.", "معرفة القواعد تساعد الجميع."
        ),
        IrregularVerbSpec(
            "think", "thinks", "thought", "thought", "thinking",
            "يُفَكِّرُ / يَعْتَقِدُ", "فَكَّرَ / اِعْتَقَدَ", "مُفَكَّر فِيهِ / مُعْتَقَد",
            "I think this plan will work.", "أعتقد أن هذه الخطة ستنجح.",
            "He thinks carefully before speaking.", "يفكر بعناية قبل التحدث.",
            "She thought about the problem all day.", "فكرت في المشكلة طوال اليوم.",
            "It is thought to be very old.", "يُعتقد أنه قديم جداً.",
            "What are you thinking about?", "بماذا تفكر؟"
        ),
        IrregularVerbSpec(
            "say", "says", "said", "said", "saying",
            "يَقُولُ", "قَالَ", "مَقُول / قِيلَ",
            "I say hello to my neighbors.", "أقول مرحباً لجيراني.",
            "The sign says 'No Parking'.", "تقول اللافتة ممنوع الوقوف.",
            "She said she would call later.", "قالت إنها ستتصل لاحقاً.",
            "It has been said many times.", "لقد قيل ذلك مرات عديدة.",
            "He is saying goodbye now.", "هو يودع الآن."
        ),
        IrregularVerbSpec(
            "get", "gets", "got", "gotten", "getting",
            "يَحْصُلُ عَلَى / يَصِلُ", "حَصَلَ عَلَى", "مُحَصَّل",
            "I get up at six every day.", "أستيقظ في السادسة كل يوم.",
            "She gets good grades.", "تحصل على درجات جيدة.",
            "We got the message this morning.", "وصلتنا الرسالة هذا الصباح.",
            "Things have gotten much better.", "تحسنت الأمور كثيراً.",
            "It is getting dark outside.", "الجو يظلم في الخارج."
        ),
        IrregularVerbSpec(
            "find", "finds", "found", "found", "finding",
            "يَجِدُ", "وَجَدَ", "مَوْجُود / تَمَّ العُثُورُ عَلَيْهِ",
            "I always find my keys here.", "أجد مفاتيحي هنا دائماً.",
            "She finds history interesting.", "تجد التاريخ ممتعاً.",
            "He found a wallet on the street.", "وجد محفظة في الشارع.",
            "The missing book has been found.", "تم العثور على الكتاب المفقود.",
            "We are finding new solutions.", "نحن نجد حلولاً جديدة."
        ),
        IrregularVerbSpec(
            "tell", "tells", "told", "told", "telling",
            "يُخْبِرُ", "أَخْبَرَ", "مُخْبَر / قِيلَ لَهُ",
            "I always tell the truth.", "أقول الحقيقة دائماً.",
            "He tells funny stories.", "يروي قصصاً مضحكة.",
            "She told me the news.", "أخبرتني بالأخبار.",
            "We have been told to wait.", "أُخبرنا أن ننتظر.",
            "Stop telling lies.", "توقف عن قول الأكاذيب."
        ),
        IrregularVerbSpec(
            "speak", "speaks", "spoke", "spoken", "speaking",
            "يَتَحَدَّثُ", "تَحَدَّثَ", "مَنْطُوق / مُتَحَدَّث بِهِ",
            "I speak Arabic and English.", "أتحدث العربية والإنجليزية.",
            "He speaks very clearly.", "يتحدث بوضوح شديد.",
            "We spoke on the phone yesterday.", "تحدثنا عبر الهاتف أمس.",
            "English is spoken worldwide.", "يُتحدث بالإنجليزية في كل أنحاء العالم.",
            "She is speaking at the conference.", "هي تتحدث في المؤتمر."
        ),
        IrregularVerbSpec(
            "read", "reads", "read", "read", "reading",
            "يَقْرَأُ", "قَرَأَ", "مَقْرُوء",
            "I read a chapter before sleep.", "أقرأ فصلاً قبل النوم.",
            "He reads the newspaper daily.", "يقرأ الصحيفة يومياً.",
            "She read the whole book last night.", "قرأت الكتاب كله الليلة الماضية.",
            "This novel has been read by millions.", "قُرئت هذه الرواية من قبل الملايين.",
            "They are reading quietly in the library.", "هم يقرأون بهدوء في المكتبة."
        ),
        IrregularVerbSpec(
            "buy", "buys", "bought", "bought", "buying",
            "يَشْتَرِي", "اِشْتَرَى", "مُشْتَرًى / تَمَّ شِرَاؤُهُ",
            "I buy fresh fruit at the market.", "أشتري الفاكهة الطازجة من السوق.",
            "He buys books online.", "يشتري الكتب عبر الإنترنت.",
            "She bought a new laptop yesterday.", "اشترت حاسوباً محمولاً جديداً أمس.",
            "All the tickets have been bought.", "تم شراء جميع التذاكر.",
            "We are buying groceries now.", "نحن نشتري البقالة الآن."
        ),
        IrregularVerbSpec(
            "put", "puts", "put", "put", "putting",
            "يَضَعُ", "وَضَعَ", "مَوْضُوع / تَمَّ وَضْعُهُ",
            "I put my keys on the table.", "أضع مفاتيحي على الطاولة.",
            "She puts sugar in her tea.", "تضع السكر في الشاي.",
            "He put the book on the shelf.", "وضع الكتاب على الرف.",
            "The package has been put there.", "تم وضع الطرد هناك.",
            "She is putting on her coat.", "هي ترتدي معطفها."
        ),
        IrregularVerbSpec(
            "cut", "cuts", "cut", "cut", "cutting",
            "يَقُصُّ / يَقْطَعُ", "قَطَعَ", "مَقْطُوع / تَمَّ قَطْعُهُ",
            "I cut paper with scissors.", "أقص الورق بالمقص.",
            "He cuts the grass weekly.", "يقص العشب أسبوعياً.",
            "She cut the cake into pieces.", "قطعت الكعكة إلى قطع.",
            "The rope has been cut.", "تم قطع الحبل.",
            "He is cutting vegetables.", "هو يقطع الخضروات."
        ),
        IrregularVerbSpec(
            "do", "does", "did", "done", "doing",
            "يَفْعَلُ", "فَعَلَ", "مَفْعُول / تَمَّ إِنْجَازُهُ",
            "I do my homework every evening.", "أؤدي واجبي كل مساء.",
            "She does yoga on Mondays.", "تمارس اليوغا أيام الإثنين.",
            "He did a great job yesterday.", "أدى عملاً رائعاً أمس.",
            "The work has been done.", "تم إنجاز العمل.",
            "What are you doing right now?", "ماذا تفعل الآن؟"
        ),
        IrregularVerbSpec(
            "have", "has", "had", "had", "having",
            "يَمْلِكُ / يَتَنَاوَلُ", "مَلَكَ / تَنَاوَلَ", "مَمْلُوك",
            "I have two brothers.", "لدي شقيقان.",
            "She has a meeting at noon.", "لديها اجتماع عند الظهر.",
            "We had dinner at eight.", "تناولنا العشاء في الثامنة.",
            "He has had that car for years.", "لديه تلك السيارة منذ سنوات.",
            "They are having lunch together.", "هم يتناولون الغداء معاً."
        ),
        IrregularVerbSpec(
            "be", "is / are", "was / were", "been", "being",
            "يَكُونُ", "كَانَ", "كَائِن / قَدْ كَانَ",
            "I am ready to begin.", "أنا مستعد للبدء.",
            "He is a doctor; they are nurses.", "هو طبيب؛ هم ممرضون.",
            "She was at home yesterday.", "كانت في المنزل أمس.",
            "I have been to Alexandria twice.", "زرت الإسكندرية مرتين.",
            "He is being very patient today.", "إنه يتحلى بالصبر الشديد اليوم."
        ),
        IrregularVerbSpec(
            "break", "breaks", "broke", "broken", "breaking",
            "يَكْسِرُ", "كَسَرَ", "مَكْسُور",
            "Glass breaks easily.", "ينكسر الزجاج بسهولة.",
            "He never breaks a promise.", "لا يخلف وعداً أبداً.",
            "She broke her phone screen.", "كسرت شاشة هاتفها.",
            "The window has been broken.", "تم كسر النافذة.",
            "Dawn is breaking over the hills.", "الفجر يبزغ فوق التلال."
        ),
        IrregularVerbSpec(
            "bring", "brings", "brought", "brought", "bringing",
            "يُحْضِرُ / يَجْلِبُ", "أَحْضَرَ", "مُحْضَر",
            "I always bring a notebook.", "أحضر دفتراً دائماً.",
            "Rain brings life to the desert.", "يجلب المطر الحياة للصحراء.",
            "He brought flowers to the party.", "أحضر زهوراً إلى الحفلة.",
            "New evidence has been brought forward.", "تم تقديم أدلة جديدة.",
            "She is bringing dessert.", "هي تحضر الحلوى."
        ),
        IrregularVerbSpec(
            "begin", "begins", "began", "begun", "beginning",
            "يَبْدَأُ", "بَدَأَ", "مَبْدُوء / تَمَّ البَدْءُ بِهِ",
            "Classes begin at nine.", "تبدأ الحصص في التاسعة.",
            "The movie begins soon.", "يبدأ الفيلم قريباً.",
            "It began to rain at noon.", "بدأت تمطر عند الظهر.",
            "Work has already begun.", "لقد بدأ العمل بالفعل.",
            "Leaves are beginning to fall.", "بدأت الأوراق تتساقط."
        ),
        IrregularVerbSpec(
            "drink", "drinks", "drank", "drunk", "drinking",
            "يَشْرَبُ", "شَرِبَ", "مَشْرُوب",
            "I drink water every morning.", "أشرب الماء كل صباح.",
            "She drinks green tea.", "تشرب الشاي الأخضر.",
            "He drank all the juice.", "شرب كل العصير.",
            "The milk has been drunk.", "تم شرب الحليب.",
            "They are drinking coffee.", "هم يشربون القهوة."
        ),
        IrregularVerbSpec(
            "drive", "drives", "drove", "driven", "driving",
            "يَقُودُ", "قَادَ", "مَقُود / مُسَاق",
            "I drive safely in the city.", "أقود بأمان في المدينة.",
            "He drives to work every day.", "يقود إلى العمل كل يوم.",
            "She drove across the bridge.", "قادت عبر الجسر.",
            "This truck has been driven far.", "قِيدت هذه الشاحنة لمسافة طويلة.",
            "He is driving right now.", "هو يقود الآن."
        ),
        IrregularVerbSpec(
            "fall", "falls", "fell", "fallen", "falling",
            "يَسْقُطُ", "سَقَطَ", "سَاقِط",
            "Leaves fall in autumn.", "تتساقط الأوراق في الخريف.",
            "Snow falls in January.", "يتساقط الثلج في يناير.",
            "He fell off his bike yesterday.", "سقط عن دراجته أمس.",
            "Temperatures have fallen sharply.", "انخفضت درجات الحرارة بشدة.",
            "Rain is falling steadily.", "المطر يتساقط بثبات."
        ),
        IrregularVerbSpec(
            "feel", "feels", "felt", "felt", "feeling",
            "يَشْعُرُ", "شَعَرَ", "مَحْسُوس",
            "I feel much better today.", "أشعر بتحسن كبير اليوم.",
            "This fabric feels soft.", "هذا القماش ناعم الملمس.",
            "She felt proud of her team.", "شعرت بالفخر بفريقها.",
            "The earthquake was felt everywhere.", "شُعر بالزلزال في كل مكان.",
            "How are you feeling today?", "كيف تشعر اليوم؟"
        ),
        IrregularVerbSpec(
            "forget", "forgets", "forgot", "forgotten", "forgetting",
            "يَنْسَى", "نَسِيَ", "مَنْسِيّ",
            "Never forget your passport.", "لا تنسَ جواز سفرك أبداً.",
            "He always forgets names.", "ينسى الأسماء دائماً.",
            "I forgot to lock the door.", "نسيت أن أقفل الباب.",
            "That day will never be forgotten.", "لن يُنسى ذلك اليوم أبداً.",
            "Are you forgetting something?", "هل تنسى شيئاً؟"
        ),
        IrregularVerbSpec(
            "keep", "keeps", "kept", "kept", "keeping",
            "يَحْفَظُ / يَسْتَمِرُّ", "حَفِظَ", "مَحْفُوظ",
            "I keep my passport in a safe.", "أحتفظ بجواز سفري في خزنة.",
            "She keeps a daily journal.", "تحتفظ بمذكرة يومية.",
            "He kept his promise.", "وفى بوعده.",
            "The secret has been kept.", "تم حفظ السر.",
            "Keep working hard!", "استمر في العمل الجاد!"
        ),
        IrregularVerbSpec(
            "leave", "leaves", "left", "left", "leaving",
            "يُغَادِرُ / يَتْرُكُ", "غَادَرَ / تَرَكَ", "مَتْرُوك",
            "I leave home at eight.", "أغادر المنزل في الثامنة.",
            "The train leaves at ten.", "يغادر القطار في العاشرة.",
            "She left her bag on the bus.", "تركت حقيبتها في الحافلة.",
            "There is no food left.", "لم يتبقَّ أي طعام.",
            "We are leaving tomorrow morning.", "نحن مغادرون غداً صباحاً."
        ),
        IrregularVerbSpec(
            "lose", "loses", "lost", "lost", "losing",
            "يَفْقِدُ / يَخْسَرُ", "فَقَدَ / خَسِرَ", "مَفْقُود / ضَائِع",
            "Don't lose your ticket.", "لا تفقد تذكرتك.",
            "He often loses his glasses.", "كثيراً ما يفقد نظارته.",
            "Our team lost the final match.", "خسر فريقنا المباراة النهائية.",
            "The wallet has been lost.", "لقد ضاعت المحفظة.",
            "We are losing time.", "نحن نضيع الوقت."
        ),
        IrregularVerbSpec(
            "meet", "meets", "met", "met", "meeting",
            "يُقَابِلُ", "قَابَلَ", "مُقَابَل / تَمَّ لِقَاؤُهُ",
            "We meet at the café every Friday.", "نلتقي في المقهى كل جمعة.",
            "She meets new people at work.", "تقابل أشخاصاً جدداً في العمل.",
            "I met an old friend yesterday.", "قابلت صديقاً قديماً أمس.",
            "Have you ever met him?", "هل قابلته من قبل؟",
            "They are meeting at 3 PM.", "هم يجتمعون في الثالثة مساءً."
        ),
        IrregularVerbSpec(
            "pay", "pays", "paid", "paid", "paying",
            "يَدْفَعُ", "دَفَعَ", "مَدْفُوع",
            "I pay my bills online.", "أدفع فواتيري عبر الإنترنت.",
            "Hard work always pays off.", "العمل الجاد يؤتي ثماره دائماً.",
            "She paid cash for the book.", "دفعت نقداً ثمن الكتاب.",
            "The rent has been paid.", "تم دفع الإيجار.",
            "He is paying for dinner.", "هو يدفع ثمن العشاء."
        ),
        IrregularVerbSpec(
            "send", "sends", "sent", "sent", "sending",
            "يُرْسِلُ", "أَرْسَلَ", "مُرْسَل",
            "I send updates weekly.", "أرسل تحديثات أسبوعياً.",
            "She sends her regards.", "ترسل تحياتها.",
            "He sent the package yesterday.", "أرسل الطرد أمس.",
            "The invitation has been sent.", "تم إرسال الدعوة.",
            "We are sending the file now.", "نحن نرسل الملف الآن."
        ),
        IrregularVerbSpec(
            "sit", "sits", "sat", "sat", "sitting",
            "يَجْلِسُ", "جَلَسَ", "جَالِس",
            "I sit near the window.", "أجلس بالقرب من النافذة.",
            "The cat sits on the sofa.", "تجلس القطة على الأريكة.",
            "We sat quietly in the hall.", "جلسنا بهدوء في القاعة.",
            "She has sat here for an hour.", "جلست هنا لمدة ساعة.",
            "They are sitting in the garden.", "هم يجلسون في الحديقة."
        ),
        IrregularVerbSpec(
            "sleep", "sleeps", "slept", "slept", "sleeping",
            "يَنَامُ", "نَامَ", "نَائِم",
            "I sleep eight hours a night.", "أنام ثماني ساعات كل ليلة.",
            "The baby sleeps peacefully.", "ينام الطفل بسلام.",
            "He slept late on Saturday.", "نام لوقت متأخر يوم السبت.",
            "I have hardly slept.", "بالكاد نمت.",
            "Shh, the child is sleeping.", "صه، الطفل نائم."
        ),
        IrregularVerbSpec(
            "stand", "stands", "stood", "stood", "standing",
            "يَقِفُ", "وَقَفَ", "وَاقِف",
            "I stand when the teacher enters.", "أقف عندما يدخل المعلم.",
            "A tall tree stands in the yard.", "تقف شجرة طويلة في الفناء.",
            "They stood in line for tickets.", "وقفوا في طابور للتذاكر.",
            "He has stood by his friends.", "وقف بجانب أصدقائه.",
            "Who is standing at the door?", "من يقف عند الباب؟"
        ),
        IrregularVerbSpec(
            "swim", "swims", "swam", "swum", "swimming",
            "يَسْبَحُ", "سَبَحَ", "سَابِح",
            "I swim twice a week.", "أسبح مرتين في الأسبوع.",
            "She swims very fast.", "تسبح بسرعة كبيرة.",
            "We swam in the Red Sea.", "سبحنا في البحر الأحمر.",
            "He has swum across the lake.", "لقد سبح عبر البحيرة.",
            "The kids are swimming now.", "الأطفال يسبحون الآن."
        ),
        IrregularVerbSpec(
            "teach", "teaches", "taught", "taught", "teaching",
            "يُعَلِّمُ / يُدَرِّسُ", "عَلَّمَ / دَرَّسَ", "مُعَلَّم / تَمَّ تَدْرِيسُهُ",
            "I teach English grammar.", "أدرّس قواعد اللغة الإنجليزية.",
            "She teaches at a high school.", "تدرّس في مدرسة ثانوية.",
            "My father taught me to drive.", "علمني والدي القيادة.",
            "Arabic is taught in this school.", "تُدرّس العربية في هذه المدرسة.",
            "He is teaching a new class.", "هو يدرّس فصلاً جديداً."
        ),
        IrregularVerbSpec(
            "understand", "understands", "understood", "understood", "understanding",
            "يَفْهَمُ", "فَهِمَ", "مَفْهُوم",
            "I understand your point.", "أفهم وجهة نظرك.",
            "She understands French well.", "تفهم الفرنسية جيداً.",
            "They understood the instructions.", "فهموا التعليمات.",
            "The rule is widely understood.", "القاعدة مفهومة على نطاق واسع.",
            "Understanding grammar takes practice.", "فهم القواعد يتطلب ممارسة."
        ),
        IrregularVerbSpec(
            "win", "wins", "won", "won", "winning",
            "يَفُوزُ", "فَازَ", "فَائِز / تَمَّ الفَوْزُ بِهِ",
            "We play to win.", "نلعب لنفوز.",
            "She wins every chess match.", "تفوز في كل مباراة شطرنج.",
            "Our team won the championship.", "فاز فريقنا بالبطولة.",
            "The gold medal was won cleanly.", "تم الفوز بالميدالية الذهبية بجدارة.",
            "They are winning the game!", "إنهم يفوزون بالمباراة!"
        ),
        IrregularVerbSpec(
            "catch", "catches", "caught", "caught", "catching",
            "يُمْسِكُ / يَلْتَقِطُ", "أَمْسَكَ / اِلْتَقَطَ", "مُمْسَك / مُلْتَقَط",
            "Try to catch the ball.", "حاول أن تلتقط الكرة.",
            "He catches the morning bus.", "يلحق بحافلة الصباح.",
            "She caught a cold last week.", "أُصيبت بنزلة برد الأسبوع الماضي.",
            "The thief has been caught.", "تم القبض على اللص.",
            "They are catching fish at the lake.", "هم يصطادون السمك في البحيرة."
        ),
        IrregularVerbSpec(
            "undertake", "undertakes", "undertook", "undertaken", "undertaking",
            "يَتَعَهَّدُ / يَتَوَلَّى / يَشْرَعُ فِي", "تَعَهَّدَ / تَوَلَّى", "مُتَعَهَّد بِهِ / تَمَّ تَوَلِّيهِ",
            "They undertake major research projects.", "يتولون مشاريع بحثية كبرى.",
            "She undertakes the task with care.", "تتولى المهمة بعناية.",
            "He undertook a difficult journey.", "شرع في رحلة شاقة.",
            "The repairs have been undertaken.", "تم الشروع في الإصلاحات.",
            "We are undertaking a full review.", "نحن نُجري مراجعة شاملة."
        ),
        IrregularVerbSpec(
            "slay", "slays", "slew", "slain", "slaying",
            "يَقْتُلُ / يَذْبَحُ / يُبْهِرُ", "قَتَلَ / ذَبَحَ", "مَقْتُول / ذَبِيح",
            "Heroes slay monsters in old myths.", "يقتل الأبطال الوحوش في الأساطير القديمة.",
            "Her performance always slays the crowd.", "أداؤها يبهر الجمهور دائماً.",
            "The knight slew the dragon.", "قتل الفارس التنين.",
            "Many soldiers were slain in battle.", "قُتل جنود كثيرون في المعركة.",
            "They are slaying on stage tonight.", "إنهم يتألقون على المسرح الليلة."
        ),
        IrregularVerbSpec(
            "forgive", "forgives", "forgave", "forgiven", "forgiving",
            "يُسَامِحُ / يَغْفِرُ", "سَامَحَ / غَفَرَ", "مَغْفُور لَهُ / مُسَامَح",
            "It is wise to forgive others.", "من الحكمة أن تسامح الآخرين.",
            "She forgives mistakes easily.", "تسامح الأخطاء بسهولة.",
            "He forgave his friend immediately.", "سامح صديقه فوراً.",
            "You have been forgiven.", "لقد تم مسامحتك.",
            "Learning to forgive brings peace.", "تعلّم المسامحة يجلب السلام."
        ),
        IrregularVerbSpec(
            "withdraw", "withdraws", "withdrew", "withdrawn", "withdrawing",
            "يَسْحَبُ / يَنْسَحِبُ", "سَحَبَ / اِنْسَحَبَ", "مَسْحُوب / مُنْسَحِب",
            "I withdraw cash from the ATM.", "أسحب نقداً من الصراف الآلي.",
            "The team withdraws from the match.", "ينسحب الفريق من المباراة.",
            "She withdrew her application.", "سحبت طلبها.",
            "The product has been withdrawn.", "تم سحب المنتج.",
            "Troops are withdrawing at dawn.", "القوات تنسحب عند الفجر."
        ),
        IrregularVerbSpec("arise", "arises", "arose", "arisen", "arising", "يَنْشَأُ / يَظْهَرُ", "نَشَأَ", "نَاشِئ", exV1 = "Problems often arise unexpectedly.", exV1Ar = "تنشأ المشكلات غالباً بشكل غير متوقع.", exV2 = "A dispute arose over the border.", exV2Ar = "نشأ نزاع حول الحدود."),
        IrregularVerbSpec("awake", "awakes", "awoke", "awoken", "awaking", "يَسْتَيْقِظُ", "اِسْتَيْقَظَ", "مُسْتَيْقِظ", exV1 = "Birds awake at sunrise.", exV1Ar = "تستيقظ الطيور عند شروق الشمس.", exV2 = "He awoke before dawn.", exV2Ar = "استيقظ قبل الفجر."),
        IrregularVerbSpec("bear", "bears", "bore", "borne", "bearing", "يَتَحَمَّلُ / يَحْمِلُ", "تَحَمَّلَ / حَمَلَ", "مَحْمُول / مُتَحَمَّل", exV1 = "She bears great responsibility.", exV1Ar = "تتحمل مسؤولية كبيرة."),
        IrregularVerbSpec("beat", "beats", "beat", "beaten", "beating", "يَهْزِمُ / يَضْرِبُ / يَنْبِضُ", "هَزَمَ / ضَرَبَ", "مَهْزُوم / مَضْرُوب", exV2 = "Our team beat the champions.", exV2Ar = "هزم فريقنا الأبطال."),
        IrregularVerbSpec("bend", "bends", "bent", "bent", "bending", "يَثْنِي / يَنْحَنِي", "ثَنَى / اِنْحَنَى", "مَثْنِيّ", exV2 = "He bent the wire into a circle.", exV2Ar = "ثنى السلك على شكل دائرة."),
        IrregularVerbSpec("bet", "bets", "bet", "bet", "betting", "يُرَاهِنُ", "رَاهَنَ", "مُرَاهَن بِهِ"),
        IrregularVerbSpec("bid", "bids", "bid", "bid", "bidding", "يُزَايِدُ / يَعْرِضُ", "زَايَدَ / عَرَضَ", "مَعْرُوض"),
        IrregularVerbSpec("bind", "binds", "bound", "bound", "binding", "يَرْبِطُ / يُلْزِمُ", "رَبَطَ / أَلْزَمَ", "مَرْبُوط / مُلْزَم"),
        IrregularVerbSpec("bite", "bites", "bit", "bitten", "biting", "يَعَضُّ", "عَضَّ", "مَعْضُوض", exV2 = "The dog bit the stick.", exV2Ar = "عض الكلب العصا."),
        IrregularVerbSpec("bleed", "bleeds", "bled", "bled", "bleeding", "يَنْزِفُ", "نَزَفَ", "مَنْزُوف"),
        IrregularVerbSpec("blow", "blows", "blew", "blown", "blowing", "يَهُبُّ / يَنْفُخُ", "هَبَّ / نَفَخَ", "مَنْفُوخ", exV2 = "A cold wind blew all night.", exV2Ar = "هبت رياح باردة طوال الليل."),
        IrregularVerbSpec("breed", "breeds", "bred", "bred", "breeding", "يُرَبِّي / يَتَكَاثَرُ", "رَبَّى", "مُرَبًّى"),
        IrregularVerbSpec("broadcast", "broadcasts", "broadcast", "broadcast", "broadcasting", "يَبُثُّ / يُذِيعُ", "بَثَّ / أَذَاعَ", "مَبْثُوث / مُذَاع"),
        IrregularVerbSpec("build", "builds", "built", "built", "building", "يَبْنِي", "بَنَى", "مَبْنِيّ", exV1 = "They build bridges.", exV1Ar = "يبنون الجسور.", exV2 = "They built a new school.", exV2Ar = "بنوا مدرسة جديدة."),
        IrregularVerbSpec("burn", "burns", "burned / burnt", "burned / burnt", "burning", "يَحْرِقُ / يَحْتَرِقُ", "أَحْرَقَ / اِحْتَرَقَ", "مَحْرُوق"),
        IrregularVerbSpec("burst", "bursts", "burst", "burst", "bursting", "يَنْفَجِرُ", "اِنْفَجَرَ", "مُنْفَجِر"),
        IrregularVerbSpec("cast", "casts", "cast", "cast", "casting", "يُلْقِي / يَصُبُّ", "أَلْقَى / صَبَّ", "مُلْقًى / مَصْبُوب"),
        IrregularVerbSpec("choose", "chooses", "chose", "chosen", "choosing", "يَخْتَارُ", "اِخْتَارَ", "مُخْتَار", exV2 = "She chose the blue dress.", exV2Ar = "اختارت الفستان الأزرق."),
        IrregularVerbSpec("cling", "clings", "clung", "clung", "clinging", "يَتَمَسَّكُ / يَتَعَلَّقُ", "تَمَسَّكَ", "مُتَمَسِّك"),
        IrregularVerbSpec("cost", "costs", "cost", "cost", "costing", "يُكَلِّفُ", "كَلَّفَ", "مُكَلِّف"),
        IrregularVerbSpec("creep", "creeps", "crept", "crept", "creeping", "يَزْحَفُ / يَتَسَلَّلُ", "زَحَفَ", "زَاحِف"),
        IrregularVerbSpec("deal", "deals", "dealt", "dealt", "dealing", "يَتَعَامَلُ / يُوَزِّعُ", "تَعَامَلَ", "مُتَعَامَل مَعَهُ"),
        IrregularVerbSpec("dig", "digs", "dug", "dug", "digging", "يَحْفِرُ", "حَفَرَ", "مَحْفُور"),
        IrregularVerbSpec("draw", "draws", "drew", "drawn", "drawing", "يَرْسُمُ / يَسْحَبُ", "رَسَمَ / سَحَبَ", "مَرْسُوم / مَسْحُوب", exV2 = "He drew a map on paper.", exV2Ar = "رسم خريطة على الورق."),
        IrregularVerbSpec("dream", "dreams", "dreamed / dreamt", "dreamed / dreamt", "dreaming", "يَحْلُمُ", "حَلَمَ", "مَحْلُوم بِهِ"),
        IrregularVerbSpec("feed", "feeds", "fed", "fed", "feeding", "يُطْعِمُ / يَتَغَذَّى", "أَطْعَمَ", "مُطْعَم", exV1 = "Parents feed their children.", exV1Ar = "يطعم الآباء أطفالهم."),
        IrregularVerbSpec("fight", "fights", "fought", "fought", "fighting", "يُقَاتِلُ / يُكَافِحُ", "قَاتَلَ / كَافَحَ", "مُقَاتَل"),
        IrregularVerbSpec("flee", "flees", "fled", "fled", "fleeing", "يَفِرُّ / يَهْرُبُ", "فَرَّ / هَرَبَ", "فَارّ"),
        IrregularVerbSpec("fling", "flings", "flung", "flung", "flinging", "يَقْذِفُ / يَرْمِي", "قَذَفَ", "مَقْذُوف"),
        IrregularVerbSpec("fly", "flies", "flew", "flown", "flying", "يَطِيرُ", "طَارَ", "مَحْلَّق بِهِ", exV2 = "The birds flew south.", exV2Ar = "طارت الطيور جنوباً."),
        IrregularVerbSpec("forbid", "forbids", "forbade", "forbidden", "forbidding", "يَمْنَعُ / يُحَرِّمُ", "مَنَعَ / حَرَّمَ", "مَمْنُوع / مُحَرَّم"),
        IrregularVerbSpec("freeze", "freezes", "froze", "frozen", "freezing", "يَتَجَمَّدُ / يُجَمِّدُ", "تَجَمَّدَ / جَمَّدَ", "مُجَمَّد", exV3 = "The lake is frozen solid.", exV3Ar = "البحيرة متجمدة تماماً."),
        IrregularVerbSpec("grind", "grinds", "ground", "ground", "grinding", "يَطْحَنُ", "طَحَنَ", "مَطْحُون"),
        IrregularVerbSpec("grow", "grows", "grew", "grown", "growing", "يَنْمُو / يَزْرَعُ", "نَمَا / زَرَعَ", "نَامٍ / مَزْرُوع", exV1 = "Plants grow toward sunlight.", exV1Ar = "تنمو النباتات نحو ضوء الشمس."),
        IrregularVerbSpec("hang", "hangs", "hung", "hung", "hanging", "يُعَلِّقُ", "عَلَّقَ", "مُعَلَّق"),
        IrregularVerbSpec("hear", "hears", "heard", "heard", "hearing", "يَسْمَعُ", "سَمِعَ", "مَسْمُوع", exV2 = "I heard a strange sound.", exV2Ar = "سمعت صوتاً غريباً."),
        IrregularVerbSpec("hide", "hides", "hid", "hidden", "hiding", "يُخْفِي / يَخْتَبِئُ", "أَخْفَى / اِخْتَبَأَ", "مَخْفِيّ", exV3 = "The key was hidden under the mat.", exV3Ar = "كان المفتاح مخبأً تحت السجادة."),
        IrregularVerbSpec("hit", "hits", "hit", "hit", "hitting", "يَضْرِبُ / يُصِيبُ", "ضَرَبَ / أَصَابَ", "مَضْرُوب / مُصَاب"),
        IrregularVerbSpec("hold", "holds", "held", "held", "holding", "يُمْسِكُ / يَعْقِدُ", "أَمْسَكَ / عَقَدَ", "مَمْسُوك / مَعْقُود"),
        IrregularVerbSpec("hurt", "hurts", "hurt", "hurt", "hurting", "يُؤْلِمُ / يُؤْذِي", "آلَمَ / آذَى", "مُؤْلَم / مُتَأَذٍّ"),
        IrregularVerbSpec("kneel", "kneels", "knelt", "knelt", "kneeling", "يَرْكَعُ / يَجْثُو", "رَكَعَ / جَثَا", "رَاكِع"),
        IrregularVerbSpec("knit", "knits", "knit", "knit", "knitting", "يَحِيكُ / يَنْسُجُ", "حَاكَ", "مَحِيك"),
        IrregularVerbSpec("lay", "lays", "laid", "laid", "laying", "يَضَعُ / يَبْسُطُ", "وَضَعَ", "مَوْضُوع"),
        IrregularVerbSpec("lead", "leads", "led", "led", "leading", "يَقُودُ / يُؤَدِّي", "قَادَ", "مَقُود", exV2 = "She led the research team.", exV2Ar = "قادت فريق البحث."),
        IrregularVerbSpec("lean", "leans", "leaned / leant", "leaned / leant", "leaning", "يَمِيلُ / يَتَّكِئُ", "مَالَ / اِتَّكَأَ", "مَائِل"),
        IrregularVerbSpec("leap", "leaps", "leaped / leapt", "leaped / leapt", "leaping", "يَقْفِزُ / يَثِبُ", "قَفَزَ", "قَافِز"),
        IrregularVerbSpec("learn", "learns", "learned / learnt", "learned / learnt", "learning", "يَتَعَلَّمُ", "تَعَلَّمَ", "مُتَعَلَّم"),
        IrregularVerbSpec("lend", "lends", "lent", "lent", "lending", "يُقْرِضُ / يُعِيرُ", "أَقْرَضَ / أَعَارَ", "مُقْرَض / مُعَار"),
        IrregularVerbSpec("let", "lets", "let", "let", "letting", "يَدَعُ / يَسْمَحُ", "تَرَكَ / سَمَحَ", "مَسْمُوح"),
        IrregularVerbSpec("lie", "lies", "lay", "lain", "lying", "يَسْتَلْقِي / يَقَعُ", "اِسْتَلْقَى", "مُسْتَلْقٍ"),
        IrregularVerbSpec("light", "lights", "lit", "lit", "lighting", "يُضِيءُ / يُشْعِلُ", "أَضَاءَ / أَشْعَلَ", "مُضَاء / مُشْعَل"),
        IrregularVerbSpec("mean", "means", "meant", "meant", "meaning", "يَعْنِي / يَقْصِدُ", "عَنَى / قَصَدَ", "مَقْصُود"),
        IrregularVerbSpec("mistake", "mistakes", "mistook", "mistaken", "mistaking", "يُخْطِئُ / يَلْتَبِسُ عَلَيْهِ", "أَخْطَأَ", "مُخْطِئ"),
        IrregularVerbSpec("overcome", "overcomes", "overcame", "overcome", "overcoming", "يَتَغَلَّبُ عَلَى", "تَغَلَّبَ عَلَى", "مُتَغَلَّب عَلَيْهِ"),
        IrregularVerbSpec("overtake", "overtakes", "overtook", "overtaken", "overtaking", "يَتَجَاوَزُ / يَسْبِقُ", "تَجَاوَزَ", "مُتَجَاوَز"),
        IrregularVerbSpec("quit", "quits", "quit", "quit", "quitting", "يَتْرُكُ / يَسْتَقِيلُ / يَتَوَقَّفُ", "تَرَكَ / اِسْتَقَالَ", "مَتْرُوك"),
        IrregularVerbSpec("ride", "rides", "rode", "ridden", "riding", "يَرْكَبُ", "رَكِبَ", "مَرْكُوب", exV2 = "They rode horses across the valley.", exV2Ar = "ركبوا الخيول عبر الوادي."),
        IrregularVerbSpec("ring", "rings", "rang", "rung", "ringing", "يَرِنُّ / يَتَّصِلُ", "رَنَّ", "مَرْنُون", exV2 = "The phone rang three times.", exV2Ar = "رنّ الهاتف ثلاث مرات."),
        IrregularVerbSpec("rise", "rises", "rose", "risen", "rising", "يَرْتَفِعُ / يَشْرُقُ", "اِرْتَفَعَ / أَشْرَقَ", "مُرْتَفِع", exV1 = "The sun rises in the east.", exV1Ar = "تشرق الشمس من الشرق."),
        IrregularVerbSpec("seek", "seeks", "sought", "sought", "seeking", "يَسْعَى / يَبْحَثُ عَنْ", "سَعَى / بَحَثَ", "مَنْشُود"),
        IrregularVerbSpec("sell", "sells", "sold", "sold", "selling", "يَبِيعُ", "بَاعَ", "مَبِيع", exV2 = "She sold her old bicycle.", exV2Ar = "باعت دراجتها القديمة."),
        IrregularVerbSpec("set", "sets", "set", "set", "setting", "يَضَعُ / يَضْبِطُ / تَغْرُبُ", "وَضَعَ / ضَبَطَ", "مَضْبُوط / مَوْضُوع"),
        IrregularVerbSpec("sew", "sews", "sewed", "sewn", "sewing", "يَخِيطُ", "خَاطَ", "مَخِيط"),
        IrregularVerbSpec("shake", "shakes", "shook", "shaken", "shaking", "يَهُزُّ / يَرْتَجِفُ", "هَزَّ / اِرْتَجَفَ", "مَهْزُوز", exV2 = "They shook hands warmly.", exV2Ar = "تصافحا بحرارة."),
        IrregularVerbSpec("shine", "shines", "shone", "shone", "shining", "يُشْرِقُ / يَلْمَعُ", "أَشْرَقَ / لَمَعَ", "مُشْرِق / لَامِع"),
        IrregularVerbSpec("shoot", "shoots", "shot", "shot", "shooting", "يُطْلِقُ النَّارَ / يُصَوِّرُ / يُسَدِّدُ", "أَطْلَقَ / صَوَّرَ", "مُصَوَّر / مُصَاب"),
        IrregularVerbSpec("show", "shows", "showed", "shown", "showing", "يُظْهِرُ / يَعْرِضُ", "أَظْهَرَ / عَرَضَ", "مَعْرُوض", exV3 = "The results were shown on screen.", exV3Ar = "عُرضت النتائج على الشاشة."),
        IrregularVerbSpec("shrink", "shrinks", "shrank", "shrunk", "shrinking", "يَنْكَمِشُ / يَتَقَلَّصُ", "اِنْكَمَشَ", "مُنْكَمِش"),
        IrregularVerbSpec("shut", "shuts", "shut", "shut", "shutting", "يُغْلِقُ", "أَغْلَقَ", "مُغْلَق"),
        IrregularVerbSpec("sing", "sings", "sang", "sung", "singing", "يُغَنِّي", "غَنَّى", "مُغَنًّى", exV2 = "The choir sang beautifully.", exV2Ar = "غنّت الجوقة بشكل رائع."),
        IrregularVerbSpec("sink", "sinks", "sank", "sunk", "sinking", "يَغْرَقُ / يَغُوصُ", "غَرِقَ / غَاصَ", "غَارِق / مَغْمُور"),
        IrregularVerbSpec("slide", "slides", "slid", "slid", "sliding", "يَنْزَلِقُ", "اِنْزَلَقَ", "مُنْزَلِق"),
        IrregularVerbSpec("sling", "slings", "slung", "slung", "slinging", "يَرْمِي / يُعَلِّقُ", "رَمَى", "مَرْمِيّ"),
        IrregularVerbSpec("smell", "smells", "smelled / smelt", "smelled / smelt", "smelling", "يَشُمُّ / تَفُوحُ رَائِحَتُهُ", "شَمَّ", "مَشْمُوم"),
        IrregularVerbSpec("sow", "sows", "sowed", "sown", "sowing", "يَبْذُرُ / يَزْرَعُ", "بَذَرَ", "مَبْذُور"),
        IrregularVerbSpec("speed", "speeds", "sped", "sped", "speeding", "يُسْرِعُ", "أَسْرَعَ", "مُسْرِع"),
        IrregularVerbSpec("spell", "spells", "spelled / spelt", "spelled / spelt", "spelling", "يَتَهَجَّى", "تَهَجَّى", "مُتَهَجًّى"),
        IrregularVerbSpec("spend", "spends", "spent", "spent", "spending", "يُنْفِقُ / يَقْضِي", "أَنْفَقَ / قَضَى", "مُنْفَق / مَقْضِيّ", exV2 = "We spent the weekend by the sea.", exV2Ar = "قضينا عطلة نهاية الأسبوع عند البحر."),
        IrregularVerbSpec("spill", "spills", "spilled / spilt", "spilled / spilt", "spilling", "يَسْكُبُ", "سَكَبَ", "مَسْكُوب"),
        IrregularVerbSpec("spin", "spins", "spun", "spun", "spinning", "يَدُورُ / يَغْزِلُ", "دَارَ / غَزَلَ", "مَغْزُول"),
        IrregularVerbSpec("spit", "spits", "spat", "spat", "spitting", "يَبْصُقُ", "بَصَقَ", "مَبْصُوق"),
        IrregularVerbSpec("split", "splits", "split", "split", "splitting", "يَنْقَسِمُ / يَقْسِمُ", "قَسَمَ / اِنْقَسَمَ", "مَقْسُوم / مُنْقَسِم"),
        IrregularVerbSpec("spoil", "spoils", "spoiled / spoilt", "spoiled / spoilt", "spoiling", "يُفْسِدُ / يَدْلَعُ", "أَفْسَدَ", "فَاسِد / مُدَلَّل"),
        IrregularVerbSpec("spread", "spreads", "spread", "spread", "spreading", "يَنْتَشِرُ / يَنْشُرُ", "اِنْتَشَرَ / نَشَرَ", "مُنْتَشِر"),
        IrregularVerbSpec("spring", "springs", "sprang", "sprung", "springing", "يَقْفِزُ / يَنْبُعُ", "قَفَزَ / نَبَعَ", "نَابِع"),
        IrregularVerbSpec("steal", "steals", "stole", "stolen", "stealing", "يَسْرِقُ", "سَرَقَ", "مَسْرُوق", exV3 = "My bike was stolen yesterday.", exV3Ar = "سُرقت دراجتي أمس."),
        IrregularVerbSpec("stick", "sticks", "stuck", "stuck", "sticking", "يَلْتَصِقُ / يُلْصِقُ", "أَلْصَقَ / اِلْتَصَقَ", "مُلْصَق / عَالِق"),
        IrregularVerbSpec("sting", "stings", "stung", "stung", "stinging", "يَلْسَعُ / يَلْدَغُ", "لَسَعَ / لَدَغَ", "مَلْسُوع"),
        IrregularVerbSpec("stink", "stinks", "stank", "stunk", "stinking", "تَفُوحُ مِنْهُ رَائِحَةٌ كَرِيهَةٌ", "أَنْتَنَ", "مُنْتِن"),
        IrregularVerbSpec("stride", "strides", "strode", "stridden", "striding", "يَخْطُو بِخُطًى وَاسِعَةٍ", "خَطَا", "خَاطٍ"),
        IrregularVerbSpec("strike", "strikes", "struck", "struck", "striking", "يَضْرِبُ / يُضْرِبُ", "ضَرَبَ", "مَضْرُوب"),
        IrregularVerbSpec("string", "strings", "strung", "strung", "stringing", "يُنْظِمُ فِي خَيْطٍ", "نَظَمَ", "مَنْظُوم"),
        IrregularVerbSpec("strive", "strives", "strove", "striven", "striving", "يَسْعَى جَاهِداً", "سَعَى / جَاهَدَ", "مُسْعًى إِلَيْهِ"),
        IrregularVerbSpec("swear", "swears", "swore", "sworn", "swearing", "يُقْسِمُ / يَحْلِفُ", "أَقْسَمَ / حَلَفَ", "مَحْلُوف"),
        IrregularVerbSpec("sweep", "sweeps", "swept", "swept", "sweeping", "يَكْنُسُ / يَجْتَاحُ", "كَنَسَ / اِجْتَاحَ", "مَكْنُوس"),
        IrregularVerbSpec("swell", "swells", "swelled", "swollen", "swelling", "يَتَوَرَّمُ / يَنْتَفِخُ", "تَوَرَّمَ", "مُتَوَرِّم"),
        IrregularVerbSpec("swing", "swings", "swung", "swung", "swinging", "يَتَأَرْجَحُ", "تَأَرْجَحَ", "مُتَأَرْجِح"),
        IrregularVerbSpec("tear", "tears", "tore", "torn", "tearing", "يُمَزِّقُ / يَتَمَزَّقُ", "مَزَّقَ", "مُمَزَّق"),
        IrregularVerbSpec("throw", "throws", "threw", "thrown", "throwing", "يَرْمِي / يُلْقِي", "رَمَى / أَلْقَى", "مَرْمِيّ", exV2 = "He threw the ball across the field.", exV2Ar = "رمى الكرة عبر الملعب."),
        IrregularVerbSpec("thrust", "thrusts", "thrust", "thrust", "thrusting", "يَدْفَعُ بِقُوَّةٍ", "دَفَعَ", "مَدْفُوع"),
        IrregularVerbSpec("tread", "treads", "trod", "trodden", "treading", "يَطَأُ / يَدُوسُ", "وَطِئَ / دَاسَ", "مَدُوس"),
        IrregularVerbSpec("undergo", "undergoes", "underwent", "undergone", "undergoing", "يَخْضَعُ لِـ / يَمُرُّ بِـ", "خَضَعَ لِـ", "خَاضِع لِـ"),
        IrregularVerbSpec("wake", "wakes", "woke", "woken", "waking", "يَسْتَيْقِظُ / يُوقِظُ", "اِسْتَيْقَظَ / أَيْقَظَ", "مُسْتَيْقِظ"),
        IrregularVerbSpec("wear", "wears", "wore", "worn", "wearing", "يَرْتَدِي / يَلْبَسُ", "اِرْتَدَى / لَبِسَ", "مَلْبُوس / بَالٍ", exV2 = "She wore a warm coat.", exV2Ar = "ارتدت معطفاً دافئاً."),
        IrregularVerbSpec("weave", "weaves", "wove", "woven", "weaving", "يَنْسُجُ / يَحِيكُ", "نَسَجَ", "مَنْسُوج"),
        IrregularVerbSpec("wed", "weds", "wed", "wed", "wedding", "يَتَزَوَّجُ / يُزَوِّجُ", "تَزَوَّجَ", "مُتَزَوِّج"),
        IrregularVerbSpec("weep", "weeps", "wept", "wept", "weeping", "يَبْكِي", "بَكَى", "مَبْكِيّ عَلَيْهِ"),
        IrregularVerbSpec("wet", "wets", "wet", "wet", "wetting", "يُبَلِّلُ", "بَلَّلَ", "مُبَلَّل"),
        IrregularVerbSpec("wind", "winds", "wound", "wound", "winding", "يَلُفُّ / يَتَعَرَّجُ", "لَفَّ", "مَلْفُوف"),
        IrregularVerbSpec("wring", "wrings", "wrung", "wrung", "wringing", "يَعْصِرُ / يَلْوِي", "عَصَرَ / لَوَى", "مَعْصُور")
    ).associateBy { it.v1 }

    fun allIrregularBases(): List<String> = irregularSpecs.keys.toList()

    private val derivativeToBaseMap: Map<String, Pair<String, String>> = buildMap {
        irregularSpecs.values.forEach { spec ->
            listOf(spec.v3s, spec.v2, spec.v3, spec.ving).forEach { variant ->
                variant.split('/').map { it.trim().lowercase(Locale.US) }.forEach { form ->
                    if (form.isNotBlank() && form != spec.v1 && !form.contains(' ')) {
                        put(form, spec.v1 to "form of ${spec.v1}")
                    }
                }
            }
        }
    }

    fun generateEnglishVerbForms(
        baseWord: String,
        primaryArabicMeaning: String = ""
    ): List<VerbFormDetail> {
        val lower = baseWord.trim().lowercase(Locale.US)
        if (lower.isBlank() || lower.contains(' ')) return emptyList()

        irregularSpecs[lower]?.let { spec ->
            return listOf(
                VerbFormDetail("Base form (V1)", "المصدر / الفعل المجرد", spec.v1, spec.arV1, "Present simple", spec.exV1, spec.exV1Ar),
                VerbFormDetail("Third person singular", "المفرد الغائب", spec.v3s, spec.arV1, "Present simple", spec.exV3s, spec.exV3sAr),
                VerbFormDetail("Past simple (V2)", "الماضي البسيط", spec.v2, spec.arV2, "Past simple", spec.exV2, spec.exV2Ar),
                VerbFormDetail("Past participle (V3)", "التصريف الثالث", spec.v3, spec.arV3, "Present perfect / Passive", spec.exV3, spec.exV3Ar),
                VerbFormDetail("Present participle (V-ing)", "المضارع المستمر (V-ing)", spec.ving, spec.arV1, "Present continuous", spec.exVing, spec.exVingAr)
            )
        }

        val arGloss = primaryArabicMeaning.trim().ifBlank { "فعل ($lower)" }
        val sForm = when {
            lower.endsWith("s") || lower.endsWith("sh") || lower.endsWith("ch") ||
                lower.endsWith("x") || lower.endsWith("z") || lower.endsWith("o") -> "${lower}es"
            lower.length >= 2 && lower.endsWith("y") && lower[lower.length - 2] !in "aeiou" ->
                "${lower.dropLast(1)}ies"
            else -> "${lower}s"
        }
        val edForm = when {
            lower.endsWith("e") -> "${lower}d"
            lower.length >= 2 && lower.endsWith("y") && lower[lower.length - 2] !in "aeiou" ->
                "${lower.dropLast(1)}ied"
            else -> "${lower}ed"
        }
        val ingForm = when {
            lower.endsWith("ie") -> "${lower.dropLast(2)}ying"
            lower.endsWith("e") && !lower.endsWith("ee") && lower.length > 2 -> "${lower.dropLast(1)}ing"
            else -> "${lower}ing"
        }

        return listOf(
            VerbFormDetail("Base form (V1)", "المصدر / الفعل المجرد", lower, arGloss, "Present simple", "", ""),
            VerbFormDetail("Third person singular", "المفرد الغائب", sForm, arGloss, "Present simple", "", ""),
            VerbFormDetail("Past simple (V2)", "الماضي البسيط", edForm, "$arGloss (ماضٍ)", "Past simple", "", ""),
            VerbFormDetail("Past participle (V3)", "التصريف الثالث", edForm, "$arGloss (اسم مفعول)", "Present perfect / Passive", "", ""),
            VerbFormDetail("Present participle (V-ing)", "المضارع المستمر (V-ing)", ingForm, "$arGloss (مستمر)", "Present continuous", "", "")
        )
    }

    private val curatedArabicVerbs: Map<String, List<VerbFormDetail>> = mapOf(
        "كتب" to listOf(
            VerbFormDetail("Past", "الماضي", "كَتَبَ", "wrote", "Past simple", "كَتَبَ الطالبُ الدرسَ.", "The student wrote the lesson."),
            VerbFormDetail("Present", "المضارع", "يَكْتُبُ", "writes", "Present simple", "يَكْتُبُ رسالةً كلَّ أسبوع.", "He writes a letter every week."),
            VerbFormDetail("Imperative", "الأمر", "اُكْتُبْ", "write!", "Imperative", "اُكْتُبْ بخطٍ واضح.", "Write clearly."),
            VerbFormDetail("Masdar", "المصدر", "كِتَابَة", "writing", "Verbal Noun", "القراءةُ والكِتَابَةُ أساسُ العلم.", "Reading and writing are the foundation of knowledge."),
            VerbFormDetail("Active participle", "اسم الفاعل", "كَاتِب", "writer", "Participle", "هذا كَاتِبٌ مشهور.", "This is a famous writer."),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَكْتُوب", "written", "Participle", "العنوانُ مَكْتُوبٌ على الظرف.", "The address is written on the envelope.")
        ),
        "قرا" to listOf(
            VerbFormDetail("Past", "الماضي", "قَرَأَ", "read (past)", "Past simple", "قَرَأَ الكتابَ كله.", "He read the entire book."),
            VerbFormDetail("Present", "المضارع", "يَقْرَأُ", "reads", "Present simple", "يَقْرَأُ الصحيفةَ صباحاً.", "He reads the newspaper in the morning."),
            VerbFormDetail("Imperative", "الأمر", "اِقْرَأْ", "read!", "Imperative", "اِقْرَأِ السؤالَ جيداً.", "Read the question carefully."),
            VerbFormDetail("Masdar", "المصدر", "قِرَاءَة", "reading", "Verbal Noun", "القِرَاءَةُ تُنَمِّي العقلَ.", "Reading develops the mind."),
            VerbFormDetail("Active participle", "اسم الفاعل", "قَارِئ", "reader", "Participle", "هو قَارِئٌ نَهِم.", "He is an avid reader."),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَقْرُوء", "readable / read", "Participle", "الخطُّ واضحٌ ومَقْرُوء.", "The handwriting is clear and legible.")
        ),
        "ذهب" to listOf(
            VerbFormDetail("Past", "الماضي", "ذَهَبَ", "went", "Past simple", "ذَهَبَ إلى المدرسةِ مبكراً.", "He went to school early."),
            VerbFormDetail("Present", "المضارع", "يَذْهَبُ", "goes", "Present simple", "يَذْهَبُ بالقطار.", "He goes by train."),
            VerbFormDetail("Imperative", "الأمر", "اِذْهَبْ", "go!", "Imperative", "اِذْهَبْ الآن.", "Go now."),
            VerbFormDetail("Masdar", "المصدر", "ذَهَاب", "going", "Verbal Noun", "تذكرةُ ذَهَابٍ وعودة.", "A round-trip ticket."),
            VerbFormDetail("Active participle", "اسم الفاعل", "ذَاهِب", "going", "Participle", "أنا ذَاهِبٌ إلى العمل.", "I am going to work."),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَذْهُوب", "gone to", "Participle", "هذا مكانٌ مَذْهُوبٌ إليه.", "This is a frequented place.")
        ),
        "اكل" to listOf(
            VerbFormDetail("Past", "الماضي", "أَكَلَ", "ate", "Past simple", "أَكَلَ الطعامَ الصحي.", "He ate healthy food."),
            VerbFormDetail("Present", "المضارع", "يَأْكُلُ", "eats", "Present simple", "يَأْكُلُ الفاكهةَ يومياً.", "He eats fruit daily."),
            VerbFormDetail("Imperative", "الأمر", "كُلْ", "eat!", "Imperative", "كُلْ بهدوء.", "Eat calmly."),
            VerbFormDetail("Masdar", "المصدر", "أَكْل", "eating", "Verbal Noun", "الأَكْلُ المتوازنُ مفيد.", "Balanced eating is beneficial."),
            VerbFormDetail("Active participle", "اسم الفاعل", "آكِل", "eater / eating", "Participle", "هو آكِلٌ للطعامِ الصحي.", "He is an eater of healthy food."),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَأْكُول", "eaten / edible", "Participle", "الطعامُ مَأْكُول.", "The food has been eaten.")
        ),
        "فهم" to listOf(
            VerbFormDetail("Past", "الماضي", "فَهِمَ", "understood", "Past simple", "فَهِمَ الدرسَ سريعاً.", "He understood the lesson quickly."),
            VerbFormDetail("Present", "المضارع", "يَفْهَمُ", "understands", "Present simple", "يَفْهَمُ القواعدَ جيداً.", "He understands the rules well."),
            VerbFormDetail("Imperative", "الأمر", "اِفْهَمْ", "understand!", "Imperative", "اِفْهَمِ المعنى قبل الحفظ.", "Understand the meaning before memorizing."),
            VerbFormDetail("Masdar", "المصدر", "فَهْم", "understanding", "Verbal Noun", "الفَهْمُ العميقُ مهم.", "Deep understanding is important."),
            VerbFormDetail("Active participle", "اسم الفاعل", "فَاهِم", "understanding", "Participle", "أنا فَاهِمٌ كلامَك.", "I understand what you are saying."),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَفْهُوم", "understood", "Participle", "هذا الشرحُ مَفْهُومٌ جداً.", "This explanation is very clear.")
        ),
        "علم" to listOf(
            VerbFormDetail("Past", "الماضي", "عَلِمَ", "knew", "Past simple", "عَلِمَ بالخبرِ أمس.", "He learned of the news yesterday."),
            VerbFormDetail("Present", "المضارع", "يَعْلَمُ", "knows", "Present simple", "يَعْلَمُ الحقيقةَ.", "He knows the truth."),
            VerbFormDetail("Imperative", "الأمر", "اِعْلَمْ", "know!", "Imperative", "اِعْلَمْ أنَّ الصبرَ مفتاحُ الفرج.", "Know that patience is key."),
            VerbFormDetail("Masdar", "المصدر", "عِلْم", "knowledge", "Verbal Noun", "العِلْمُ نور.", "Knowledge is light."),
            VerbFormDetail("Active participle", "اسم الفاعل", "عَالِم", "scholar / knowing", "Participle", "هو عَالِمٌ جليل.", "He is a distinguished scholar."),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَعْلُوم", "known", "Participle", "هذا الأمرُ مَعْلُوم.", "This matter is known.")
        ),
        "عمل" to listOf(
            VerbFormDetail("Past", "الماضي", "عَمِلَ", "worked", "Past simple", "عَمِلَ بجدٍ طوالَ اليوم.", "He worked hard all day."),
            VerbFormDetail("Present", "المضارع", "يَعْمَلُ", "works", "Present simple", "يَعْمَلُ في شركةٍ كبرى.", "He works at a major company."),
            VerbFormDetail("Imperative", "الأمر", "اِعْمَلْ", "work!", "Imperative", "اِعْمَلْ بإخلاص.", "Work sincerely."),
            VerbFormDetail("Masdar", "المصدر", "عَمَل", "work", "Verbal Noun", "العَمَلُ الجادُ يُثمر.", "Hard work bears fruit."),
            VerbFormDetail("Active participle", "اسم الفاعل", "عَامِل", "worker", "Participle", "هذا عَامِلٌ ماهر.", "This is a skilled worker."),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَعْمُول", "made / done", "Participle", "هذا عملٌ مَعْمُولٌ بإتقان.", "This is work done well.")
        ),
        "قال" to listOf(
            VerbFormDetail("Past", "الماضي", "قَالَ", "said", "Past simple", "قَالَ الحقيقةَ بوضوح.", "He said the truth clearly."),
            VerbFormDetail("Present", "المضارع", "يَقُولُ", "says", "Present simple", "يَقُولُ دائماً الصواب.", "He always says what is right."),
            VerbFormDetail("Imperative", "الأمر", "قُلْ", "say!", "Imperative", "قُلْ خيراً.", "Speak good."),
            VerbFormDetail("Masdar", "المصدر", "قَوْل", "saying", "Verbal Noun", "صَدَقَ القَوْلُ.", "The saying proved true."),
            VerbFormDetail("Active participle", "اسم الفاعل", "قَائِل", "speaker / saying", "Participle", "مَنْ القَائِلُ لهذه العبارة؟", "Who is the speaker of this phrase?"),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَقُول", "said / spoken", "Participle", "هذا كلامٌ مَقُول.", "These are spoken words.")
        ),
        "شرب" to listOf(
            VerbFormDetail("Past", "الماضي", "شَرِبَ", "drank", "Past simple", "شَرِبَ الماءَ الباردَ.", "He drank cold water."),
            VerbFormDetail("Present", "المضارع", "يَشْرَبُ", "drinks", "Present simple", "يَشْرَبُ الشايَ صباحاً.", "He drinks tea in the morning."),
            VerbFormDetail("Imperative", "الأمر", "اِشْرَبْ", "drink!", "Imperative", "اِشْرَبْ ماءً كافياً.", "Drink enough water."),
            VerbFormDetail("Masdar", "المصدر", "شُرْب", "drinking", "Verbal Noun", "شُرْبُ الماءِ ضروريٌّ.", "Drinking water is essential."),
            VerbFormDetail("Active participle", "اسم الفاعل", "شَارِب", "drinker", "Participle", "شَارِبُ القهوةِ مستمتع.", "The coffee drinker is enjoying it."),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَشْرُوب", "drink / beverage", "Participle", "هذا مَشْرُوبٌ منعش.", "This is a refreshing drink.")
        )
    )

    data class ArabicResolvedFormInfo(
        val baseLemma: String,
        val vocalizedForm: String,
        val labelEn: String,
        val labelAr: String,
        val formMeaningEn: String,
        val shortEnglishEquivalents: List<String> = emptyList()
    )

    private val curatedArabicShortEnglish: Map<String, List<String>> = mapOf(
        "اكل" to listOf("eat", "consume", "have a meal", "erode"),
        "كتب" to listOf("write", "compose", "record", "inscribe"),
        "ذهب" to listOf("go", "leave", "depart", "travel"),
        "قرا" to listOf("read", "recite", "study", "peruse"),
        "فهم" to listOf("understand", "comprehend", "grasp", "realize"),
        "علم" to listOf("know", "learn", "be aware", "inform"),
        "عمل" to listOf("work", "do", "make", "operate"),
        "قال" to listOf("say", "speak", "tell", "state"),
        "شرب" to listOf("drink", "sip", "absorb", "imbibe")
    )

    private val curatedArabicInflections: Map<String, ArabicResolvedFormInfo> = mapOf(
        "ياكل" to ArabicResolvedFormInfo("أَكَلَ", "يَأْكُلُ", "Present, third person masculine singular", "المضارع للمفرد الغائب", "eats", curatedArabicShortEnglish["اكل"].orEmpty()),
        "ياكلو" to ArabicResolvedFormInfo("أَكَلَ", "يَأْكُلُونَ", "Present, third person masculine plural", "المضارع لجمع الغائبين", "they eat", curatedArabicShortEnglish["اكل"].orEmpty()),
        "ياكلون" to ArabicResolvedFormInfo("أَكَلَ", "يَأْكُلُونَ", "Present, third person masculine plural", "المضارع لجمع الغائبين", "they eat", curatedArabicShortEnglish["اكل"].orEmpty()),
        "اكلت" to ArabicResolvedFormInfo("أَكَلَ", "أَكَلْتُ", "Past, first/second/third person", "الماضي للمفرد", "ate", curatedArabicShortEnglish["اكل"].orEmpty()),
        "اكلوا" to ArabicResolvedFormInfo("أَكَلَ", "أَكَلُوا", "Past, third person masculine plural", "الماضي لجمع الغائبين", "they ate", curatedArabicShortEnglish["اكل"].orEmpty()),
        "كلي" to ArabicResolvedFormInfo("أَكَلَ", "كُلِي", "Imperative, feminine singular", "الأمر للمفردة المؤنثة", "eat!", curatedArabicShortEnglish["اكل"].orEmpty()),
        "كل" to ArabicResolvedFormInfo("أَكَلَ", "كُلْ", "Imperative, masculine singular", "الأمر للمفرد المذكر", "eat!", curatedArabicShortEnglish["اكل"].orEmpty()),
        "تاكل" to ArabicResolvedFormInfo("أَكَلَ", "تَأْكُلُ", "Present, feminine/second person", "المضارع للمفردة الغائبة", "eats / you eat", curatedArabicShortEnglish["اكل"].orEmpty()),
        "ناكل" to ArabicResolvedFormInfo("أَكَلَ", "نَأْكُلُ", "Present, first person plural", "المضارع للمتكلمين", "we eat", curatedArabicShortEnglish["اكل"].orEmpty()),
        "يكتب" to ArabicResolvedFormInfo("كَتَبَ", "يَكْتُبُ", "Present, third person masculine singular", "المضارع للمفرد الغائب", "writes", curatedArabicShortEnglish["كتب"].orEmpty()),
        "كتبوا" to ArabicResolvedFormInfo("كَتَبَ", "كَتَبُوا", "Past, third person masculine plural", "الماضي لجمع الغائبين", "they wrote", curatedArabicShortEnglish["كتب"].orEmpty()),
        "كتبت" to ArabicResolvedFormInfo("كَتَبَ", "كَتَبْتُ", "Past, singular", "الماضي للمفرد", "wrote", curatedArabicShortEnglish["كتب"].orEmpty()),
        "اكتب" to ArabicResolvedFormInfo("كَتَبَ", "اُكْتُبْ", "Imperative, masculine singular", "الأمر للمفرد المذكر", "write!", curatedArabicShortEnglish["كتب"].orEmpty()),
        "يذهب" to ArabicResolvedFormInfo("ذَهَبَ", "يَذْهَبُ", "Present, third person masculine singular", "المضارع للمفرد الغائب", "goes", curatedArabicShortEnglish["ذهب"].orEmpty()),
        "ذهبوا" to ArabicResolvedFormInfo("ذَهَبَ", "ذَهَبُوا", "Past, third person masculine plural", "الماضي لجمع الغائبين", "they went", curatedArabicShortEnglish["ذهب"].orEmpty()),
        "ذهبت" to ArabicResolvedFormInfo("ذَهَبَ", "ذَهَبْتُ", "Past, singular", "الماضي للمفرد", "went", curatedArabicShortEnglish["ذهب"].orEmpty()),
        "اذهب" to ArabicResolvedFormInfo("ذَهَبَ", "اِذْهَبْ", "Imperative, masculine singular", "الأمر للمفرد المذكر", "go!", curatedArabicShortEnglish["ذهب"].orEmpty())
    )

    fun mapArabicGrammaticalLabel(rawLabel: String): Pair<String, String> {
        val low = rawLabel.lowercase(Locale.US)
        return when {
            "imperative" in low && "fem" in low ->
                "Imperative, feminine singular" to "الأمر للمفردة المؤنثة"
            "imperative" in low ->
                "Imperative, masculine singular" to "الأمر للمفرد المذكر"
            ("non-past" in low || "present" in low || "imperfect" in low) && "third" in low && "plural" in low ->
                "Present, third person masculine plural" to "المضارع لجمع الغائبين"
            ("non-past" in low || "present" in low || "imperfect" in low) && "third" in low && "fem" in low ->
                "Present, third person feminine singular" to "المضارع للمفردة الغائبة"
            ("non-past" in low || "present" in low || "imperfect" in low) && "third" in low ->
                "Present, third person masculine singular" to "المضارع للمفرد الغائب"
            ("non-past" in low || "present" in low || "imperfect" in low) && "first" in low && "plural" in low ->
                "Present, first person plural" to "المضارع للمتكلمين"
            ("non-past" in low || "present" in low || "imperfect" in low) ->
                "Present tense verb form" to "الفعل المضارع"
            "past" in low && "third" in low && "plural" in low ->
                "Past, third person masculine plural" to "الماضي لجمع الغائبين"
            "past" in low && "third" in low && "fem" in low ->
                "Past, third person feminine singular" to "الماضي للمفردة الغائبة"
            "past" in low ->
                "Past tense verb form" to "الفعل الماضي"
            "verbal noun" in low || "masdar" in low ->
                "Verbal noun (Masdar)" to "المصدر"
            "active" in low && "participle" in low ->
                "Active participle" to "اسم الفاعل"
            "passive" in low && "participle" in low ->
                "Passive participle" to "اسم المفعول"
            "plural" in low ->
                "Plural form" to "صيغة الجمع"
            else ->
                "Inflected verb form" to "صيغة صرفية"
        }
    }

    fun resolveArabicFormToLemma(arabicQuery: String): ArabicResolvedFormInfo? {
        val norm = ArabicTextUtils.normalizeArabicForMatching(arabicQuery)
        if (norm.isBlank()) return null
        return curatedArabicInflections[norm]
    }

    fun getCuratedArabicShortEquivalents(arabicWord: String): List<String> {
        val norm = ArabicTextUtils.normalizeArabicForMatching(arabicWord)
        return curatedArabicShortEnglish[norm]
            ?: curatedArabicInflections[norm]?.shortEnglishEquivalents
            ?: emptyList()
    }

    fun parseVerbFormsFromJson(arr: org.json.JSONArray?): List<VerbFormDetail> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = ArrayList<VerbFormDetail>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val form = obj.optString("form", "").trim()
            val name = obj.optString("name", "").trim()
            if (form.isEmpty() || name.isEmpty()) continue
            out.add(
                VerbFormDetail(
                    formName = name,
                    formNameArabic = obj.optString("nameAr", "").trim(),
                    wordForm = form,
                    arabicMeaning = obj.optString("meaning", "").trim(),
                    tenseName = obj.optString("tense", "").trim(),
                    exampleSentence = obj.optString("ex", "").trim(),
                    sentenceTranslation = obj.optString("exAr", "").trim()
                )
            )
        }
        return out
    }

    fun generateArabicVerbForms(arabicWord: String): List<VerbFormDetail> {
        val norm = ArabicTextUtils.normalizeArabicForMatching(arabicWord)
        curatedArabicVerbs[norm]?.let { return it }
        val resolved = curatedArabicInflections[norm]
        if (resolved != null) {
            curatedArabicVerbs[ArabicTextUtils.normalizeArabicForMatching(resolved.baseLemma)]?.let { return it }
        }
        return emptyList()
    }

    fun resolveEnglishDerivativeBase(query: String): Pair<String, String>? {
        return derivativeToBaseMap[query.trim().lowercase(Locale.US)]
    }
}
