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
    val exV1: String,
    val exV1Ar: String,
    val exV3s: String,
    val exV3sAr: String,
    val exV2: String,
    val exV2Ar: String,
    val exV3: String,
    val exV3Ar: String,
    val exVing: String,
    val exVingAr: String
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
        )
    ).associateBy { it.v1 }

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
                VerbFormDetail("Present participle (V-ing)", "اسم الفاعل / المستمر", spec.ving, spec.arV1, "Present continuous", spec.exVing, spec.exVingAr)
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
            VerbFormDetail("Base form (V1)", "المصدر / الفعل المجرد", lower, arGloss, "Present simple", "I $lower every day.", "أقوم بذلك ($arGloss) كل يوم."),
            VerbFormDetail("Third person singular", "المفرد الغائب", sForm, arGloss, "Present simple", "He $sForm regularly.", "هو يفعل ذلك ($arGloss) بانتظام."),
            VerbFormDetail("Past simple (V2)", "الماضي البسيط", edForm, "$arGloss (ماضٍ)", "Past simple", "She $edForm yesterday.", "هي فعلت ذلك ($arGloss) أمس."),
            VerbFormDetail("Past participle (V3)", "التصريف الثالث", edForm, "$arGloss (اسم مفعول)", "Present perfect / Passive", "It has been $edForm.", "لقد تم إنجاز ذلك ($arGloss)."),
            VerbFormDetail("Present participle (V-ing)", "اسم الفاعل / المستمر", ingForm, "$arGloss (مستمر)", "Present continuous", "They are $ingForm now.", "هم يفعلون ذلك ($arGloss) الآن.")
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
            VerbFormDetail("Active participle", "اسم الفاعل", "ذَاهِب", "going", "Participle", "أنا ذَاهِبٌ إلى العمل.", "I am going to work.")
        ),
        "اكل" to listOf(
            VerbFormDetail("Past", "الماضي", "أَكَلَ", "ate", "Past simple", "أَكَلَ الطعامَ الصحي.", "He ate healthy food."),
            VerbFormDetail("Present", "المضارع", "يَأْكُلُ", "eats", "Present simple", "يَأْكُلُ الفاكهةَ يومياً.", "He eats fruit daily."),
            VerbFormDetail("Imperative", "الأمر", "كُلْ", "eat!", "Imperative", "كُلْ بهدوء.", "Eat calmly."),
            VerbFormDetail("Masdar", "المصدر", "أَكْل", "eating", "Verbal Noun", "الأَكْلُ المتوازنُ مفيد.", "Balanced eating is beneficial."),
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
            VerbFormDetail("Active participle", "اسم الفاعل", "عَامِل", "worker", "Participle", "هذا عَامِلٌ ماهر.", "This is a skilled worker.")
        ),
        "قال" to listOf(
            VerbFormDetail("Past", "الماضي", "قَالَ", "said", "Past simple", "قَالَ الحقيقةَ بوضوح.", "He said the truth clearly."),
            VerbFormDetail("Present", "المضارع", "يَقُولُ", "says", "Present simple", "يَقُولُ دائماً الصواب.", "He always says what is right."),
            VerbFormDetail("Imperative", "الأمر", "قُلْ", "say!", "Imperative", "قُلْ خيراً.", "Speak good."),
            VerbFormDetail("Masdar", "المصدر", "قَوْل", "saying", "Verbal Noun", "صَدَقَ القَوْلُ.", "The saying proved true."),
            VerbFormDetail("Passive participle", "اسم المفعول", "مَقُول", "said / spoken", "Participle", "هذا كلامٌ مَقُول.", "These are spoken words.")
        )
    )

    fun generateArabicVerbForms(arabicWord: String): List<VerbFormDetail> {
        val norm = ArabicTextUtils.normalizeArabicForMatching(arabicWord)
        return curatedArabicVerbs[norm].orEmpty()
    }

    fun resolveEnglishDerivativeBase(query: String): Pair<String, String>? {
        return derivativeToBaseMap[query.trim().lowercase(Locale.US)]
    }
}
