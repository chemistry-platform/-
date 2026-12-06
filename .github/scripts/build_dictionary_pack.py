#!/usr/bin/env python3
"""
Builds `dictionary-pack.json.gz` (< 80 MB, target 40-60 MB) from free, open linguistic datasets ONLY:
  1. English Frequency List (wordfreq top 60,000 / HermitDave fallback)
  2. Wiktionary via kaikki.org dumps (English, Arabic, Egyptian Arabic, CC BY-SA 4.0)
  3. Princeton WordNet & Open Multilingual WordNet Arabic (omw-1.4 + wn-data-arb.tab)
  4. Tatoeba EN<->AR bilingual sentence pairs (CC BY 2.0 FR)
  5. Optional local Argos Translate (MIT / OPUS-MT CPU) with strict round-trip definition check

Outputs schema v2 compatible with `OfflinePackManager.importPackFromJsonStream`:
{
  "version": 2,
  "generated_at": "...",
  "stats": {...},
  "words": [...],
  "idioms": [...],
  "reverse_ar": [...]
}
"""

import argparse
import bz2
import datetime
import gzip
import io
import json
import os
import re
import sys
import tarfile
import urllib.request
from collections import Counter, defaultdict

TARGET_IDEAL_BYTES = 58 * 1024 * 1024
MAX_PACK_BYTES = 79 * 1024 * 1024  # Strict < 80 MB with safety margin
MAX_TOP_FREQ_WORDS = 60_000
MAX_SENSES_PER_WORD = 14
MAX_EXAMPLES_PER_SENSE = 1
MAX_REVERSE_MATCHES = 24
MAX_MT_SENSES = 12_000
MAX_MT_IDIOMS = 15_000

KAIKKI_EN_URL = "https://kaikki.org/dictionary/English/kaikki.org-dictionary-English.jsonl.gz"
KAIKKI_AR_URL = "https://kaikki.org/dictionary/Arabic/kaikki.org-dictionary-Arabic.jsonl.gz"
KAIKKI_ARZ_URL = "https://kaikki.org/dictionary/Egyptian%20Arabic/kaikki.org-dictionary-EgyptianArabic.jsonl.gz"
FREQ_EN_FULL_URL = "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/en/en_full.txt"
FREQ_EN_50K_URL = "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/en/en_50k.txt"
OMWN_ARB_URL = "https://raw.githubusercontent.com/omwn/omw-data/main/wns/arb/wn-data-arb.tab"
TATOEBA_ENG_URL = "https://downloads.tatoeba.org/exports/per_language/eng/eng_sentences.tsv.bz2"
TATOEBA_ARA_URL = "https://downloads.tatoeba.org/exports/per_language/ara/ara_sentences.tsv.bz2"
TATOEBA_LINKS_URL = "https://downloads.tatoeba.org/exports/links.tar.bz2"

ARABIC_CHAR_RE = re.compile(r"[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]")
ARABIC_TOKEN_RE = re.compile(r"([\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]+)")
ARABIC_DIACRITIC_RE = re.compile(r"[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
ASCII_WORD_RE = re.compile(r"^[a-z][a-z' -]{0,60}$")
CLEAN_FREQ_WORD_RE = re.compile(r"^[a-z][a-z'-]{0,30}$")

PARTICLE_WORDS = {
    "up", "down", "in", "out", "on", "off", "over", "away", "back", "through",
    "into", "onto", "around", "about", "along", "after", "across", "by", "for",
    "from", "to", "with", "at", "of", "forth", "apart", "aside", "under", "upon",
    "granted", "ahead", "aback", "apart", "together",
}

FORM_OF_GLOSS_RE = re.compile(
    r"(?i)^(?:"
    r"third[- ]person singular(?: simple present)?(?: indicative)?|"
    r"simple past(?: tense)?(?: and past participle)?|"
    r"past(?: tense)? and past participle|"
    r"past participle|"
    r"past tense|"
    r"present participle(?: and gerund)?|"
    r"gerund(?: and present participle)?|"
    r"(?:regular |irregular )?plural|"
    r"comparative(?: degree)?|"
    r"superlative(?: degree)?|"
    r"inflection|"
    r"alternative (?:spelling|form|letter case)|"
    r"obsolete spelling|archaic spelling|dated form|misspelling"
    r")\s+(?:form\s+)?of\s+([a-zA-Z][a-zA-Z' -]{0,48}?)(?:[.!?;:,].*)?$"
)

GOLDEN_VERBS_30 = [
    "be", "have", "do", "say", "go", "get", "make", "know", "think", "take",
    "see", "come", "want", "look", "use", "find", "give", "tell", "work", "call",
    "try", "ask", "need", "feel", "become", "leave", "put", "mean", "keep", "eat",
]
GOLDEN_VERBS_SET = set(GOLDEN_VERBS_30)

NOISE_SENSE_TAGS = {
    "archaic", "obsolete", "dated", "historical", "rare",
    "misspelling", "eye-dialect", "eye dialect", "obsolete-form",
    "taxonomic", "translingual", "scientific",
}
PROPER_NOUN_POS = {"name", "proper noun", "proper_noun", "symbol", "character", "punct"}
ARCHAIC_RARE_TAGS = {"archaic", "obsolete", "dated", "rare", "dialectal", "slang", "vulgar", "historical"}
KEPT_REGISTER_TAGS = {
    "formal", "informal", "colloquial", "slang", "dialectal", "egyptian",
    "levantine", "gulf", "us", "uk", "american", "british",
    "literary", "figurative", "idiomatic", "technical",
}

STOPWORDS_EN = {
    "the", "a", "an", "and", "or", "of", "to", "in", "on", "at", "by", "for", "from",
    "with", "as", "is", "are", "was", "were", "be", "been", "being", "have", "has",
    "that", "this", "it", "its", "into", "one", "someone", "something", "somebody",
    "oneself", "usually", "often", "used", "especially", "relating", "person", "thing",
    "act", "state", "quality", "manner",
}

# Comprehensive irregular verb inflections -> base lemma (for folding multi-word phrasal leaks)
IRREGULAR_INFLECTED_TO_BASE = {
    "am": "be", "is": "be", "are": "be", "was": "be", "were": "be", "been": "be", "being": "be",
    "has": "have", "had": "have", "having": "have",
    "does": "do", "did": "do", "done": "do", "doing": "do",
    "says": "say", "said": "say", "saying": "say",
    "goes": "go", "went": "go", "gone": "go", "going": "go",
    "gets": "get", "got": "get", "gotten": "get", "getting": "get",
    "makes": "make", "made": "make", "making": "make",
    "knows": "know", "knew": "know", "known": "know", "knowing": "know",
    "thinks": "think", "thought": "think", "thinking": "think",
    "takes": "take", "took": "take", "taken": "take", "taking": "take",
    "sees": "see", "saw": "see", "seen": "see", "seeing": "see",
    "comes": "come", "came": "come", "coming": "come",
    "wants": "want", "wanted": "want", "wanting": "want",
    "looks": "look", "looked": "look", "looking": "look",
    "uses": "use", "used": "use", "using": "use",
    "finds": "find", "found": "find", "finding": "find",
    "gives": "give", "gave": "give", "given": "give", "giving": "give",
    "tells": "tell", "told": "tell", "telling": "tell",
    "works": "work", "worked": "work", "working": "work",
    "calls": "call", "called": "call", "calling": "call",
    "tries": "try", "tried": "try", "trying": "try",
    "asks": "ask", "asked": "ask", "asking": "ask",
    "needs": "need", "needed": "need", "needing": "need",
    "feels": "feel", "felt": "feel", "feeling": "feel",
    "becomes": "become", "became": "become", "becoming": "become",
    "leaves": "leave", "left": "leave", "leaving": "leave",
    "puts": "put", "putting": "put",
    "means": "mean", "meant": "mean", "meaning": "mean",
    "keeps": "keep", "kept": "keep", "keeping": "keep",
    "eats": "eat", "ate": "eat", "eaten": "eat", "eating": "eat",
    "runs": "run", "ran": "run", "running": "run",
    "writes": "write", "wrote": "write", "written": "write", "writing": "write",
    "breaks": "break", "broke": "break", "broken": "break", "breaking": "break",
    "speaks": "speak", "spoke": "speak", "spoken": "speak", "speaking": "speak",
    "drives": "drive", "drove": "drive", "driven": "drive", "driving": "drive",
    "chooses": "choose", "chose": "choose", "chosen": "choose", "choosing": "choose",
    "falls": "fall", "fell": "fall", "fallen": "fall", "falling": "fall",
    "steals": "steal", "stole": "steal", "stolen": "steal", "stealing": "steal",
    "throws": "throw", "threw": "throw", "thrown": "throw", "throwing": "throw",
    "grows": "grow", "grew": "grow", "grown": "grow", "growing": "grow",
    "shows": "show", "showed": "show", "shown": "show", "showing": "show",
    "blows": "blow", "blew": "blow", "blown": "blow", "blowing": "blow",
    "draws": "draw", "drew": "draw", "drawn": "draw", "drawing": "draw",
    "wears": "wear", "wore": "wear", "worn": "wear", "wearing": "wear",
    "tears": "tear", "tore": "tear", "torn": "tear", "tearing": "tear",
    "bears": "bear", "bore": "bear", "borne": "bear", "bearing": "bear",
    "swears": "swear", "swore": "swear", "sworn": "swear", "swearing": "swear",
    "forgets": "forget", "forgot": "forget", "forgotten": "forget", "forgetting": "forget",
    "hides": "hide", "hid": "hide", "hidden": "hide", "hiding": "hide",
    "bites": "bite", "bit": "bite", "bitten": "bite", "biting": "bite",
    "rides": "ride", "rode": "ride", "ridden": "ride", "riding": "ride",
    "rises": "rise", "rose": "rise", "risen": "rise", "rising": "rise",
    "shakes": "shake", "shook": "shake", "shaken": "shake", "shaking": "shake",
    "freezes": "freeze", "froze": "freeze", "frozen": "freeze", "freezing": "freeze",
    "wakes": "wake", "woke": "wake", "woken": "wake", "waking": "wake",
    "begins": "begin", "began": "begin", "begun": "begin", "beginning": "begin",
    "drinks": "drink", "drank": "drink", "drunk": "drink", "drinking": "drink",
    "sings": "sing", "sang": "sing", "sung": "sing", "singing": "sing",
    "rings": "ring", "rang": "ring", "rung": "ring", "ringing": "ring",
    "swims": "swim", "swam": "swim", "swum": "swim", "swimming": "swim",
    "sinks": "sink", "sank": "sink", "sunk": "sink", "sinking": "sink",
    "shrinks": "shrink", "shrank": "shrink", "shrunk": "shrink", "shrinking": "shrink",
    "hangs": "hang", "hung": "hang", "hanging": "hang",
    "digs": "dig", "dug": "dig", "digging": "dig",
    "wins": "win", "won": "win", "winning": "win",
    "spins": "spin", "spun": "spin", "spinning": "spin",
    "sticks": "stick", "stuck": "stick", "sticking": "stick",
    "strikes": "strike", "struck": "strike", "striking": "strike",
    "brings": "bring", "brought": "bring", "bringing": "bring",
    "buys": "buy", "bought": "buy", "buying": "buy",
    "catches": "catch", "caught": "catch", "catching": "catch",
    "fights": "fight", "fought": "fight", "fighting": "fight",
    "seeks": "seek", "sought": "seek", "seeking": "seek",
    "teaches": "teach", "taught": "teach", "teaching": "teach",
    "holds": "hold", "held": "hold", "holding": "hold",
    "loses": "lose", "lost": "lose", "losing": "lose",
    "meets": "meet", "met": "meet", "meeting": "meet",
    "pays": "pay", "paid": "pay", "paying": "pay",
    "sells": "sell", "sold": "sell", "selling": "sell",
    "sends": "send", "sent": "send", "sending": "send",
    "sleeps": "sleep", "slept": "sleep", "sleeping": "sleep",
    "spends": "spend", "spent": "spend", "spending": "spend",
    "stands": "stand", "stood": "stand", "standing": "stand",
    "leads": "lead", "led": "lead", "leading": "lead",
    "feeds": "feed", "fed": "feed", "feeding": "feed",
    "bleeds": "bleed", "bled": "bleed", "bleeding": "bleed",
    "hears": "hear", "heard": "hear", "hearing": "hear",
    "lights": "light", "lit": "light", "lighting": "light",
    "shoots": "shoot", "shot": "shoot", "shooting": "shoot",
    "sits": "sit", "sat": "sit", "sitting": "sit",
    "bends": "bend", "bent": "bend", "bending": "bend",
    "builds": "build", "built": "build", "building": "build",
    "burns": "burn", "burnt": "burn", "burned": "burn", "burning": "burn",
    "deals": "deal", "dealt": "deal", "dealing": "deal",
    "lends": "lend", "lent": "lend", "lending": "lend",
    "sweeps": "sweep", "swept": "sweep", "sweeping": "sweep",
    "lays": "lay", "laid": "lay", "laying": "lay",
    "slides": "slide", "slid": "slide", "sliding": "slide",
    "winds": "wind", "wound": "wind", "winding": "wind",
    "grinds": "grind", "ground": "grind", "grinding": "grind",
    "divided": "divide", "divides": "divide", "dividing": "divide",
    "shared": "share", "shares": "share", "sharing": "share",
    "heated": "heat", "heats": "heat", "heating": "heat",
    "played": "play", "plays": "play", "playing": "play",
}

NON_INFLECTED_BASE_WORDS = {
    "pass", "press", "dress", "cross", "miss", "kiss", "bless", "guess", "discuss",
    "focus", "bring", "sing", "ring", "wing", "king", "thing", "spring", "sting",
    "swing", "fling", "cling", "string", "feed", "need", "seed", "weed", "breed",
    "heed", "speed", "bleed", "lead", "read", "head", "bed", "shed", "wed",
    "spread", "thread", "tread", "shred", "sled", "good", "bad", "red",
    "used", "tired", "bored", "closed", "open", "short", "long", "hard", "soft",
    "all", "out", "in", "up", "down", "back", "on", "off", "well", "ill", "old", "new",
    "even", "own", "dead", "fast", "last", "first", "best", "worst", "less", "more",
}


# ==============================================================================
# Arabic Normalization & Selective Arabic Diacritizer (Zero Wrong Harakat)
# ==============================================================================

# Unvocalized homographs that map to >= 2 distinct words/POS — NEVER auto-guessed
AMBIGUOUS_AR_SKELETONS = {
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
    "خال", "زعم", "جعل", "اتخذ", "منح", "اعطي", "وهب", "سال", "اجاب",
    "نقل", "ارسل", "بعث", "ترك", "اخذ", "عاش", "مات", "نام", "قام", "طاف",
    "دار", "سار", "عاد", "فاز", "خسر", "نجح", "فشل", "بكي", "ضحك", "غضب",
    "فرح", "حزن", "خاف", "امن", "صدق", "كذب", "سرق", "قتل", "جرح", "عالج",
    "حرر", "سجن", "عاقب", "كافا", "بارك", "لعن", "حرم", "احل", "شرع", "سن",
    "نقد", "مدح", "ذم", "عاب", "لام", "عذر", "غفر", "تاب", "ندم", "رضي",
    "كره", "عشق", "مال", "رغب", "زهد", "قنع", "طمع", "بخل", "جاد", "انفق",
    "بذر", "وزع", "قسم", "ضاعف", "نقص", "زاد", "كمل", "تم", "دار", "طاب",
    "حال", "زمن", "عصر", "لون", "شكل", "صوت", "نور", "طير", "ماء", "بيت",
}

UNAMBIGUOUS_AR_WORDS = {
    # Pronouns, demonstratives & relatives
    "انا": "أَنَا", "أنا": "أَنَا",
    "انت": "أَنْتَ", "أنت": "أَنْتَ",
    "انتما": "أَنْتُمَا", "أنتما": "أَنْتُمَا",
    "انتم": "أَنْتُمْ", "أنتم": "أَنْتُمْ",
    "انتن": "أَنْتُنَّ", "أنتن": "أَنْتُنَّ",
    "نحن": "نَحْنُ", "هو": "هُوَ", "هي": "هِيَ", "هما": "هُمَا", "هم": "هُمْ", "هن": "هُنَّ",
    "هذا": "هَذَا", "هذه": "هَذِهِ", "هؤلاء": "هَؤُلَاءِ",
    "ذلك": "ذَلِكَ", "تلك": "تِلْكَ", "اولئك": "أُولَئِكَ", "أولئك": "أُولَئِكَ",
    "الذي": "الَّذِي", "التي": "الَّتِي", "الذين": "الَّذِينَ",
    "اللواتي": "اللَّوَاتِي", "اللاتي": "اللَّاتِي",
    # Function words, prepositions, particles & adverbs
    "ماذا": "مَاذَا", "لماذا": "لِمَاذَا", "كيف": "كَيْفَ", "متى": "مَتَى",
    "اين": "أَيْنَ", "أين": "أَيْنَ", "هل": "هَلْ", "كم": "كَمْ",
    "في": "فِي", "على": "عَلَى", "الى": "إِلَى", "إلى": "إِلَى",
    "عن": "عَنْ", "مع": "مَعَ", "بين": "بَيْنَ", "عند": "عِنْدَ",
    "منذ": "مُنْذُ", "حتى": "حَتَّى", "نحو": "نَحْوَ", "خلال": "خِلَالَ",
    "امام": "أَمَامَ", "أمام": "أَمَامَ", "خلف": "خَلْفَ", "وراء": "وَرَاءَ",
    "فوق": "فَوْقَ", "تحت": "تَحْتَ", "حول": "حَوْلَ", "ضد": "ضِدَّ",
    "دون": "دُونَ", "بدون": "بِدُونِ", "سوى": "سِوَى", "غير": "غَيْرُ",
    "مثل": "مِثْلَ", "لكن": "لَكِنْ", "ثم": "ثُمَّ", "او": "أَوْ", "أو": "أَوْ",
    "ام": "أَمْ", "أم": "أَمْ", "بل": "بَلْ", "لا": "لَا", "نعم": "نَعَمْ",
    "لم": "لَمْ", "لن": "لَنْ", "قد": "قَدْ", "سوف": "سَوْفَ",
    "اذا": "إِذَا", "إذا": "إِذَا", "ان": "إِنَّ", "إن": "إِنَّ", "أن": "أَنَّ",
    "لان": "لِأَنَّ", "لأن": "لِأَنَّ", "كأن": "كَأَنَّ",
    "ليت": "لَيْتَ", "لعل": "لَعَلَّ", "كي": "كَيْ", "لكي": "لِكَيْ",
    "لو": "لَوْ", "لولا": "لَوْلَا", "كما": "كَمَا", "بينما": "بَيْنَمَا",
    "عندما": "عِنْدَمَا", "حيث": "حَيْثُ", "اذ": "إِذْ", "إذ": "إِذْ",
    "الا": "إِلَّا", "إلا": "إِلَّا", "ألا": "أَلَا", "فقط": "فَقَطْ",
    "ايضا": "أَيْضاً", "أيضا": "أَيْضاً", "جدا": "جِدّاً", "دائما": "دَائِماً",
    "احيانا": "أَحْيَاناً", "أحيانا": "أَحْيَاناً", "غالبا": "غَالِباً",
    "عادة": "عَادَةً", "يوميا": "يَوْمِيّاً", "سريعا": "سَرِيعاً",
    "كثيرا": "كَثِيراً", "قليلا": "قَلِيلاً", "معا": "مَعاً",
    "الان": "الْآنَ", "الآن": "الْآنَ", "امس": "أَمْسِ", "أمس": "أَمْسِ",
    "غدا": "غَداً", "اليوم": "الْيَوْمَ", "هنا": "هُنَا", "هناك": "هُنَاكَ", "هنالك": "هُنَالِكَ",
    "جميع": "جَمِيعُ", "بعض": "بَعْضُ", "كل": "كُلُّ",
    "اكثر": "أَكْثَرُ", "أكثر": "أَكْثَرُ", "اقل": "أَقَلُّ", "أقل": "أَقَلُّ",
    "افضل": "أَفْضَلُ", "أفضل": "أَفْضَلُ", "اسوا": "أَسْوَأُ", "أسوأ": "أَسْوَأُ",
    "اول": "أَوَّلُ", "أول": "أَوَّلُ", "ثاني": "ثَانِي", "اخر": "آخَرُ", "آخر": "آخَرُ",
    # High-confidence nouns, adjectives & linguistic terms
    "جديد": "جَدِيد", "قديم": "قَدِيم", "كبير": "كَبِير", "صغير": "صَغِير",
    "طويل": "طَوِيل", "قصير": "قَصِير", "سريع": "سَرِيع", "بطيء": "بَطِيء",
    "جميل": "جَمِيل", "قبيح": "قَبِيح", "سعيد": "سَعِيد", "حزين": "حَزِين",
    "قوي": "قَوِيّ", "ضعيف": "ضَعِيف", "سهل": "سَهْل", "صعب": "صَعْب",
    "مهم": "مُهِمّ", "ضروري": "ضَرُورِيّ", "ممكن": "مُمْكِن", "مستحيل": "مُسْتَحِيل",
    "صحيح": "صَحِيح", "خطا": "خَطَأ", "خطأ": "خَطَأ", "مختلف": "مُخْتَلِف",
    "متشابه": "مُتَشَابِه", "واضح": "وَاضِح", "غامض": "غَامِض", "حديث": "حَدِيث",
    "مباشر": "مُبَاشِر", "رسمي": "رَسْمِيّ", "عام": "عَامّ", "خاص": "خَاصّ",
    "كتاب": "كِتَاب", "مكتبة": "مَكْتَبَة", "مدرسة": "مَدْرَسَة", "جامعة": "جَامِعَة",
    "مستشفى": "مُسْتَشْفَى", "سيارة": "سَيَّارَة", "طائرة": "طَائِرَة", "قطار": "قِطَار",
    "شجرة": "شَجَرَة", "شمس": "شَمْس", "قمر": "قَمَر", "سماء": "سَمَاء",
    "ارض": "أَرْض", "أرض": "أَرْض", "بحر": "بَحْر", "نهر": "نَهْر", "جبل": "جَبَل",
    "طعام": "طَعَام", "خبز": "خُبْز", "قهوة": "قَهْوَة",
    "شاي": "شَاي", "حليب": "حَلِيب", "منزل": "مَنْزِل",
    "غرفة": "غُرْفَة", "باب": "بَاب", "نافذة": "نَافِذَة", "مكتب": "مَكْتَب",
    "كرسي": "كُرْسِيّ", "طاولة": "طَاوِلَة", "لغة": "لُغَة", "كلمة": "كَلِمَة",
    "جملة": "جُمْلَة", "عبارة": "عِبَارَة", "معنى": "مَعْنًى", "مثال": "مِثَال",
    "مرادف": "مُرَادِف", "مضاد": "مُضَادّ", "قاعدة": "قَاعِدَة",
    "سؤال": "سُؤَال", "جواب": "جَوَاب", "اجابة": "إِجَابَة", "إجابة": "إِجَابَة",
    "ترجمة": "تَرْجَمَة", "قاموس": "قَامُوس", "معجم": "مُعْجَم", "نطق": "نُطْق",
    "تعبير": "تَعْبِير", "مفرد": "مُفْرَد", "مثنى": "مُثَنًّى",
    "مذكر": "مُذَكَّر", "مؤنث": "مُؤَنَّث", "ماضي": "مَاضٍ", "مضارع": "مُضَارِع",
    "مصدر": "مَصْدَر", "فاعل": "فَاعِل", "مفعول": "مَفْعُول", "صفة": "صِفَة",
    "ظرف": "ظَرْف", "اسم": "اِسْم", "حرف": "حَرْف",
    "تاريخ": "تَارِيخ", "معلومات": "مَعْلُومَات", "مشكلة": "مُشْكِلَة",
    "نتيجة": "نَتِيجَة", "سبب": "سَبَب", "طريقة": "طَرِيقَة", "فكرة": "فِكْرَة",
    "قصة": "قِصَّة", "حياة": "حَيَاة", "عالم": "عَالَم", "مدينة": "مَدِينَة",
    "دولة": "دَوْلَة", "بلد": "بَلَد", "وطن": "وَطَن", "شخص": "شَخْص",
    "صديق": "صَدِيق", "عائلة": "عَائِلَة", "اسرة": "أُسْرَة", "أسرة": "أُسْرَة",
    "طفل": "طِفْل", "طالب": "طَالِب", "معلم": "مُعَلِّم", "استاذ": "أُسْتَاذ", "أستاذ": "أُسْتَاذ",
    "طبيب": "طَبِيب", "مهندس": "مُهَنْدِس", "وقت": "وَقْت", "ساعة": "سَاعَة",
    "دقيقة": "دَقِيقَة", "ثانية": "ثَانِيَة", "اسبوع": "أُسْبُوع", "أسبوع": "أُسْبُوع",
    "شهر": "شَهْر", "سنة": "سَنَة", "صباح": "صَبَاح", "مساء": "مَسَاء",
    "ليل": "لَيْل", "نهار": "نَهَار", "مطر": "مَطَر", "رياح": "رِيَاح",
    "نار": "نَار", "ضوء": "ضَوْء", "ظلام": "ظَلَام",
    "حجم": "حَجْم",
    "سرعة": "سُرْعَة", "قوة": "قُوَّة", "طاقة": "طَاقَة", "صحة": "صِحَّة",
    "مرض": "مَرَض", "دواء": "دَوَاء", "حرية": "حُرِّيَّة", "عدالة": "عَدَالَة",
    "سلام": "سَلَام", "نجاح": "نَجَاح", "اهمية": "أَهَمِّيَّة", "أهمية": "أَهَمِّيَّة",
    "بداية": "بِدَايَة", "نهاية": "نِهَايَة", "مقدمة": "مُقَدِّمَة", "خاتمة": "خَاتِمَة",
    "تطبيق": "تَطْبِيق", "برنامج": "بَرْنَامَج", "حاسوب": "حَاسُوب", "هاتف": "هَاتِف",
    "رسالة": "رِسَالَة", "صفحة": "صَفْحَة", "ملف": "مِلَفّ", "صورة": "صُورَة",
    "مفتاح": "مِفْتَاح", "طريق": "طَرِيق", "شارع": "شَارِع", "جسد": "جَسَد",
    "راس": "رَأْس", "رأس": "رَأْس", "وجه": "وَجْه", "اذن": "أُذُن", "أذن": "أُذُن",
    "انف": "أَنْف", "أنف": "أَنْف", "فم": "فَم",
    "نوم": "نَوْم", "مشي": "مَشْي",
    "قراءة": "قِرَاءَة", "كتابة": "كِتَابَة", "تحدث": "تَحَدُّث", "استماع": "اِسْتِمَاع",
    "دراسة": "دِرَاسَة", "تعلم": "تَعَلُّم", "تعليم": "تَعْلِيم", "تفكير": "تَفْكِير",
    "معرفة": "مَعْرِفَة", "حقيقة": "حَقِيقَة", "سفر": "سَفَر", "رحلة": "رِحْلَة",
    "مطار": "مَطَار", "فندق": "فُنْدُق", "سوق": "سُوق", "متجر": "مَتْجَر",
    "نقود": "نُقُود", "سعر": "سِعْر", "ثمن": "ثَمَن",
    "هدية": "هَدِيَّة", "شخصية": "شَخْصِيَّة", "مستقبل": "مُسْتَقْبَل", "حاضر": "حَاضِر",
    "عملية": "عَمَلِيَّة", "حالة": "حَالَة", "نظام": "نِظَام", "منطقة": "مِنْطَقَة",
    "حكومة": "حُكُومَة", "شركة": "شَرِكَة", "مؤسسة": "مُؤَسَّسَة", "مجتمع": "مُجْتَمَع",
    "تطوير": "تَطْوِير", "مشروع": "مَشْرُوع", "موضوع": "مَوْضُوع", "هدف": "هَدَف",
    "قيمة": "قِيمَة", "علاقة": "عَلَاقَة", "حركة": "حَرَكَة", "موقف": "مَوْقِف",
    "قرار": "قَرَار", "مسالة": "مَسْأَلَة", "مسألة": "مَسْأَلَة", "شهادة": "شَهَادَة",
    "تغيير": "تَغْيِير", "زيادة": "زِيَادَة", "انخفاض": "اِنْخِفَاض", "نمو": "نُمُوّ",
    "ياكل": "يَأْكُلُ", "يأكل": "يَأْكُلُ", "يشرب": "يَشْرَبُ", "يكتب": "يَكْتُبُ",
    "يقرا": "يَقْرَأُ", "يقرأ": "يَقْرَأُ", "يفعل": "يَفْعَلُ", "يذهب": "يَذْهَبُ",
    "يجري": "يَجْرِي", "يركض": "يَرْكُضُ", "يتكلم": "يَتَكَلَّمُ", "يتحدث": "يَتَحَدَّثُ",
    "يفهم": "يَفْهَمُ", "يعلم": "يَعْلَمُ", "يعرف": "يَعْرِفُ", "يقول": "يَقُولُ",
    "يريد": "يُرِيدُ", "يحتاج": "يَحْتَاجُ", "يحاول": "يُحَاوِلُ", "يستخدم": "يَسْتَخْدِمُ",
    "يستعمل": "يَسْتَعْمِلُ", "يعمل": "يَعْمَلُ", "يبدا": "يَبْدَأُ", "يبدأ": "يَبْدَأُ",
    "ينهي": "يُنْهِي", "يفتح": "يَفْتَحُ", "يغلق": "يُغْلِقُ", "ينظر": "يَنْظُرُ",
    "يرى": "يَرَى", "يسمع": "يَسْمَعُ", "يشعر": "يَشْعُرُ", "يفكر": "يُفَكِّرُ",
    "يعطي": "يُعْطِي", "ياخذ": "يَأْخُذُ", "يأخذ": "يَأْخُذُ", "يضع": "يَضَعُ",
    "يترك": "يَتْرُكُ", "يبقى": "يَبْقَى", "ياتي": "يَأْتِي", "يأتي": "يَأْتِي",
    "يجد": "يَجِدُ", "يسال": "يَسْأَلُ", "يسأل": "يَسْأَلُ", "يجيب": "يُجِيبُ",
    "يتاكد": "يَتَأَكَّدُ", "يتأكد": "يَتَأَكَّدُ", "يستمر": "يَسْتَمِرُّ",
    "ياخذ بعين الاعتبار": "يَأْخُذُ بِعَيْنِ الِاعْتِبَارِ",
    "علشان": "عَلَشَان", "عشان": "عَشَان", "دلوقتي": "دِلْوَقْتِي", "عايز": "عَايِز",
    "ازاي": "إِزَّاي", "إزاي": "إِزَّاي", "كده": "كِدَه",
}

# Explicit-hamza spellings that disambiguate otherwise colliding skeletons (e.g. كأن vs كان, سؤال vs سال)
EXPLICIT_HAMZA_UNAMBIGUOUS = {"كأن", "سؤال"}

SHAMSIYYA_LETTERS = set("تثدذرزسشصضطظلنه")


def has_arabic(text: str) -> bool:
    return bool(ARABIC_CHAR_RE.search(text or ""))


def has_diacritics(text: str) -> bool:
    return bool(re.search(r"[\u064B-\u065F\u0670]", text or ""))


def strip_diacritics_keep_hamza(text: str) -> str:
    if not text:
        return ""
    return re.sub(r"\s+", " ", ARABIC_DIACRITIC_RE.sub("", text)).strip()


def normalize_arabic_key(text: str) -> str:
    if not text:
        return ""
    s = ARABIC_DIACRITIC_RE.sub("", text)
    out = []
    for ch in s:
        if ch in ("\u0622", "\u0623", "\u0625", "\u0671"):
            out.append("\u0627")
        elif ch in ("\u0649", "\u06CC"):
            out.append("\u064A")
        elif ch == "\u0629":
            out.append("\u0647")
        elif ch in ("\u0624", "\u0626", "\u0621"):
            continue
        else:
            out.append(ch)
    cleaned = "".join(out)
    return re.sub(r"\s+", " ", cleaned).strip()


BDI_FSI = "\u2068"
BDI_PDI = "\u2069"
_LATIN_OR_NUM_RUN_RE = re.compile(r"[A-Za-z0-9]+(?:[+\-*/=.:,;/_'&%°][A-Za-z0-9]+|[+\-%°])*")


def isolate_bidi_latin(text: str) -> str:
    """
    Wraps Latin letters, numbers, and notation inside Arabic text with Unicode
    First-Strong Isolate / Pop Directional Isolate (\u2068...\u2069) so RTL order stays clean.
    Idempotent: strips existing isolates inside non-empty Arabic strings before re-applying.
    """
    if not text or not has_arabic(text):
        return text
    raw = text.replace(BDI_FSI, "").replace(BDI_PDI, "")
    return _LATIN_OR_NUM_RUN_RE.sub(lambda m: f"{BDI_FSI}{m.group(0)}{BDI_PDI}", raw)


def _diacritize_pattern_stem(bare: str) -> str:
    """
    Applies ONLY high-confidence, morphologically unambiguous Arabic wazn vocalization
    to stems >= 5 letters not in AMBIGUOUS_AR_SKELETONS. Returns "" if uncertain.
    """
    n = len(bare)
    if n < 5 or normalize_arabic_key(bare) in AMBIGUOUS_AR_SKELETONS:
        return ""

    # Istif'al (استـXاY -> اِسْتِXْYَاZ)
    if n == 7 and bare.startswith("است") and bare[5] == "ا" and bare[3] != "ا" and bare[4] != "ا":
        return f"اِسْتِ{bare[3]}ْ{bare[4]}َا{bare[6]}"
    if n == 8 and bare.startswith("است") and bare[5] == "ا" and bare[7] in ("ة", "ي"):
        end = "َة" if bare[7] == "ة" else "ِيّ"
        return f"اِسْتِ{bare[3]}ْ{bare[4]}َا{bare[6]}{end}"

    # Ifti'al (اXتYاZ -> اِXْتِYَاZ)
    if n == 6 and bare[0] in ("ا", "إ") and bare[2] == "ت" and bare[4] == "ا" and bare[1] not in ("ا", "ي", "و"):
        return f"اِ{bare[1]}ْتِ{bare[3]}َا{bare[5]}"

    # Infi'al (انXاY -> اِنْXِYَاZ)
    if n == 6 and bare.startswith(("ان", "إن")) and bare[4] == "ا" and bare[2] != "ا" and bare[3] != "ا":
        return f"اِنْ{bare[2]}ِ{bare[3]}َا{bare[5]}"

    # Taf'il (تXYيZ -> تَXْYِيZ)
    if n == 5 and bare[0] == "ت" and bare[3] == "ي" and bare[1] not in ("ا", "و", "ي") and bare[2] not in ("ا", "و"):
        return f"تَ{bare[1]}ْ{bare[2]}ِي{bare[4]}"

    # Taf'ila (تXYيZة / تXYZة)
    if n == 5 and bare[0] == "ت" and bare[4] == "ة" and bare[2] not in ("ا", "و", "ي"):
        return f"تَ{bare[1]}ْ{bare[2]}ِ{bare[3]}َة"

    # Tafa'ul (تXاYZ -> تَXَاYُZ)
    if n == 5 and bare[0] == "ت" and bare[2] == "ا" and bare[1] != "ا" and bare[3] not in ("ا", "ي"):
        return f"تَ{bare[1]}َا{bare[3]}ُ{bare[4]}"

    # Maf'ul / Maf'ula (مXYوZ -> مَXْYُوZ)
    if n == 5 and bare[0] == "م" and bare[3] == "و" and bare[1] != "ا" and bare[2] != "ا":
        return f"مَ{bare[1]}ْ{bare[2]}ُو{bare[4]}"
    if n == 6 and bare[0] == "م" and bare[3] == "و" and bare[5] == "ة" and bare[1] != "ا" and bare[2] != "ا":
        return f"مَ{bare[1]}ْ{bare[2]}ُو{bare[4]}َة"

    # Mufa'ala (مXاYة -> مُXَاYَZَة)
    if n == 6 and bare[0] == "م" and bare[2] == "ا" and bare[5] == "ة" and bare[1] != "ا" and bare[3] != "ا":
        return f"مُ{bare[1]}َا{bare[3]}َ{bare[4]}َة"

    return ""


def _diacritize_single_token(token: str) -> str:
    if not token or not has_arabic(token):
        return token
    if has_diacritics(token):
        return token
    bare = strip_diacritics_keep_hamza(token)
    if bare in EXPLICIT_HAMZA_UNAMBIGUOUS and bare in UNAMBIGUOUS_AR_WORDS:
        return UNAMBIGUOUS_AR_WORDS[bare]
    norm = normalize_arabic_key(token)
    if norm in AMBIGUOUS_AR_SKELETONS:
        return token

    if bare in UNAMBIGUOUS_AR_WORDS:
        return UNAMBIGUOUS_AR_WORDS[bare]
    if norm in UNAMBIGUOUS_AR_WORDS:
        return UNAMBIGUOUS_AR_WORDS[norm]

    # Try safe clitic prefixes: بال / وال / فال / كال / لل / ال + ب / ل / ك / و / ف
    clitic_rules = [
        ("وال", "وَال", True),
        ("فال", "فَال", True),
        ("بال", "بِال", True),
        ("كال", "كَال", True),
        ("لل", "لِل", True),
        ("ال", "ال", True),
        ("و", "وَ", False),
        ("ف", "فَ", False),
        ("ب", "بِ", False),
        ("ل", "لِ", False),
        ("ك", "كَ", False),
    ]
    for pref, pref_voc, is_def_art in clitic_rules:
        if len(bare) > len(pref) + 2 and bare.startswith(pref):
            stem = bare[len(pref):]
            stem_norm = normalize_arabic_key(stem)
            if stem_norm in AMBIGUOUS_AR_SKELETONS:
                continue
            voc_stem = UNAMBIGUOUS_AR_WORDS.get(stem) or UNAMBIGUOUS_AR_WORDS.get(stem_norm) or _diacritize_pattern_stem(stem)
            if voc_stem:
                if is_def_art:
                    first_c = stem[0]
                    if first_c in SHAMSIYYA_LETTERS and pref != "لل":
                        # Mark shadda if first letter doesn't already have it
                        return f"{pref_voc}{voc_stem[0]}ّ{voc_stem[1:]}" if len(voc_stem) >= 2 and voc_stem[1] != "ّ" else f"{pref_voc}{voc_stem}"
                    elif pref == "ال":
                        return f"الْ{voc_stem}"
                    elif pref == "لل":
                        return f"لِلْ{voc_stem}"
                return f"{pref_voc}{voc_stem}"

    # Direct unambiguous pattern on token itself
    pat = _diacritize_pattern_stem(bare)
    if pat:
        return pat

    # Sound feminine plural (-ات) / feminine (-ة) on unambiguous shorter stem
    if len(bare) >= 5 and bare.endswith("ات"):
        cand_sg_t = bare[:-2] + "ة"
        cand_sg = bare[:-2]
        if cand_sg_t in UNAMBIGUOUS_AR_WORDS:
            base_voc = UNAMBIGUOUS_AR_WORDS[cand_sg_t]
            return base_voc[:-2] + "َات" if base_voc.endswith("َة") else f"{bare[:-2]}َات"
        if cand_sg in UNAMBIGUOUS_AR_WORDS:
            return UNAMBIGUOUS_AR_WORDS[cand_sg] + "َات"

    return token


def selective_diacritize_arabic(text: str) -> str:
    """Safely diacritizes unambiguous Arabic tokens without altering existing harakat or ambiguous homographs."""
    if not text or not has_arabic(text):
        return text
    if has_diacritics(text):
        return text
    parts = ARABIC_TOKEN_RE.split(text)
    out = []
    for part in parts:
        if ARABIC_TOKEN_RE.fullmatch(part):
            out.append(_diacritize_single_token(part))
        else:
            out.append(part)
    return "".join(out)


# ==============================================================================
# Form-Of, Inflection Folding & Tag Hygiene
# ==============================================================================

def extract_form_of_info(gloss: str, sense_obj: dict = None) -> tuple:
    tags = {str(t).lower() for t in ((sense_obj or {}).get("tags") or [])}
    form_of_refs = (sense_obj or {}).get("form_of") or []
    base_from_ref = ""
    if form_of_refs and isinstance(form_of_refs[0], dict):
        base_from_ref = (form_of_refs[0].get("word") or "").strip().lower()

    m = FORM_OF_GLOSS_RE.match((gloss or "").strip())
    if m:
        raw_base = (base_from_ref or m.group(1)).strip().lower()
        gl = gloss.lower()
        if "third-person singular" in gl or "third person singular" in gl:
            lbl = "3rd sg."
        elif "past participle" in gl and ("simple past" in gl or "past tense" in gl):
            lbl = "pa. t. / p.p."
        elif "past participle" in gl:
            lbl = "pa. pple."
        elif "simple past" in gl or "past tense" in gl:
            lbl = "pa. t."
        elif "present participle" in gl or "gerund" in gl:
            lbl = "pres. pple."
        elif "plural" in gl:
            lbl = "pl."
        elif "comparative" in gl:
            lbl = "comp."
        elif "superlative" in gl:
            lbl = "sup."
        else:
            lbl = "form"
        return True, lbl, raw_base

    if "form-of" in tags and base_from_ref:
        lbl = "3rd sg." if ("third-person" in tags and "singular" in tags) else (
            "pa. pple." if ("past" in tags and "participle" in tags) else (
                "pa. t." if "past" in tags else (
                    "pres. pple." if ("present" in tags and "participle" in tags) else (
                        "pl." if "plural" in tags else "form"
                    )
                )
            )
        )
        return True, lbl, base_from_ref

    return False, "", ""


def _candidate_base_heads(head: str) -> list:
    """Returns candidate base verb lemmas for an inflected English verb head."""
    h = head.lower().strip()
    cands = []
    if h in NON_INFLECTED_BASE_WORDS:
        return cands
    if h in IRREGULAR_INFLECTED_TO_BASE:
        b = IRREGULAR_INFLECTED_TO_BASE[h]
        if b != h:
            cands.append((b, "form"))
    if h.endswith("ing") and len(h) >= 5:
        stem = h[:-3]
        if any(v in stem for v in "aeiouy"):
            if len(stem) >= 3 and stem[-1] == stem[-2] and stem[-1] in "bdfglmnprst":
                cands.append((stem[:-1], "pres. pple."))  # digging -> dig, running -> run
            cands.append((stem + "e", "pres. pple."))      # taking -> take, dividing -> divide
            cands.append((stem, "pres. pple."))            # going -> go, playing -> play
    elif h.endswith("ied") and len(h) >= 5:
        cands.append((h[:-3] + "y", "pa. t. / p.p."))  # carried -> carry, tried -> try
    elif h.endswith("ed") and len(h) >= 4:
        stem = h[:-2]
        if len(stem) >= 3 and stem[-1] == stem[-2] and stem[-1] in "bdfglmnprst":
            cands.append((stem[:-1], "pa. t. / p.p."))  # stopped -> stop
        cands.append((h[:-1], "pa. t. / p.p."))        # divided -> divide, shared -> share
        cands.append((stem, "pa. t. / p.p."))          # heated -> heat, played -> play
    elif h.endswith("ies") and len(h) >= 5:
        cands.append((h[:-3] + "y", "3rd sg."))
    elif h.endswith("es") and len(h) >= 4 and h[:-2].endswith(("sh", "ch", "x", "z", "o", "s")):
        cands.append((h[:-2], "3rd sg."))
    elif h.endswith("s") and len(h) >= 4 and not h.endswith(("ss", "us", "is")):
        cands.append((h[:-1], "3rd sg."))
    return cands


def resolve_inflected_phrasal_base(
    phrase: str,
    first_def: str = "",
    has_any_form_of_sense: bool = False,
    fo_base_hint: str = "",
    fo_label_hint: str = "",
    known_base_phrases: set = None,
) -> tuple:
    """
    Detects whether `phrase` is an inflected multi-word verb/phrasal (e.g. 'divided up',
    'taken up', 'taken for granted', 'going away', 'digging up', 'eats with').
    Returns (is_inflected: bool, base_phrase: str, label: str).
    """
    lower = re.sub(r"\s+", " ", (phrase or "").strip().lower())
    parts = lower.split()
    if len(parts) < 2:
        return False, "", ""

    if fo_base_hint and " " in fo_base_hint and fo_base_hint != lower:
        return True, fo_base_hint, fo_label_hint or "form"

    is_fo, fo_lbl, fo_base = extract_form_of_info(first_def, None)
    if is_fo:
        return True, fo_base if " " in fo_base else lower, fo_lbl or "form"

    if has_any_form_of_sense and fo_base_hint:
        return True, fo_base_hint, fo_label_hint or "form"

    head = parts[0]
    rest = " ".join(parts[1:])
    tail_has_particle = any(p in PARTICLE_WORDS for p in parts[1:]) or rest in {"for granted"}

    for base_head, lbl in _candidate_base_heads(head):
        base_phrase = f"{base_head} {rest}"
        if base_phrase == lower:
            continue
        if known_base_phrases and base_phrase in known_base_phrases:
            return True, base_phrase, lbl
        # Strong structural match for irregular/regular inflected head + particle(s)
        if head in IRREGULAR_INFLECTED_TO_BASE and (tail_has_particle or len(parts) <= 4):
            return True, base_phrase, lbl
        if len(parts) <= 3 and (parts[-1] in PARTICLE_WORDS or parts[1] in PARTICLE_WORDS):
            if has_any_form_of_sense or " of " in (first_def or "").lower() or head.endswith(("ing", "ed")):
                return True, base_phrase, lbl

    return False, "", ""


def is_inflected_phrasal_noise(phrase: str, first_def: str = "", all_senses_form_of: bool = False) -> bool:
    """Rejects inflected verb+particle strings from standalone idioms/phrasals."""
    is_infl, _, _ = resolve_inflected_phrasal_base(
        phrase=phrase,
        first_def=first_def,
        has_any_form_of_sense=all_senses_form_of,
    )
    return is_infl


def clean_text(text: str, max_len: int = 200) -> str:
    if not text:
        return ""
    s = re.sub(r"\s+", " ", text).strip()
    if len(s) > max_len:
        s = s[: max_len - 1].rstrip() + "…"
    return s


def is_taxonomic_or_noise_gloss(eng_def: str, s_tags: set, pos: str) -> bool:
    if pos in PROPER_NOUN_POS:
        return True
    if s_tags & NOISE_SENSE_TAGS:
        return True
    low = (eng_def or "").lower()
    if (
        low.startswith("a taxonomic ")
        or low.startswith("taxonomic ")
        or "(taxonomy)" in low
        or low.startswith("(obsolete)")
        or low.startswith("(archaic)")
        or low.startswith("(dated)")
        or low.startswith("obsolete ")
        or low.startswith("archaic ")
        or low.startswith("alternative spelling of ")
        or low.startswith("alternative form of ")
        or low.startswith("misspelling of ")
        or low.startswith("eye dialect spelling of ")
        or low.startswith("deliberate misspelling of ")
    ):
        return True
    return False


def sense_everyday_priority(sense_dict: dict, has_verb_pos: bool) -> tuple:
    pos = (sense_dict.get("pos") or "").lower()
    tags = {str(t).lower() for t in (sense_dict.get("_tags") or sense_dict.get("tags") or [])}
    ar = (sense_dict.get("ar") or "").strip()
    eng = (sense_dict.get("def") or "").lower()
    pos_prio = 0 if (has_verb_pos and pos == "verb") else (1 if pos == "noun" else 2)
    archaic_penalty = 1 if (tags & ARCHAIC_RARE_TAGS) or any(
        k in eng for k in ("(archaic)", "(obsolete)", "(dated)", "(slang)", "(dialect)")
    ) else 0
    has_ar_bonus = 0 if ar else 1
    return (pos_prio, archaic_penalty, has_ar_bonus, len(eng))


# ==============================================================================
# Curated High-Value Data (Golden 15 Idioms, Useful Phrases, Domain Glossary, Names)
# ==============================================================================

DOMAIN_GLOSSARY = {
    "music": {
        "pitch": "دَرَجَةُ الصَّوْتِ",
        "chord": "تَآلُفٌ مُوسِيقِيٌّ",
        "tempo": "إِيقَاعٌ زَمَنِيٌّ",
        "scale": "سُلَّمٌ مُوسِيقِيٌّ",
        "octave": "أُكْتَافٌ مُوسِيقِيٌّ",
        "clef": "مِفْتَاحُ النُّوتَةِ",
        "note": "نُوتَةٌ مُوسِيقِيَّةٌ",
        "rhythm": "إِيقَاعٌ",
        "melody": "لَحْنٌ",
    },
    "math": {
        "matrix": "مَصْفُوفَةٌ",
        "derivative": "مُشْتَقَّةٌ",
        "integral": "تَكَامُلٌ",
        "fraction": "كَسْرٌ رِيَاضِيٌّ",
        "equation": "مُعَادَلَةٌ",
        "prime": "عَدَدٌ أَوَّلِيٌّ",
        "function": "دَالَّةٌ",
        "variable": "مُتَغَيِّرٌ",
        "angle": "زَاوِيَةٌ",
    },
    "medicine": {
        "symptom": "عَرَضٌ مَرَضِيٌّ",
        "diagnosis": "تَشْخِيصٌ طِبِّيٌّ",
        "chronic": "مُزْمِنٌ",
        "acute": "حَادٌّ",
        "inflammation": "اِلْتِهَابٌ",
        "therapy": "عِلَاجٌ",
        "dose": "جُرْعَةٌ",
        "pulse": "نَبْضٌ",
    },
    "law": {
        "verdict": "حُكْمٌ قَضَائِيٌّ",
        "contract": "عَقْدٌ قَانُونِيٌّ",
        "plaintiff": "مُدَّعٍ",
        "defendant": "مُدَّعًى عَلَيْهِ",
        "statute": "نَصٌّ تَشْرِيعِيٌّ",
        "appeal": "اِسْتِئْنَافٌ",
        "clause": "بَنْدٌ قَانُونِيٌّ",
        "liability": "مَسْؤُولِيَّةٌ قَانُونِيَّةٌ",
    },
    "computing": {
        "algorithm": "خَوَارِزْمِيَّةٌ",
        "compiler": "مُتَرْجِمٌ بَرْمَجِيٌّ",
        "variable": "مُتَغَيِّرٌ بَرْمَجِيٌّ",
        "database": "قَاعِدَةُ بَيَانَاتٍ",
        "thread": "خَيْطُ تَنْفِيذٍ",
        "cache": "ذَاكِرَةٌ مُخَبَّأَةٌ",
        "array": "مَصْفُوفَةٌ",
        "bug": "خَلَلٌ بَرْمَجِيٌّ",
    },
    "cooking": {
        "simmer": "يَطْهُو عَلَى نَارٍ هَادِئَةٍ",
        "saute": "يُشَوِّحُ بِالزَّيْتِ",
        "whisk": "يَخْفِقُ",
        "knead": "يَعْجِنُ",
        "marinate": "يُتَبِّلُ",
        "broth": "مَرَقٌ",
        "garnish": "يُزَيِّنُ الطَّبَقَ",
    },
}

NOISE_MNEMONIC_PHRASES = {
    "all cows eat grass",
    "every good boy does fine",
    "every good boy deserves fun",
    "every good boy deserves fudge",
    "leopards eating people's faces party",
    "leopards ate my face",
    "i never said she stole my money",
    "my very educated mother just served us nine pizzas",
    "king philip came over for good soup",
    "please excuse my dear aunt sally",
}

GOLDEN_15_IDIOMS = [
    "spring into action",
    "eat like a horse",
    "eat one's words",
    "have your cake and eat it too",
    "appetite comes with eating",
    "big fish eat little fish",
    "break the ice",
    "piece of cake",
    "spill the beans",
    "under the weather",
    "cost an arm and a leg",
    "hit the town",
    "let the cat out of the bag",
    "once in a blue moon",
    "the ball is in your court",
]

CURATED_CORE_IDIOMS = {
    "spring into action": {
        "def": "To start acting quickly and energetically in response to a situation.",
        "defAr": "التحرك بسرعة ونشاط فوري استجابةً لموقف طارئ أو مهم",
        "ar": "يَنْطَلِقُ إِلَى الْعَمَلِ فَوْراً؛ يَهُبُّ لِلتَّصَرُّفِ بِسُرْعَةٍ",
        "ex": "The rescue team will spring into action as soon as the alarm sounds.",
        "exAr": "سَيَنْطَلِقُ فَرِيقُ الْإِنْقَاذِ إِلَى الْعَمَلِ فَوْراً بِمُجَرَّدِ سَمَاعِ الْإِنْذَارِ.",
        "cat": "IDIOM",
    },
    "eat like a horse": {
        "def": "To regularly eat a very large amount of food.",
        "defAr": "تعبير مجازي يعني تناول كميات كبيرة جداً من الطعام بشهية مفتوحة",
        "ar": "يَأْكُلُ بِشَرَاهَةٍ؛ يَأْكُلُ كَمِّيَّةً كَبِيرَةً جِدّاً",
        "ex": "After football practice, my younger brother always eats like a horse.",
        "exAr": "بَعْدَ تَمْرِينِ كُرَةِ الْقَدَمِ، يَأْكُلُ أَخِي الْأَصْغَرُ دَائِماً بِشَرَاهَةٍ.",
        "cat": "IDIOM",
    },
    "eat one's words": {
        "def": "To admit that what one confidently said or predicted earlier was wrong.",
        "defAr": "الاعتراف بالخطأ والتراجع عمّا قيل بثقة في وقت سابق",
        "ar": "يَتَرَاجَعُ عَنْ كَلَامِهِ؛ يَسْحَبُ مَا قَالَهُ",
        "ex": "She had to eat her words when the new project succeeded beyond expectations.",
        "exAr": "اِضْطَرَّتْ إِلَى التَّرَاجُعِ عَنْ كَلَامِهَا عِنْدَمَا نَجَحَ الْمَشْرُوعُ الْجَدِيدُ فَوْقَ التَّوَقُّعَاتِ.",
        "cat": "IDIOM",
    },
    "have your cake and eat it too": {
        "def": "To try to enjoy two mutually incompatible benefits at the same time without giving anything up.",
        "defAr": "محاولة الجمع بين ميزتين متعارضتين في آنٍ واحد دون تقديم أي تنازل",
        "ar": "يَجْمَعُ بَيْنَ أَمْرَيْنِ مُتَعَارِضَيْنِ؛ يُرِيدُ الشَّيْءَ وَنَقِيضَهُ مَعاً",
        "ex": "You cannot spend every penny and save for retirement—you cannot have your cake and eat it too.",
        "exAr": "لَا يُمْكِنُكَ إِنْفَاقُ كُلِّ مَالِكَ وَالِادِّخَارُ لِلتَّقَاعُدِ؛ لَا يُمْكِنُكَ الْجَمْعُ بَيْنَ أَمْرَيْنِ مُتَعَارِضَيْنِ.",
        "cat": "IDIOM",
    },
    "appetite comes with eating": {
        "def": "Desire or enthusiasm grows stronger once you start doing or experiencing something.",
        "defAr": "مثل يعني أن الرغبة والحماس يزدادان بعد البدء في العمل أو التجربة",
        "ar": "الشَّهِيَّةُ تَأْتِي مَعَ الْأَكْلِ؛ الرَّغْبَةُ تَزْدَادُ بِالْمُمَارَسَةِ",
        "ex": "He was hesitant to read at first, but appetite comes with eating and he finished three books.",
        "exAr": "كَانَ مُتَرَدِّداً فِي الْقِرَاءَةِ بِدَايَةً، وَلَكِنَّ الشَّهِيَّةَ تَأْتِي مَعَ الْأَكْلِ فَأَنْهَى ثَلَاثَةَ كُتُبٍ.",
        "cat": "IDIOM",
    },
    "big fish eat little fish": {
        "def": "In business or society, powerful entities often dominate or swallow weaker ones.",
        "defAr": "مثل يدل على أن الأقوياء يهيمنون على الضعفاء في المنافسة أو الحياة",
        "ar": "الْكَبِيرُ يَأْكُلُ الصَّغِيرَ؛ الْقَوِيُّ يَبْتَلِعُ الضَّعِيفَ",
        "ex": "Small shops worry that in an unregulated market, big fish eat little fish.",
        "exAr": "تَخْشَى الْمَتَاجِرُ الصَّغِيرَةُ أَنَّ الْكَبِيرَ يَأْكُلُ الصَّغِيرَ فِي سُوقٍ غَيْرِ مُنَظَّمٍ.",
        "cat": "IDIOM",
    },
    "break the ice": {
        "def": "To say or do something to relieve tension and make people feel comfortable when meeting.",
        "defAr": "مبادرة لِإزالة التوتر والرسمية وبدء حديث ودي في بداية لقاء",
        "ar": "يَكْسِرُ الْجَلِيدَ؛ يُزِيلُ التَّوَتُّرَ فِي بِدَايَةِ اللِّقَاءِ",
        "ex": "The teacher told a short joke to break the ice on the first day of class.",
        "exAr": "أَلْقَى الْمُعَلِّمُ طُرْفَةً قَصِيرَةً لِكَسْرِ الْجَلِيدِ فِي أَوَّلِ يَوْمٍ دِرَاسِيٍّ.",
        "cat": "IDIOM",
    },
    "piece of cake": {
        "def": "Something very easy to accomplish.",
        "defAr": "تعبير مجازي يدل على أمر سهل الإنجاز للغاية",
        "ar": "أَمْرٌ فِي غَايَةِ السُّهُولَةِ",
        "ex": "The final test was a piece of cake.",
        "exAr": "كَانَ الِاخْتِبَارُ النِّهَائِيُّ فِي غَايَةِ السُّهُولَةِ.",
        "cat": "IDIOM",
    },
    "spill the beans": {
        "def": "To reveal a secret or confidential information, intentionally or accidentally.",
        "defAr": "كشف السر أو البوح بمعلومات سرية عمداً أو سهواً",
        "ar": "يُفْشِي السِّرَّ؛ يَبُوحُ بِالْمَسْتُورِ",
        "ex": "Don't spill the beans about the surprise party.",
        "exAr": "لَا تُفْشِ السِّرَّ بِشَأْنِ الْحَفْلَةِ الْمُفَاجِئَةِ.",
        "cat": "IDIOM",
    },
    "under the weather": {
        "def": "Feeling slightly ill, unwell, or fatigued.",
        "defAr": "الشعور بتوعك صحي بسيط أو إرهاق عابر",
        "ar": "يَشْعُرُ بِتَوَعُّكٍ خَفِيفٍ أَوْ إِعْيَاءٍ",
        "ex": "I am feeling a bit under the weather today.",
        "exAr": "أَشْعُرُ بِتَوَعُّكٍ خَفِيفٍ الْيَوْمَ.",
        "cat": "IDIOM",
    },
    "cost an arm and a leg": {
        "def": "To be extremely expensive.",
        "defAr": "تعبير مجازي يدل على ارتفاع التكلفة بشكل باهظ جداً",
        "ar": "يُكَلِّفُ مَبْلَغاً بَاهِظاً؛ غَالٍ جِدّاً",
        "ex": "Repairing the vintage car engine will cost an arm and a leg.",
        "exAr": "سَيُكَلِّفُ إِصْلَاحُ مُحَرِّكِ السَّيَّارَةِ الْكِلَاسِيكِيَّةِ مَبْلَغاً بَاهِظاً.",
        "cat": "IDIOM",
    },
    "hit the town": {
        "def": "To go out and enjoy oneself at night in restaurants, clubs, or entertainment venues in a city.",
        "defAr": "الخروج ليلاً للاستمتاع وقضاء وقت ممتع في مطاعم المدينة وأماكن الترفيه",
        "ar": "يَخْرُجُ لِلسَّهَرِ وَالِاسْتِمْتَاعِ فِي الْمَدِينَةِ",
        "ex": "We decided to hit the town after finishing our exams.",
        "exAr": "قَرَّرْنَا الْخُرُوجَ لِلسَّهَرِ فِي الْمَدِينَةِ بَعْدَ الِانْتِهَاءِ مِنَ الِامْتِحَانَاتِ.",
        "cat": "IDIOM",
    },
    "let the cat out of the bag": {
        "def": "To reveal a secret unintentionally or carelessly.",
        "defAr": "إفشاء سر عن غير قصد أو بغير انتباه",
        "ar": "يَكْشِفُ السِّرَّ دُونَ قَصْدٍ",
        "ex": "Nobody knew about the trip until Omar let the cat out of the bag.",
        "exAr": "لَمْ يَعْرِفْ أَحَدٌ بِشَأْنِ الرِّحْلَةِ حَتَّى كَشَفَ عُمَرُ السِّرَّ دُونَ قَصْدٍ.",
        "cat": "IDIOM",
    },
    "once in a blue moon": {
        "def": "Very rarely; almost never.",
        "defAr": "يحدث على فترات متباعدة جداً وبندرة شديدة",
        "ar": "فِيمَا نَدَرَ؛ نَادِرُ الْحُدُوثِ",
        "ex": "They only visit us once in a blue moon.",
        "exAr": "إِنَّهُمْ لَا يَزُورُونَنَا إِلَّا فِيمَا نَدَرَ.",
        "cat": "IDIOM",
    },
    "the ball is in your court": {
        "def": "It is now your responsibility to make the next decision or take action.",
        "defAr": "المسؤولية أو الخطوة التالية والقرار الآن بيدك أنت",
        "ar": "الْكُرَةُ فِي مَلْعَبِكَ؛ الْقَرَارُ الْآنَ عِنْدَكَ",
        "ex": "We have sent you the full proposal, so the ball is in your court.",
        "exAr": "لَقَدْ أَرْسَلْنَا إِلَيْكَ الْعَرْضَ الْكَامِلَ، فَالْكُرَةُ الْآنَ فِي مَلْعَبِكَ.",
        "cat": "IDIOM",
    },
    "break a leg": {
        "def": "Used to wish a performer good luck before a show or performance.",
        "defAr": "تعبير مجازي يُقال لتمني التوفيق والنجاح قبل العرض",
        "ar": "بِالتَّوْفِيقِ؛ حَظّاً سَعِيداً",
        "ex": "Break a leg on opening night!",
        "exAr": "بِالتَّوْفِيقِ فِي لَيْلَةِ الِافْتِتَاحِ!",
        "cat": "IDIOM",
    },
    "bite the bullet": {
        "def": "To endure a difficult or unpleasant situation with courage and determination.",
        "defAr": "تحمّل موقف صعب أو غير سار بشجاعة وعزيمة",
        "ar": "يَتَحَمَّلُ الصِّعَابَ بِشَجَاعَةٍ؛ يُوَاجِهُ أَمْراً مُؤْلِماً بِعَزِيمَةٍ",
        "ex": "He had to bite the bullet and tell the truth.",
        "exAr": "اِضْطُرَّ إِلَى تَحَمُّلِ الصَّعْبِ وَقَوْلِ الْحَقِيقَةِ.",
        "cat": "IDIOM",
    },
    "call it a day": {
        "def": "To stop working on something for the rest of the day.",
        "defAr": "التوقف عن متابعة العمل لبقية اليوم",
        "ar": "يَتَوَقَّفُ عَنِ الْعَمَلِ لِهَذَا الْيَوْمِ؛ يُنْهِي الْعَمَلَ",
        "ex": "Let's call it a day and continue tomorrow morning.",
        "exAr": "لِنَتَوَقَّفْ عَنِ الْعَمَلِ الْيَوْمَ وَنُكْمِلْ صَبَاحَ غَدٍ.",
        "cat": "IDIOM",
    },
    "take for granted": {
        "def": "To fail to appreciate something or someone because they are familiar.",
        "defAr": "عدم تقدير قيمة شيء أو شخص لاعتبار وجوده أمراً مسلّماً به",
        "ar": "يَعْتَبِرُهُ أَمْراً مُسَلَّماً بِهِ",
        "ex": "We should never take good health for granted.",
        "exAr": "لَا يَنْبَغِي أَنْ نَعْتَبِرَ الصِّحَّةَ الْجَيِّدَةَ أَمْراً مُسَلَّماً بِهِ.",
        "cat": "IDIOM",
    },
}

CURATED_USEFUL_PHRASES = {
    "eat": [
        {
            "phrase": "I don't eat beef",
            "ar": "أَنَا لَا آكُلُ لَحْمَ الْبَقَرِ",
            "ex": "Please check the ingredients because I don't eat beef.",
            "exAr": "مِنْ فَضْلِكَ تَحَقَّقْ مِنَ الْمُكَوِّنَاتِ لِأَنَّنِي لَا آكُلُ لَحْمَ الْبَقَرِ.",
        },
        {
            "phrase": "I don't eat fish",
            "ar": "أَنَا لَا آكُلُ السَّمَكَ",
            "ex": "Do you have chicken instead? I don't eat fish.",
            "exAr": "هَلْ لَدَيْكُمْ دَجَاجٌ بَدَلاً مِنْ ذَلِكَ؟ أَنَا لَا آكُلُ السَّمَكَ.",
        },
        {
            "phrase": "I don't eat meat",
            "ar": "أَنَا لَا آكُلُ اللَّحْمَ",
            "ex": "I prefer vegetarian dishes since I don't eat meat.",
            "exAr": "أُفَضِّلُ الْأَطْبَاقَ النَّبَاتِيَّةَ لِأَنَّنِي لَا آكُلُ اللَّحْمَ.",
        },
        {
            "phrase": "I don't eat pork",
            "ar": "أَنَا لَا آكُلُ لَحْمَ الْخِنْزِيرِ",
            "ex": "Is this cooked with vegetable oil? I don't eat pork.",
            "exAr": "هَلْ هَذَا مَطْبُوخٌ بِزَيْتٍ نَبَاتِيٍّ؟ أَنَا لَا آكُلُ لَحْمَ الْخِنْزِيرِ.",
        },
    ],
    "speak": [
        {
            "phrase": "Do you speak Arabic?",
            "ar": "هَلْ تَتَحَدَّثُ الْعَرَبِيَّةَ؟",
            "ex": "Excuse me, do you speak Arabic?",
            "exAr": "عَفْواً، هَلْ تَتَحَدَّثُ الْعَرَبِيَّةَ؟",
        },
    ],
}

USEFUL_SENTENCE_PREFIXES = (
    "i don't ", "i do not ", "i can't ", "i cannot ", "i want to ", "i need to ",
    "i would like ", "i'd like ", "do you ", "can you ", "could you ", "where is ",
    "how much ", "how many ", "what is ", "please ",
)


def is_useful_conversational_phrase(phrase: str, pos: str = "", eng_def: str = "") -> bool:
    p = re.sub(r"\s+", " ", (phrase or "").strip().lower())
    if not p:
        return False
    if p.startswith(USEFUL_SENTENCE_PREFIXES):
        return True
    if "phrasebook" in (eng_def or "").lower() and len(p.split()) >= 3:
        return True
    return False


def is_noise_or_mnemonic_idiom(phrase: str, eng_def: str = "", tags: set = None, pos: str = "") -> bool:
    """
    Filters out mnemonics ('all cows eat grass'), memes ('Leopards Eating People's Faces Party'),
    song/band/album/film titles, proper nouns, and sentence fragments that are not true idioms.
    """
    p = re.sub(r"\s+", " ", (phrase or "").strip().lower())
    if not p or p in CURATED_CORE_IDIOMS:
        return False
    if p in NOISE_MNEMONIC_PHRASES:
        return True
    d = (eng_def or "").lower()
    tset = {str(t).lower() for t in (tags or ())}
    if pos in PROPER_NOUN_POS or ("proper noun" in tset and p not in CURATED_CORE_IDIOMS):
        return True
    noise_markers = (
        "mnemonic", "bass clef", "treble clef", "musical staff", "spaces of the",
        "lines of the", "internet meme", "meme ", "satirical", "political party",
        "name of a band", "rock band", "pop song", "album by", "film by", "tv series",
        "video game", "fictional character", "catchphrase from the tv",
    )
    if any(m in d for m in noise_markers):
        return True
    if tset & {"mnemonic", "internet-slang", "meme"} and "idiom" not in tset and "idiomatic" not in tset:
        return True
    if len(p.split()) > 9:
        return True
    return False

COMMON_FIRST_NAMES = [
    ("betty", "بِيتِي", "English feminine given name (proper noun)."),
    ("peter", "بِيتَر", "English masculine given name (proper noun)."),
    ("botter", "بُوتَر", "English surname (proper noun)."),
    ("john", "جُون", "English masculine given name (proper noun)."),
    ("mary", "مَارِي", "English feminine given name (proper noun)."),
    ("david", "دِيفِيد", "English masculine given name (proper noun)."),
    ("sarah", "سَارَة", "Given name (proper noun)."),
    ("michael", "مَايْكِل", "English masculine given name (proper noun)."),
    ("james", "جِيمْس", "English masculine given name (proper noun)."),
    ("anna", "آنَّا", "Feminine given name (proper noun)."),
    ("emma", "إِيمَا", "Feminine given name (proper noun)."),
    ("ali", "عَلِيّ", "Arabic masculine given name (proper noun)."),
    ("omar", "عُمَر", "Arabic masculine given name (proper noun)."),
    ("ahmed", "أَحْمَد", "Arabic masculine given name (proper noun)."),
    ("fatima", "فَاطِمَة", "Arabic feminine given name (proper noun)."),
    ("layla", "لَيْلَى", "Arabic feminine given name (proper noun)."),
    ("youssef", "يُوسُف", "Arabic masculine given name (proper noun)."),
]
COMMON_FIRST_NAMES_SET = {x[0] for x in COMMON_FIRST_NAMES}

CURATED_AMBIGUOUS_ARABIC = {
    "مر": [
        ("مُرّ", "bitter", "adjective", "having a sharp, pungent, or disagreeable taste", 2100),
        ("مُرّ", "myrrh", "noun", "a bitter aromatic gum resin used in perfume and medicine", 9500),
        ("مَرَّ", "pass", "verb", "to move past, go by, or elapse", 420),
        ("مِرّ", "gall", "noun", "bile or bitter secretion (classical)", 14000),
    ],
    "علم": [
        ("عِلْم", "science", "noun", "systematic knowledge of the physical and natural world", 520),
        ("عِلْم", "knowledge", "noun", "facts and skills acquired through learning", 560),
        ("عَلَم", "flag", "noun", "a piece of cloth used as the emblem of a country or group", 1450),
        ("عَلِمَ", "know", "verb", "to be aware of, learn, or have knowledge of", 180),
    ],
    "كتب": [
        ("كَتَبَ", "write", "verb", "to mark letters or words on a surface; compose text", 240),
        ("كُتُب", "books", "noun", "plural of book; written or printed works", 410),
        ("كُتِبَ", "be written", "verb", "passive of write; to be inscribed or decreed", 1800),
    ],
    "ذهب": [
        ("ذَهَب", "gold", "noun", "a precious yellow metallic element", 890),
        ("ذَهَبَ", "go", "verb", "to move from one place to another; depart", 110),
    ],
    "ملك": [
        ("مَلِك", "king", "noun", "a male monarch or ruler of a kingdom", 780),
        ("مُلْك", "kingdom", "noun", "sovereignty, dominion, or realm", 1900),
        ("مَلَكَ", "own", "verb", "to possess or hold as property", 690),
        ("مَلَك", "angel", "noun", "a spiritual messenger or celestial being", 2400),
    ],
    "شعر": [
        ("شِعْر", "poetry", "noun", "literary work expressing ideas in verse and rhythm", 1600),
        ("شَعْر", "hair", "noun", "fine threadlike strands growing on the head or skin", 940),
        ("شَعَرَ", "feel", "verb", "to experience an emotion or physical sensation", 260),
    ],
    "حمل": [
        ("حَمْل", "pregnancy", "noun", "the condition of carrying a developing child", 2200),
        ("حِمْل", "load", "noun", "a heavy weight or cargo being carried", 1400),
        ("حَمَل", "lamb", "noun", "a young sheep", 3600),
        ("حَمَلَ", "carry", "verb", "to support and move something from one place to another", 480),
    ],
    "عقد": [
        ("عَقْد", "contract", "noun", "a binding legal agreement between parties", 1100),
        ("عِقْد", "necklace", "noun", "an ornamental chain worn around the neck", 4500),
        ("عَقَدَ", "hold", "verb", "to convene a meeting or tie a knot", 740),
    ],
    "سلم": [
        ("سِلْم", "peace", "noun", "freedom from conflict or war", 920),
        ("سُلَّم", "ladder", "noun", "a structure with rungs used for climbing", 3100),
        ("سَلَّمَ", "deliver", "verb", "to hand over, greet, or surrender safely", 880),
    ],
    "قلم": [
        ("قَلَم", "pen", "noun", "an instrument for writing or drawing with ink", 1150),
        ("قَلَّمَ", "trim", "verb", "to cut away irregular or excess branches or nails", 4900),
    ],
}


# ==============================================================================
# Downloaders & Free Source Loaders (wordfreq, Tatoeba, OMWN, Kaikki)
# ==============================================================================

def download_file(url: str, dest: str, label: str) -> bool:
    print(f"[download] Fetching {label} from {url} ...")
    req = urllib.request.Request(
        url,
        headers={"User-Agent": "Al-Makhzanji-PackBuilder/2.1 (Open-Source Dictionary)"},
    )
    try:
        with urllib.request.urlopen(req, timeout=300) as resp, open(dest, "wb") as f:
            read_bytes = 0
            while True:
                chunk = resp.read(1024 * 256)
                if not chunk:
                    break
                f.write(chunk)
                read_bytes += len(chunk)
        print(f"[download] Saved {label}: {read_bytes / (1024 * 1024):.1f} MB")
        return True
    except Exception as exc:
        print(f"[warn] Failed to download {label}: {exc}", file=sys.stderr)
        return False


def load_frequency_ranks(cache_dir: str, max_words: int = MAX_TOP_FREQ_WORDS) -> dict:
    """
    Loads the top `max_words` (60,000) most frequent English words using:
      1) `wordfreq.top_n_list("en", ...)` if installed (MIT/Apache open frequency corpus), or
      2) HermitDave OpenSubtitles `en_full.txt` streamed up to 60,000 clean words, with `en_50k.txt` fallback.
    """
    ranks = {}
    try:
        from wordfreq import top_n_list
        # Pull extra buffer to keep 60,000 clean alphabetic dictionary headwords
        candidates = top_n_list("en", int(max_words * 1.35))
        for w in candidates:
            wl = w.strip().lower()
            if CLEAN_FREQ_WORD_RE.match(wl) and wl not in ranks and len(wl) >= 2:
                ranks[wl] = len(ranks) + 1
                if len(ranks) >= max_words:
                    break
        if len(ranks) >= 40_000:
            print(f"[freq] Loaded {len(ranks):,} top English words via wordfreq")
            return ranks
    except Exception as exc:
        print(f"[freq] wordfreq unavailable ({exc}); falling back to FrequencyWords")

    # Fallback: stream en_full.txt line-by-line until max_words reached (avoids downloading unused tail)
    full_path = os.path.join(cache_dir, "en_60k_cached.txt")
    if not os.path.exists(full_path):
        try:
            req = urllib.request.Request(
                FREQ_EN_FULL_URL,
                headers={"User-Agent": "Al-Makhzanji-PackBuilder/2.1"},
            )
            collected = []
            seen = set()
            with urllib.request.urlopen(req, timeout=180) as resp:
                for raw in io.TextIOWrapper(resp, encoding="utf-8", errors="ignore"):
                    parts = raw.strip().split()
                    if not parts:
                        continue
                    w = parts[0].lower()
                    if CLEAN_FREQ_WORD_RE.match(w) and len(w) >= 2 and w not in seen:
                        seen.add(w)
                        collected.append(w)
                        if len(collected) >= max_words:
                            break
            if collected:
                with open(full_path, "w", encoding="utf-8") as out:
                    out.write("\n".join(collected))
        except Exception as exc:
            print(f"[warn] en_full stream fallback error: {exc}", file=sys.stderr)

    if os.path.exists(full_path):
        with open(full_path, "r", encoding="utf-8", errors="ignore") as f:
            for idx, line in enumerate(f, start=1):
                w = line.strip().lower()
                if w and w not in ranks:
                    ranks[w] = idx
        print(f"[freq] Loaded {len(ranks):,} frequency ranks from cached 60k list")
        return ranks

    path_50k = os.path.join(cache_dir, "en_50k.txt")
    if not os.path.exists(path_50k):
        download_file(FREQ_EN_50K_URL, path_50k, "HermitDave EN 50k frequency list")
    if os.path.exists(path_50k):
        with open(path_50k, "r", encoding="utf-8", errors="ignore") as f:
            for line in f:
                parts = line.strip().split()
                if parts:
                    w = parts[0].lower()
                    if CLEAN_FREQ_WORD_RE.match(w) and w not in ranks:
                        ranks[w] = len(ranks) + 1
                        if len(ranks) >= max_words:
                            break
    print(f"[freq] Loaded {len(ranks):,} frequency ranks (50k fallback)")
    return ranks


def load_tatoeba_pairs(cache_dir: str, max_pairs: int = 160_000) -> tuple:
    """
    Loads English <-> Arabic Tatoeba exports.
    Returns (word_examples: dict[str, list[(eng, ara)]], short_en_to_ar: dict[str, str]).
    """
    eng_path = os.path.join(cache_dir, "eng_sentences.tsv.bz2")
    ara_path = os.path.join(cache_dir, "ara_sentences.tsv.bz2")
    links_path = os.path.join(cache_dir, "links.tar.bz2")

    ok = (
        (os.path.exists(eng_path) or download_file(TATOEBA_ENG_URL, eng_path, "Tatoeba ENG"))
        and (os.path.exists(ara_path) or download_file(TATOEBA_ARA_URL, ara_path, "Tatoeba ARA"))
        and (os.path.exists(links_path) or download_file(TATOEBA_LINKS_URL, links_path, "Tatoeba links"))
    )
    if not ok:
        return {}, {}

    ara_map = {}
    try:
        with bz2.open(ara_path, "rt", encoding="utf-8", errors="ignore") as f:
            for line in f:
                parts = line.rstrip("\n").split("\t")
                if len(parts) >= 3 and len(parts[2]) <= 130:
                    ara_map[parts[0]] = parts[2].strip()
    except Exception as exc:
        print(f"[warn] Tatoeba ARA parse error: {exc}", file=sys.stderr)
        return {}, {}

    eng_ids_needed = {}
    try:
        with tarfile.open(links_path, "r:bz2") as tf:
            for member in tf:
                if member.isfile():
                    f = tf.extractfile(member)
                    if f is None:
                        continue
                    for raw in io.TextIOWrapper(f, encoding="utf-8", errors="ignore"):
                        parts = raw.rstrip("\n").split("\t")
                        if len(parts) >= 2 and parts[1] in ara_map:
                            eng_ids_needed.setdefault(parts[0], parts[1])
                            if len(eng_ids_needed) >= max_pairs:
                                break
                    break
    except Exception as exc:
        print(f"[warn] Tatoeba links parse error: {exc}", file=sys.stderr)
        return {}, {}

    word_examples = defaultdict(list)
    short_en_to_ar = {}
    try:
        with bz2.open(eng_path, "rt", encoding="utf-8", errors="ignore") as f:
            for line in f:
                parts = line.rstrip("\n").split("\t")
                if len(parts) < 3:
                    continue
                sid = parts[0]
                if sid not in eng_ids_needed:
                    continue
                eng_sent = clean_text(parts[2], 125)
                ara_sent = clean_text(ara_map.get(eng_ids_needed[sid], ""), 125)
                if not eng_sent or not ara_sent or not has_arabic(ara_sent):
                    continue
                eng_norm = eng_sent.lower().rstrip(".!?")
                tokens = re.findall(r"[a-z']+", eng_norm)
                if 1 <= len(tokens) <= 3 and eng_norm not in short_en_to_ar and len(ara_sent) <= 64:
                    short_en_to_ar[eng_norm] = ara_sent
                for tok in set(tokens):
                    if len(tok) >= 2 and len(word_examples[tok]) < 3:
                        word_examples[tok].append((eng_sent, ara_sent))
                if 2 <= len(tokens) <= 6 and len(word_examples[eng_norm]) < 2:
                    word_examples[eng_norm].append((eng_sent, ara_sent))
    except Exception as exc:
        print(f"[warn] Tatoeba ENG parse error: {exc}", file=sys.stderr)

    print(f"[tatoeba] Indexed bilingual examples for {len(word_examples):,} keys ({len(short_en_to_ar):,} short EN->AR pairs)")
    return word_examples, short_en_to_ar


def load_omwn_arabic_index(cache_dir: str) -> tuple:
    """
    Loads Open Multilingual WordNet Arabic (`omw-1.4` + `wn-data-arb.tab`) BEFORE streaming Kaikki EN,
    so we know every English word that has a valid OMWN Arabic translation and can look up
    (word, pos) -> Arabic equivalents directly.
    """
    omwn_synset_ar = defaultdict(list)  # offset_key ("01234567-v") -> [ar_words]
    omwn_en_words = set()
    omwn_en_pos_ar = defaultdict(list)  # (en_lower, pos_full) -> [ar_words]
    omwn_all_synsets = []               # list of tuples for WordNet enrichment

    try:
        import nltk
        nltk_data = os.path.join(cache_dir, "nltk_data")
        os.makedirs(nltk_data, exist_ok=True)
        nltk.data.path.insert(0, nltk_data)
        nltk.download("wordnet", download_dir=nltk_data, quiet=True)
        nltk.download("omw-1.4", download_dir=nltk_data, quiet=True)
        from nltk.corpus import wordnet as wn
    except Exception as exc:
        print(f"[warn] NLTK WordNet unavailable: {exc}", file=sys.stderr)
        return omwn_synset_ar, omwn_en_words, omwn_en_pos_ar, omwn_all_synsets

    # Load omwn/omw-data wn-data-arb.tab first (often has extra vocalized forms!)
    tab_path = os.path.join(cache_dir, "wn-data-arb.tab")
    if os.path.exists(tab_path) or download_file(OMWN_ARB_URL, tab_path, "OMWN Arabic tab"):
        with open(tab_path, "r", encoding="utf-8", errors="ignore") as f:
            for line in f:
                if line.startswith("#") or "\t" not in line:
                    continue
                parts = line.rstrip("\n").split("\t")
                if len(parts) < 3:
                    continue
                syn_id, rel, val = parts[0].strip(), parts[1].strip(), parts[2].strip()
                if rel.endswith("lemma") and has_arabic(val) and len(val) <= 64:
                    if val not in omwn_synset_ar[syn_id]:
                        omwn_synset_ar[syn_id].append(val)

    pos_map = {"n": "noun", "v": "verb", "a": "adjective", "s": "adjective", "r": "adverb"}
    for synset in wn.all_synsets():
        pos_full = pos_map.get(synset.pos(), "word")
        offset_key = f"{synset.offset():08d}-{synset.pos()}"
        try:
            for a in synset.lemma_names("arb"):
                ac = a.replace("_", " ").strip()
                if ac and has_arabic(ac) and len(ac) <= 64 and ac not in omwn_synset_ar[offset_key]:
                    omwn_synset_ar[offset_key].append(ac)
        except Exception:
            pass
        arb_list = omwn_synset_ar.get(offset_key, [])
        definition = clean_text(synset.definition() or "", 180)
        examples = [clean_text(ex, 125) for ex in (synset.examples() or [])[:1] if ex]
        eng_lemmas = [l.name().replace("_", " ").strip().lower() for l in synset.lemmas()]
        ants = []
        for l in synset.lemmas():
            for ant in l.antonyms()[:4]:
                an = ant.name().replace("_", " ").strip().lower()
                if an and an not in ants:
                    ants.append(an)
        omwn_all_synsets.append((offset_key, pos_full, definition, examples, eng_lemmas, arb_list, ants))
        if arb_list:
            voc_arbs = [a for a in arb_list if has_arabic(a) and has_diacritics(a)]
            dedup_arbs = []
            seen_skel_omwn = set()
            for aw in voc_arbs + [a for a in arb_list if a not in voc_arbs]:
                nk_aw = normalize_arabic_key(aw)
                if nk_aw and nk_aw not in seen_skel_omwn:
                    seen_skel_omwn.add(nk_aw)
                    dedup_arbs.append(aw)
            for en_l in eng_lemmas:
                if ASCII_WORD_RE.match(en_l):
                    omwn_en_words.add(en_l)
                    bucket = omwn_en_pos_ar[(en_l, pos_full)]
                    for aw in dedup_arbs[:8]:
                        if aw not in bucket and len(bucket) < 12:
                            bucket.append(aw)

    print(
        f"[omwn] Indexed {len(omwn_synset_ar):,} Arabic synsets covering "
        f"{len(omwn_en_words):,} English lemmas"
    )
    return omwn_synset_ar, omwn_en_words, omwn_en_pos_ar, omwn_all_synsets


# ==============================================================================
# Round-Trip Definition Translator (Local Argos OPUS-MT + Gloss Verifier)
# ==============================================================================

class LocalRoundTripTranslator:
    """
    Translates English sense definitions / idiom explanations / examples into Arabic using
    offline OPUS-MT (`argostranslate`, MIT) ONLY and verifies every translation via an AR->EN
    round-trip semantic + script check. Never translates bare headwords.
    """

    def __init__(self, enable_mt: bool = True):
        self.available = False
        self.en_to_ar = None
        self.ar_to_en = None
        self.cache = {}
        self.translated_ok = 0
        self.rejected_round_trip = 0
        if enable_mt:
            self._init_argos()

    def _init_argos(self):
        try:
            import argostranslate.package
            import argostranslate.translate

            installed = argostranslate.translate.get_installed_languages()
            codes = {lang.code for lang in installed}
            if "en" not in codes or "ar" not in codes:
                print("[mt] Installing offline OPUS-MT en<->ar models via argostranslate...")
                argostranslate.package.update_package_index()
                avail = argostranslate.package.get_available_packages()
                for src, tgt in (("en", "ar"), ("ar", "en")):
                    pkg = next((p for p in avail if p.from_code == src and p.to_code == tgt), None)
                    if pkg is not None:
                        argostranslate.package.install_from_path(pkg.download())
                installed = argostranslate.translate.get_installed_languages()

            en_lang = next((l for l in installed if l.code == "en"), None)
            ar_lang = next((l for l in installed if l.code == "ar"), None)
            if en_lang and ar_lang:
                self.en_to_ar = en_lang.get_translation(ar_lang)
                self.ar_to_en = ar_lang.get_translation(en_lang)
                if self.en_to_ar and self.ar_to_en:
                    self.available = True
                    print("[mt] Offline Argos EN<->AR round-trip translator ready.")
        except Exception as exc:
            print(f"[mt] Offline Argos translator unavailable ({exc}); relying on curated/Wiktionary/OMWN sources.")

    @staticmethod
    def _content_tokens(text: str) -> set:
        toks = re.findall(r"[a-z]{3,}", (text or "").lower())
        out = set()
        for t in toks:
            if t in STOPWORDS_EN:
                continue
            # Light stemmer so plural/tense variants match on round-trip
            stem = t
            if stem.endswith("ies") and len(stem) > 4:
                stem = stem[:-3] + "y"
            elif stem.endswith("ing") and len(stem) > 5:
                stem = stem[:-3]
            elif stem.endswith("ed") and len(stem) > 4:
                stem = stem[:-2]
            elif stem.endswith("s") and len(stem) > 4 and not stem.endswith("ss"):
                stem = stem[:-1]
            out.add(stem)
        return out

    @classmethod
    def verify_round_trip(cls, source_en: str, cand_ar: str, back_en: str) -> bool:
        if not cand_ar or not has_arabic(cand_ar):
            return False
        latin_chars = sum(1 for c in cand_ar if ("a" <= c.lower() <= "z"))
        ar_chars = sum(1 for c in cand_ar if "\u0600" <= c <= "\u06FF")
        if ar_chars < 2 or latin_chars > ar_chars * 0.3:
            return False
        if not back_en or len(back_en.strip()) < 2:
            return False
        ratio = len(back_en.strip()) / max(1, len(source_en.strip()))
        if ratio < 0.2 or ratio > 4.0:
            return False

        src_toks = cls._content_tokens(source_en)
        back_toks = cls._content_tokens(back_en)
        if not src_toks:
            return bool(back_en.strip())
        overlap = len(src_toks & back_toks)
        score = overlap / max(1, min(len(src_toks), len(back_toks)))
        if overlap >= 1 and (len(src_toks) <= 3 or score >= 0.2):
            return True
        # Character bigram fallback for morphological variants (e.g., "educate" vs "education")
        for s_w in src_toks:
            for b_w in back_toks:
                if len(s_w) >= 4 and len(b_w) >= 4 and s_w[:4] == b_w[:4]:
                    return True
        return False

    @staticmethod
    def infer_domain(text_or_tags) -> str:
        blob = " ".join(text_or_tags).lower() if isinstance(text_or_tags, (list, set, tuple)) else str(text_or_tags or "").lower()
        for dom in DOMAIN_GLOSSARY.keys():
            if dom in blob:
                return dom
        return ""

    def translate_definition_verified(self, definition_en: str, domain_hint: str = "") -> str:
        """
        Translates an English sense definition or example sentence into Arabic, verifies it
        with AR->EN round-trip check, honors domain glossary terms when applicable, and
        applies selective Arabic diacritization + Bidi isolation.
        Returns "" if unavailable or round-trip fails.
        """
        src = clean_text(definition_en, 180)
        if not src:
            return ""
        cache_key = f"{domain_hint}|{src}"
        if cache_key in self.cache:
            return self.cache[cache_key]
        if domain_hint and domain_hint in DOMAIN_GLOSSARY:
            low_src = src.strip().lower().rstrip(".")
            if low_src in DOMAIN_GLOSSARY[domain_hint]:
                val = isolate_bidi_latin(DOMAIN_GLOSSARY[domain_hint][low_src])
                self.cache[cache_key] = val
                return val
        if not self.available:
            return ""
        try:
            cand_ar = clean_text(self.en_to_ar.translate(src), 180)
            if not cand_ar or not has_arabic(cand_ar):
                self.cache[cache_key] = ""
                self.rejected_round_trip += 1
                return ""
            back_en = clean_text(self.ar_to_en.translate(cand_ar), 180)
            if self.verify_round_trip(src, cand_ar, back_en):
                diac = isolate_bidi_latin(selective_diacritize_arabic(cand_ar))
                self.cache[cache_key] = diac
                self.translated_ok += 1
                return diac
            self.cache[cache_key] = ""
            self.rejected_round_trip += 1
            return ""
        except Exception:
            self.cache[cache_key] = ""
            self.rejected_round_trip += 1
            return ""


# ==============================================================================
# Core Stream Processors
# ==============================================================================

POS_CANON_MAP = {
    "n": "noun", "noun": "noun", "name": "noun", "proper noun": "noun", "prop": "noun",
    "v": "verb", "vi": "verb", "vt": "verb", "verb": "verb",
    "adj": "adjective", "adjective": "adjective", "a": "adjective", "s": "adjective",
    "adv": "adverb", "adverb": "adverb", "r": "adverb",
    "prep": "preposition", "preposition": "preposition",
    "conj": "conjunction", "conjunction": "conjunction",
    "pron": "pronoun", "pronoun": "pronoun",
    "intj": "interjection", "interj": "interjection", "interjection": "interjection",
    "num": "numeral", "numeral": "numeral",
    "part": "particle", "particle": "particle",
    "det": "determiner", "determiner": "determiner",
    "phr": "phrase", "phrase": "phrase", "idiom": "idiom", "proverb": "proverb",
}


def normalize_pos_tag(pos: str) -> str:
    p = (pos or "").strip().lower()
    return POS_CANON_MAP.get(p, p)


def _clean_en_lookup_key(text: str) -> str:
    t = re.sub(r"\([^)]*\)", " ", (text or "").strip().lower())
    t = re.sub(r"[\"'`]+", "", t)
    t = re.sub(r"\s+", " ", t).strip(" .,;:!?-")
    if t.startswith("to "):
        t = t[3:].strip()
    return t


def _extract_en_lemmas_from_gloss(eng_gloss: str) -> list:
    cleaned = re.sub(r"\([^)]*\)", " ", eng_gloss or "")
    out = []
    seen = set()
    for seg in re.split(r"[,;/]", cleaned):
        raw = re.sub(r"\s+", " ", seg.strip().lower()).strip(" .,;:!?\"'")
        if not raw:
            continue
        is_to = raw.startswith("to ") and 2 <= len(raw.split()) <= 3
        no_to = raw[3:].strip() if raw.startswith("to ") else raw
        if (
            2 <= len(no_to) <= 36
            and ASCII_WORD_RE.match(no_to)
            and (" " not in no_to or is_to)
        ):
            disp = raw if is_to else no_to
            key = (disp, no_to)
            if key not in seen:
                seen.add(key)
                out.append(key)
    return out


def _record_voc_profile(
    voc_gloss_profiles: dict,
    voc_word: str,
    pos: str = "",
    gloss_text: str = "",
    en_key: str = "",
):
    if voc_gloss_profiles is None:
        return
    v = (voc_word or "").strip()
    if not v or not has_arabic(v) or not has_diacritics(v):
        return
    nk = normalize_arabic_key(v)
    if not nk:
        return
    prof = voc_gloss_profiles[(nk, v)]
    npos = normalize_pos_tag(pos)
    if npos:
        prof["pos"].add(npos)
    if gloss_text:
        prof["tokens"].update(LocalRoundTripTranslator._content_tokens(gloss_text))
    ek = _clean_en_lookup_key(en_key)
    if ek:
        prof["tokens"].update(LocalRoundTripTranslator._content_tokens(ek))
        pairs = prof.setdefault("pairs", set())
        pairs.add((ek, npos))


def abbreviate_pos(pos: str) -> str:
    p = (pos or "").strip().lower()
    mapping = {
        "verb": "v.", "noun": "n.", "adjective": "adj.", "adj": "adj.",
        "adverb": "adv.", "adv": "adv.", "preposition": "prep.",
        "conjunction": "conj.", "pronoun": "pron.", "interjection": "interj.",
        "determiner": "det.", "particle": "part.", "numeral": "num.",
        "idiom": "idiom", "phrase": "phr.", "proverb": "prov.",
    }
    return mapping.get(p, "")


def _pick_arabic_translation_text(tr: dict) -> str:
    """Picks vocalized Arabic form from Wiktionary translation object (`word` / `alt`) when present."""
    w = (tr.get("word") or "").strip()
    alt = (tr.get("alt") or "").strip()
    candidates = [x for x in (w, alt) if x and has_arabic(x) and len(x) <= 64]
    if not candidates:
        return ""
    for c in candidates:
        if has_diacritics(c):
            return c
    return candidates[0]


def extract_arabic_glosses(entry: dict) -> dict:
    by_sense = defaultdict(list)

    def _collect(tr_list, fallback_sense_key: str = ""):
        by_skel = {}
        ordered_keys = []
        for tr in tr_list or []:
            if not (tr.get("code") == "ar" or tr.get("lang") == "Arabic"):
                continue
            word = _pick_arabic_translation_text(tr)
            if not word:
                continue
            sense_key = (tr.get("sense") or fallback_sense_key or "").strip().lower()
            nk = normalize_arabic_key(word)
            pair_k = (sense_key, nk)
            if pair_k not in by_skel:
                by_skel[pair_k] = word
                ordered_keys.append(pair_k)
            elif has_diacritics(word) and not has_diacritics(by_skel[pair_k]):
                by_skel[pair_k] = word
        for sk, nk in ordered_keys:
            chosen = by_skel[(sk, nk)]
            if chosen not in by_sense[sk]:
                by_sense[sk].append(chosen)

    _collect(entry.get("translations") or [])
    for s in entry.get("senses") or []:
        glosses = s.get("glosses") or s.get("raw_glosses") or []
        g_key = clean_text(glosses[0], 100).lower() if glosses else ""
        _collect(s.get("translations") or [], fallback_sense_key=g_key)
    return by_sense


def detect_idiom_category(word: str, pos: str, tags: list, eng_def: str = "") -> str:
    p = (pos or "").lower()
    tag_set = {t.lower() for t in tags}
    words = (word or "").strip().lower().split()
    def_l = (eng_def or "").lower()
    if "proverb" in p or "proverb" in tag_set:
        return "IDIOM"
    if "idiomatic" in tag_set or "idiom" in tag_set or "figurative" in tag_set or p == "idiom":
        return "IDIOM"
    if "phrasal" in tag_set or "phrasal verb" in def_l or (
        p == "verb" and len(words) in (2, 3) and words[-1] in PARTICLE_WORDS
    ):
        return "PHRASAL_VERB"
    if p == "verb":
        return "PHRASAL_VERB" if len(words) <= 3 else "IDIOM"
    if len(words) >= 3 and p in ("phrase", "prep_phrase", "word", ""):
        return "IDIOM"
    return "COMPOUND" if p in ("noun", "adjective", "adj", "adverb", "adv") else "PHRASE"


def _extract_kaikki_ar_canonical_and_inflections(obj: dict, raw_word: str) -> tuple:
    """
    Returns (canonical_voc_word, inflections_list) from Kaikki Arabic/Egyptian entry `forms`
    & `head_templates`, preserving ONLY forms that genuinely carry Arabic diacritics
    (including conjugations, plurals, participles, verbal nouns, and alt forms).
    """
    raw_norm = normalize_arabic_key(raw_word)
    canonical = ""
    if has_diacritics(raw_word):
        canonical = raw_word

    inflections = []
    seen_inf = set()
    skip_tags = {"romanization", "table-tags", "inflection-template", "class", "auxiliary"}
    priority_inf_tags = {
        "plural", "feminine", "masculine", "dual", "verbal-noun",
        "active-participle", "passive-participle", "participle",
        "past", "imperfect", "non-past", "present", "imperative",
        "subjunctive", "jussive", "passive", "alternative", "alt-of",
        "active", "perfect", "future", "elative", "diminutive",
    }

    for frm in (obj.get("forms") or [])[:256]:
        fw = (frm.get("form") or "").strip()
        if not fw or len(fw) > 56 or not has_arabic(fw):
            continue
        ftags = {str(t).lower() for t in (frm.get("tags") or [])}
        if ftags & skip_tags:
            continue
        if len(fw.split()) > 3:
            continue
        if "canonical" in ftags and has_diacritics(fw):
            if not canonical or normalize_arabic_key(fw) == raw_norm:
                canonical = fw
            continue
        if not has_diacritics(fw):
            continue
        if not canonical and normalize_arabic_key(fw) == raw_norm:
            canonical = fw
        nf = normalize_arabic_key(fw)
        if nf and (nf, fw) not in seen_inf:
            seen_inf.add((nf, fw))
            lbl_parts = [
                t for t in (
                    "past", "imperfect", "imperative", "plural", "feminine",
                    "masculine", "dual", "participle", "verbal-noun", "alternative"
                )
                if t in ftags
            ]
            if not lbl_parts and (ftags & priority_inf_tags):
                lbl_parts = sorted(ftags & priority_inf_tags)[:2]
            inflections.append((fw, ", ".join(lbl_parts[:2]) or "form"))

    for ht_list_key in ("head_templates", "inflection_templates"):
        for ht in (obj.get(ht_list_key) or [])[:6]:
            args = ht.get("args") or {}
            if not canonical:
                for k in ("1", "head", "head2", "2"):
                    cand = str(args.get(k) or "").strip()
                    if cand and has_arabic(cand) and has_diacritics(cand) and normalize_arabic_key(cand) == raw_norm:
                        canonical = cand
                        break
            for k in ("pl", "pl2", "pl3", "f", "m", "vn", "past", "nonpast", "impf", "2", "3"):
                cand = str(args.get(k) or "").strip()
                if not cand or len(cand) > 56 or not has_arabic(cand) or not has_diacritics(cand):
                    continue
                if len(cand.split()) > 3:
                    continue
                nf = normalize_arabic_key(cand)
                if nf and (nf, cand) not in seen_inf:
                    seen_inf.add((nf, cand))
                    inflections.append((cand, k))

    return canonical or raw_word, inflections


def process_kaikki_arabic(gz_path: str, freq_ranks: dict, words_map: dict, reverse_ar: dict) -> tuple:
    """
    Streams Kaikki Arabic dump, preserving EVERY Arabic headword that has >= 1 clean English gloss,
    extracting Wiktionary vocalized canonical headwords, alt forms, plurals, and full conjugation
    tables. Returns `(kaikki_ar_en_to_ar, voc_gloss_profiles)`.
    """
    kaikki_ar_en_to_ar = defaultdict(list)
    voc_gloss_profiles = defaultdict(lambda: {"pos": set(), "tokens": set(), "pairs": set()})
    if not gz_path or not os.path.exists(gz_path):
        return kaikki_ar_en_to_ar, voc_gloss_profiles
    print("[kaikki-ar] Streaming Arabic Wiktionary dump...")
    line_count = 0
    kept_ar_entries = 0
    kept_conj_forms = 0
    with gzip.open(gz_path, "rt", encoding="utf-8", errors="ignore") as f:
        for raw_line in f:
            line_count += 1
            if line_count % 100_000 == 0:
                print(
                    f"[kaikki-ar] Processed {line_count:,} lines | ar_kept={kept_ar_entries:,}, "
                    f"conj_forms={kept_conj_forms:,}, reverse_ar={len(reverse_ar):,}"
                )
            try:
                obj = json.loads(raw_line)
            except Exception:
                continue

            raw_word = (obj.get("word") or "").strip()
            if not raw_word or not has_arabic(raw_word) or len(raw_word) > 64:
                continue
            pos = (obj.get("pos") or "word").strip().lower()
            if pos in ("symbol", "character", "punct"):
                continue
            npos = normalize_pos_tag(pos)

            voc_word, inflections = _extract_kaikki_ar_canonical_and_inflections(obj, raw_word)
            norm_ar = normalize_arabic_key(voc_word)
            if not norm_ar:
                continue

            ar_senses = []
            entry_en_candidates = []
            all_sense_glosses = []
            for s in (obj.get("senses") or [])[:24]:
                s_tags = {str(t).lower() for t in (s.get("tags") or [])}
                if s_tags & {"archaic", "obsolete", "misspelling", "form-of"}:
                    continue
                glosses = s.get("glosses") or s.get("raw_glosses") or []
                if not glosses:
                    continue
                eng_gloss = clean_text(glosses[0], 170)
                if not eng_gloss or "form of " in eng_gloss.lower():
                    continue
                all_sense_glosses.append(eng_gloss)
                ar_senses.append({"pos": pos, "def": eng_gloss, "ar": voc_word})
                if has_diacritics(voc_word):
                    _record_voc_profile(voc_gloss_profiles, voc_word, npos, eng_gloss)

                # Reverse index & EN<-AR mapping
                for cand, en_key in _extract_en_lemmas_from_gloss(eng_gloss):
                    rank = freq_ranks.get(en_key, 999999)
                    entry_en_candidates.append((cand, en_key, rank, eng_gloss[:120]))
                    if has_diacritics(voc_word):
                        _record_voc_profile(voc_gloss_profiles, voc_word, npos, eng_gloss, en_key)
                    bucket = reverse_ar[(norm_ar, voc_word)]
                    if cand not in bucket and len(bucket) < MAX_REVERSE_MATCHES:
                        bucket[cand] = {
                            "en": cand,
                            "pos": pos,
                            "def": eng_gloss[:140],
                            "rank": rank,
                            "src": "wiktionary",
                        }
                    if has_diacritics(voc_word) or not kaikki_ar_en_to_ar[(en_key, pos)]:
                        for pk in (pos, npos, "*"):
                            hint_bucket = kaikki_ar_en_to_ar[(en_key, pk)]
                            if has_diacritics(voc_word) and voc_word not in hint_bucket:
                                hint_bucket.insert(0, voc_word)
                            elif voc_word not in hint_bucket and len(hint_bucket) < 8:
                                hint_bucket.append(voc_word)

            if ar_senses:
                kept_ar_entries += 1
                key = f"ar:{voc_word}"
                best_rank = min((x[2] for x in entry_en_candidates), default=100000)

                # Always register vocalized inflections/plurals/alt-forms in voc_gloss_profiles,
                # and index key forms into reverse_ar for frequent verbs/nouns/adjectives
                structured_ar_forms = []
                combined_gloss = " ".join(all_sense_glosses[:4])
                if inflections:
                    best_en_tuple = min(entry_en_candidates, key=lambda x: x[2]) if entry_en_candidates else None
                    for fw, flbl in inflections:
                        nf = normalize_arabic_key(fw)
                        if not nf:
                            continue
                        _record_voc_profile(
                            voc_gloss_profiles,
                            fw,
                            npos,
                            combined_gloss,
                            best_en_tuple[1] if best_en_tuple else "",
                        )
                        if len(structured_ar_forms) < 12:
                            structured_ar_forms.append({"form": fw, "label": flbl})
                    if entry_en_candidates:
                        best_en, best_en_key, b_rank, b_gloss = best_en_tuple
                        is_freq_verb = (npos == "verb" and b_rank <= 30_000)
                        max_inf_rev = 24 if is_freq_verb else (10 if npos in ("noun", "adjective") else 4)
                        added_rev = 0
                        for fw, flbl in inflections:
                            if added_rev >= max_inf_rev:
                                break
                            if not is_freq_verb and not any(
                                k in flbl for k in ("plural", "feminine", "participle", "verbal-noun", "alternative", "dual", "pl", "vn")
                            ):
                                continue
                            nf = normalize_arabic_key(fw)
                            if not nf:
                                continue
                            ibucket = reverse_ar[(nf, fw)]
                            if best_en not in ibucket and len(ibucket) < MAX_REVERSE_MATCHES:
                                ibucket[best_en] = {
                                    "en": best_en,
                                    "pos": pos,
                                    "def": b_gloss,
                                    "rank": min(999999, b_rank + 150),
                                    "src": "wiktionary_form",
                                }
                                added_rev += 1
                                kept_conj_forms += 1

                existing = words_map.get(key)
                if existing is None:
                    new_w = {
                        "word": voc_word,
                        "lang": "ar",
                        "rank": min(100000, best_rank),
                        "senses": ar_senses[:MAX_SENSES_PER_WORD],
                    }
                    if structured_ar_forms:
                        new_w["forms"] = structured_ar_forms
                    words_map[key] = new_w
                else:
                    if best_rank < existing.get("rank", 100000):
                        existing["rank"] = best_rank
                    for ps in ar_senses:
                        if len(existing["senses"]) < MAX_SENSES_PER_WORD:
                            existing["senses"].append(ps)
                    if structured_ar_forms and not existing.get("forms"):
                        existing["forms"] = structured_ar_forms

    print(
        f"[kaikki-ar] Finished: kept {kept_ar_entries:,} Arabic headwords "
        f"(vocalized conjugation/plural forms={kept_conj_forms:,})"
    )
    return kaikki_ar_en_to_ar, voc_gloss_profiles


def process_kaikki_egyptian_arabic(
    gz_path: str,
    freq_ranks: dict,
    words_map: dict,
    reverse_ar: dict,
    voc_gloss_profiles: dict = None,
) -> int:
    if not gz_path or not os.path.exists(gz_path):
        return 0
    print("[kaikki-arz] Streaming Egyptian Arabic Wiktionary dump...")
    added = 0
    with gzip.open(gz_path, "rt", encoding="utf-8", errors="ignore") as f:
        for raw_line in f:
            try:
                obj = json.loads(raw_line)
            except Exception:
                continue
            raw_word = (obj.get("word") or "").strip()
            if not raw_word or not has_arabic(raw_word) or len(raw_word) > 64:
                continue
            voc_word, inflections = _extract_kaikki_ar_canonical_and_inflections(obj, raw_word)
            norm_ar = normalize_arabic_key(voc_word)
            if not norm_ar:
                continue
            pos = (obj.get("pos") or "word").strip().lower()
            npos = normalize_pos_tag(pos)
            entry_key = f"ar:{voc_word}"
            for s in (obj.get("senses") or [])[:12]:
                glosses = s.get("glosses") or s.get("raw_glosses") or []
                if not glosses:
                    continue
                eng_gloss = clean_text(glosses[0], 170)
                if not eng_gloss:
                    continue
                if has_diacritics(voc_word):
                    _record_voc_profile(voc_gloss_profiles, voc_word, npos, eng_gloss)
                    for fw, _flbl in inflections:
                        _record_voc_profile(voc_gloss_profiles, fw, npos, eng_gloss)
                tags = ["colloquial", "egyptian"]
                w_entry = words_map.setdefault(
                    entry_key,
                    {"word": voc_word, "lang": "ar", "rank": 220, "senses": []},
                )
                if len(w_entry["senses"]) < MAX_SENSES_PER_WORD:
                    w_entry["senses"].append({"pos": pos, "def": eng_gloss, "ar": voc_word, "tags": tags})
                col_list = w_entry.setdefault("colloquialArabic", [])
                if not any(c.get("arabic") == voc_word and c.get("glossEn") == eng_gloss for c in col_list):
                    col_list.append({
                        "dialect": "egyptian",
                        "arabic": voc_word,
                        "arabicNormalized": norm_ar,
                        "glossEn": eng_gloss,
                        "msaEquivalent": "",
                        "exampleAr": "",
                        "exampleEn": "",
                        "partOfSpeech": pos,
                        "source": "wiktionary_arz",
                    })
                bucket = reverse_ar[(norm_ar, voc_word)]
                for cand, en_key in _extract_en_lemmas_from_gloss(eng_gloss):
                    if has_diacritics(voc_word):
                        _record_voc_profile(voc_gloss_profiles, voc_word, npos, eng_gloss, en_key)
                    if cand not in bucket and len(bucket) < MAX_REVERSE_MATCHES:
                        bucket[cand] = {
                            "en": cand,
                            "pos": pos,
                            "def": f"[egyptian] {eng_gloss[:125]}",
                            "rank": freq_ranks.get(en_key, 300),
                            "src": "colloquial_egyptian",
                        }
                added += 1
    print(f"[kaikki-arz] Finished: {added:,} Egyptian Arabic senses indexed")
    return added


def process_kaikki_english(
    gz_path: str,
    freq_ranks: dict,
    words_map: dict,
    idioms_map: dict,
    reverse_ar: dict,
    tatoeba_examples: dict,
    tatoeba_en_to_ar: dict = None,
    omwn_en_words: set = None,
    omwn_en_pos_ar: dict = None,
    kaikki_ar_en_to_ar: dict = None,
    counters: dict = None,
    voc_gloss_profiles: dict = None,
):
    """
    Streams Kaikki English dump with STRICT targeted-vocabulary & quality filtering:
      - Keeps ONLY top 60,000 most frequent EN words + words having >=1 Arabic translation
        in Wiktionary, OMWN, or Tatoeba (+ golden verbs & common names).
      - Drops taxonomic, proper-noun, archaic, obsolete, dated, misspelling, eye-dialect entries.
      - Folds ALL multi-word form-of / inflected phrasals into their base phrasal verb.
    """
    print("[kaikki-en] Streaming English Wiktionary dump (targeted 60k + translated vocab)...")
    tatoeba_en_to_ar = tatoeba_en_to_ar or {}
    omwn_en_words = omwn_en_words or set()
    omwn_en_pos_ar = omwn_en_pos_ar or {}
    kaikki_ar_en_to_ar = kaikki_ar_en_to_ar or {}
    if counters is None:
        counters = defaultdict(int)

    kaikki_ar_words = {k[0] for k in kaikki_ar_en_to_ar.keys()}
    folded_phrasal_forms = []  # (base_phrase, form_str, label)
    line_count = 0

    with gzip.open(gz_path, "rt", encoding="utf-8", errors="ignore") as f:
        for raw_line in f:
            line_count += 1
            if line_count % 250_000 == 0:
                print(
                    f"[kaikki-en] Processed {line_count:,} lines | "
                    f"words={len(words_map):,}, idioms={len(idioms_map):,}, "
                    f"dropped_untargeted={counters['removed_untargeted_words']:,}"
                )
            try:
                obj = json.loads(raw_line)
            except Exception:
                continue

            word = (obj.get("word") or "").strip()
            if not word or len(word) > 72:
                continue
            lower = word.lower()
            if not re.match(r"^[a-zA-Z][a-zA-Z0-9' .-]*$", word):
                continue

            pos = (obj.get("pos") or "word").strip().lower()
            npos = normalize_pos_tag(pos)
            senses_raw = obj.get("senses") or []
            if not senses_raw:
                continue

            # Harvest ALL vocalized Arabic translation forms (`word` & `alt`) for disambiguation
            # even if the EN entry itself is filtered or exceeds per-sense caps.
            if voc_gloss_profiles is not None:
                for tr in obj.get("translations") or []:
                    if not (tr.get("code") == "ar" or tr.get("lang") == "Arabic"):
                        continue
                    tr_sense = (tr.get("sense") or "").strip()
                    for cand_field in (tr.get("word"), tr.get("alt")):
                        cw = (cand_field or "").strip()
                        if cw and has_arabic(cw) and has_diacritics(cw) and len(cw) <= 64:
                            _record_voc_profile(voc_gloss_profiles, cw, npos, tr_sense, lower)
                for s_tr_host in senses_raw[:40]:
                    s_gl = (s_tr_host.get("glosses") or s_tr_host.get("raw_glosses") or [""])[0]
                    for tr in s_tr_host.get("translations") or []:
                        if not (tr.get("code") == "ar" or tr.get("lang") == "Arabic"):
                            continue
                        tr_sense = (tr.get("sense") or s_gl or "").strip()
                        for cand_field in (tr.get("word"), tr.get("alt")):
                            cw = (cand_field or "").strip()
                            if cw and has_arabic(cw) and has_diacritics(cw) and len(cw) <= 64:
                                _record_voc_profile(voc_gloss_profiles, cw, npos, tr_sense, lower)

            # Drop proper nouns / symbols / taxonomic names (unless common curated name)
            if pos in PROPER_NOUN_POS and lower not in COMMON_FIRST_NAMES_SET:
                counters["removed_proper_nouns"] += 1
                continue

            all_entry_tags = {str(t).lower() for t in (obj.get("tags") or [])}
            if all_entry_tags & {"taxonomic", "translingual", "obsolete", "archaic", "dated", "misspelling"}:
                if lower not in GOLDEN_VERBS_SET and freq_ranks.get(lower, 999999) > 15_000:
                    counters["removed_rare_taxonomic_words"] += 1
                    continue

            # Extract Arabic translations from Kaikki EN
            tr_by_sense = extract_arabic_glosses(obj)
            all_tr_flat = []
            for lst in tr_by_sense.values():
                for w in lst:
                    if w not in all_tr_flat:
                        all_tr_flat.append(w)

            rank = freq_ranks.get(lower, 999999)
            in_top_60k = rank <= MAX_TOP_FREQ_WORDS
            has_wikt_ar = bool(all_tr_flat) or (lower in kaikki_ar_words)
            has_omwn_ar = lower in omwn_en_words
            has_tatoeba_ar = (lower in tatoeba_en_to_ar) or (lower in tatoeba_examples)
            is_multiword = " " in word

            # Quick targeting gate for single words (keep top 60k OR has Arabic in Wikt/OMWN/Tatoeba OR golden)
            if not is_multiword:
                if not (in_top_60k or has_wikt_ar or has_omwn_ar or lower in GOLDEN_VERBS_SET or lower in COMMON_FIRST_NAMES_SET or lower in tatoeba_en_to_ar):
                    counters["removed_untargeted_words"] += 1
                    continue

            # Extract IPA
            us_ipa = ""
            uk_ipa = ""
            for snd in obj.get("sounds") or []:
                ipa = (snd.get("ipa") or "").strip()
                if not ipa:
                    continue
                tags = {t.lower() for t in (snd.get("tags") or [])}
                if "us" in tags or "general-american" in tags:
                    if not us_ipa:
                        us_ipa = ipa
                elif "uk" in tags or "received-pronunciation" in tags:
                    if not uk_ipa:
                        uk_ipa = ipa
                elif not us_ipa:
                    us_ipa = ipa

            entry_tags = []
            parsed_senses = []
            inflection_links = []
            word_synonyms = []
            word_antonyms = []
            first_eng_def = ""
            first_ar_meaning = ""
            first_ex = ""
            first_ex_ar = ""
            is_idiomatic_entry = pos in ("idiom", "proverb") or bool(
                all_entry_tags & {"idiomatic", "idiom", "proverb", "figurative", "phrasal"}
            )
            form_of_count = 0
            total_gloss_senses = 0
            has_any_form_of_sense = False
            first_fo_base = ""
            first_fo_label = ""

            for s in senses_raw[:80]:
                glosses = s.get("glosses") or s.get("raw_glosses") or []
                if not glosses:
                    continue
                eng_def = clean_text(glosses[0], 180)
                if not eng_def:
                    continue
                total_gloss_senses += 1

                is_fo, fo_label, fo_base = extract_form_of_info(eng_def, s)
                if is_fo and fo_base:
                    has_any_form_of_sense = True
                    if not first_fo_base:
                        first_fo_base, first_fo_label = fo_base, fo_label
                    form_of_count += 1
                    inflection_links.append({"base": fo_base, "label": fo_label, "pos": pos})
                    continue

                s_tags = [str(t) for t in (s.get("tags") or [])]
                s_tag_set = {t.lower() for t in s_tags}
                if is_taxonomic_or_noise_gloss(eng_def, s_tag_set, pos):
                    counters["removed_rare_archaic_senses"] += 1
                    continue

                if not first_eng_def:
                    first_eng_def = eng_def
                all_entry_tags.update(s_tag_set)
                if any(t in ("idiomatic", "idiom", "figurative", "phrasal") for t in s_tag_set):
                    is_idiomatic_entry = True
                if "academic" in s_tag_set and "AWL" not in entry_tags:
                    entry_tags.append("AWL")

                # 1) Match Kaikki EN translations by sense key
                matched_ar = []
                for skey, slist in tr_by_sense.items():
                    if not skey or skey in eng_def.lower():
                        for aw in slist:
                            if aw not in matched_ar:
                                matched_ar.append(aw)
                if not matched_ar and len(parsed_senses) == 0 and all_tr_flat:
                    matched_ar = all_tr_flat[:10]

                # 2) Enrich from OMWN Arabic + Kaikki AR reverse hints if still missing
                if not matched_ar:
                    for aw in (omwn_en_pos_ar.get((lower, npos)) or omwn_en_pos_ar.get((lower, pos), []))[:4]:
                        if aw not in matched_ar:
                            matched_ar.append(aw)
                if not matched_ar:
                    for aw in (kaikki_ar_en_to_ar.get((lower, pos)) or kaikki_ar_en_to_ar.get((lower, npos)) or kaikki_ar_en_to_ar.get((lower, "*"), []))[:4]:
                        if aw not in matched_ar:
                            matched_ar.append(aw)
                if not matched_ar and lower in tatoeba_en_to_ar:
                    matched_ar.append(tatoeba_en_to_ar[lower])

                ar_str = "؛ ".join(matched_ar[:8])
                if ar_str and not first_ar_meaning:
                    first_ar_meaning = ar_str

                examples = []
                for ex_obj in (s.get("examples") or [])[:1]:
                    ex_txt = clean_text(ex_obj.get("text") or "", 125)
                    ex_tr = clean_text(ex_obj.get("translation") or "", 125)
                    if ex_txt:
                        examples.append(ex_txt)
                        if not first_ex:
                            first_ex = ex_txt
                            if ex_tr and has_arabic(ex_tr):
                                first_ex_ar = ex_tr

                syns = [
                    clean_text(x.get("word") or "", 40)
                    for x in (s.get("synonyms") or [])[:8]
                    if (x.get("word") or "").strip()
                ]
                ants = [
                    clean_text(x.get("word") or "", 40)
                    for x in (s.get("antonyms") or [])[:8]
                    if (x.get("word") or "").strip()
                ]
                for x in syns:
                    if x not in word_synonyms and len(word_synonyms) < 16:
                        word_synonyms.append(x)
                for x in ants:
                    if x not in word_antonyms and len(word_antonyms) < 16:
                        word_antonyms.append(x)

                sense_dict = {"pos": pos, "def": eng_def}
                if s_tags:
                    sense_dict["_tags"] = s_tags
                if ar_str:
                    sense_dict["ar"] = ar_str
                if examples:
                    sense_dict["examples"] = examples[:MAX_EXAMPLES_PER_SENSE]
                if syns:
                    sense_dict["synonyms"] = syns
                if ants:
                    sense_dict["antonyms"] = ants
                parsed_senses.append(sense_dict)

                # Populate reverse Arabic index
                for aw in matched_ar[:8]:
                    norm_ar = normalize_arabic_key(aw)
                    if not norm_ar:
                        continue
                    bucket = reverse_ar[(norm_ar, aw)]
                    if len(bucket) < MAX_REVERSE_MATCHES:
                        bucket[lower] = {
                            "en": lower,
                            "pos": pos,
                            "def": clean_text(eng_def, 120),
                            "rank": rank,
                            "src": "wiktionary",
                        }

            all_senses_form_of = total_gloss_senses > 0 and form_of_count == total_gloss_senses

            # Multi-word inflected phrasals -> fold into base phrasal verb, NEVER list separately
            if is_multiword:
                is_infl, base_phr, fo_lbl = resolve_inflected_phrasal_base(
                    phrase=lower,
                    first_def=first_eng_def,
                    has_any_form_of_sense=has_any_form_of_sense or all_senses_form_of,
                    fo_base_hint=first_fo_base,
                    fo_label_hint=first_fo_label,
                )
                if is_infl:
                    folded_phrasal_forms.append((base_phr, lower, fo_lbl))
                    continue

            if not parsed_senses and not inflection_links:
                continue

            if not parsed_senses and inflection_links and not is_multiword:
                w_entry = words_map.setdefault(
                    lower,
                    {"word": lower, "lang": "en", "rank": rank, "senses": []},
                )
                if us_ipa and "phonetic" not in w_entry:
                    w_entry["phonetic"] = us_ipa
                if uk_ipa and "ukIpa" not in w_entry:
                    w_entry["ukIpa"] = uk_ipa
                w_entry["inflectionOf"] = inflection_links[0]
                continue

            if not parsed_senses:
                continue

            # Preserve remaining unmatched Kaikki EN translations onto top sense
            if all_tr_flat and parsed_senses:
                already_ar = set()
                for ps in parsed_senses:
                    if ps.get("ar"):
                        for part in ps["ar"].split("؛"):
                            already_ar.add(part.strip())
                extra_ar = [w for w in all_tr_flat if w not in already_ar]
                if extra_ar:
                    cur = parsed_senses[0].get("ar", "")
                    merged_ar = (cur.split("؛ ") if cur else []) + extra_ar[:12]
                    parsed_senses[0]["ar"] = "؛ ".join(x for x in merged_ar if x)
                    if not first_ar_meaning:
                        first_ar_meaning = parsed_senses[0]["ar"]
                    for aw in extra_ar[:12]:
                        norm_ar = normalize_arabic_key(aw)
                        if norm_ar:
                            bucket = reverse_ar[(norm_ar, aw)]
                            if len(bucket) < MAX_REVERSE_MATCHES:
                                bucket[lower] = {
                                    "en": lower,
                                    "pos": pos,
                                    "def": parsed_senses[0]["def"][:120],
                                    "rank": rank,
                                    "src": "wiktionary",
                                }

            # Route conversational sentences / noise / mnemonics OUT of idioms_map BEFORE inserting
            if is_multiword or is_idiomatic_entry:
                if is_noise_or_mnemonic_idiom(lower, first_eng_def, all_entry_tags, pos):
                    counters["removed_noise_idioms"] += 1
                elif is_useful_conversational_phrase(lower, pos, first_eng_def):
                    if first_ar_meaning:
                        item = {
                            "phrase": word,
                            "ar": isolate_bidi_latin(first_ar_meaning),
                            "ex": first_ex,
                            "exAr": isolate_bidi_latin(first_ex_ar),
                        }
                        # Attach to first matching content verb/noun token in phrase
                        for tok in re.findall(r"[a-z]{3,}", lower):
                            if tok not in STOPWORDS_EN and tok not in ("don", "can"):
                                bucket = words_map.get(tok)
                                if bucket is not None:
                                    up = bucket.setdefault("usefulPhrases", [])
                                    if not any(x["phrase"].lower() == lower for x in up) and len(up) < 12:
                                        up.append(item)
                                break
                elif first_eng_def and not has_any_form_of_sense:
                    cat = detect_idiom_category(lower, pos, list(all_entry_tags) + entry_tags, first_eng_def)
                    if not first_ex and lower in tatoeba_examples:
                        first_ex, first_ex_ar = tatoeba_examples[lower][0]
                    elif not first_ex_ar and first_ex and lower in tatoeba_examples:
                        for tex, tar in tatoeba_examples[lower]:
                            if tar:
                                first_ex_ar = tar
                                break
                    existing_i = idioms_map.get(lower)
                    if existing_i is None:
                        idioms_map[lower] = {
                            "phrase": lower,
                            "def": first_eng_def,
                            "defAr": "",
                            "ar": first_ar_meaning,
                            "ex": first_ex,
                            "exAr": first_ex_ar,
                            "cat": cat,
                            "rank": rank if rank != 999999 else 45000 + len(idioms_map),
                        }
                    else:
                        if not existing_i.get("ar") and first_ar_meaning:
                            existing_i["ar"] = first_ar_meaning
                        if not existing_i.get("ex") and first_ex:
                            existing_i["ex"] = first_ex
                        if not existing_i.get("exAr") and first_ex_ar:
                            existing_i["exAr"] = first_ex_ar
                        if len(first_eng_def) > len(existing_i.get("def", "")):
                            existing_i["def"] = first_eng_def

            # Single words (and idiomatic phrases with rank <= 45k) go into `words_map`
            if (not is_multiword or is_idiomatic_entry or (has_wikt_ar and rank <= 45_000)) and not is_noise_or_mnemonic_idiom(lower, first_eng_def, all_entry_tags, pos) and not is_useful_conversational_phrase(lower, pos, first_eng_def):
                if not parsed_senses[0].get("examples") and lower in tatoeba_examples:
                    parsed_senses[0]["examples"] = [tatoeba_examples[lower][0][0]]

                related_forms = []
                structured_forms = []
                seen_form_keys = set()
                for frm in (obj.get("forms") or [])[:12]:
                    fw = (frm.get("form") or "").strip()
                    if not fw or len(fw) > 40:
                        continue
                    ftags = {str(t).lower() for t in (frm.get("tags") or [])}
                    form_label = ""
                    if "past" in ftags and "participle" in ftags:
                        form_label = "pa. pple."
                    elif "past" in ftags:
                        form_label = "pa. t."
                    elif "third-person" in ftags and "singular" in ftags:
                        form_label = "3rd sg."
                    elif "present" in ftags and "participle" in ftags:
                        form_label = "pres. pple."
                    elif "plural" in ftags:
                        form_label = "pl."
                    elif "comparative" in ftags:
                        form_label = "comp."
                    elif "superlative" in ftags:
                        form_label = "sup."
                    if form_label and (fw.lower() != lower or form_label == "pa. pple."):
                        fk = f"{fw.lower()}|{form_label}"
                        if fk not in seen_form_keys and len(structured_forms) < 8:
                            seen_form_keys.add(fk)
                            structured_forms.append({"form": fw, "label": form_label})
                    if fw.lower() != lower and fw not in related_forms:
                        related_forms.append(fw)

                w_entry = words_map.get(lower)
                if w_entry is None:
                    w_entry = {"word": lower, "lang": "en", "rank": rank, "senses": []}
                    if us_ipa:
                        w_entry["phonetic"] = us_ipa
                    if uk_ipa:
                        w_entry["ukIpa"] = uk_ipa
                    if entry_tags:
                        w_entry["tags"] = entry_tags
                    if structured_forms:
                        w_entry["forms"] = structured_forms
                    if related_forms:
                        w_entry["family"] = related_forms[:6]
                    if word_synonyms:
                        w_entry["synonyms"] = word_synonyms[:16]
                    if word_antonyms:
                        w_entry["antonyms"] = word_antonyms[:16]
                    words_map[lower] = w_entry
                else:
                    if us_ipa and "phonetic" not in w_entry:
                        w_entry["phonetic"] = us_ipa
                    if uk_ipa and "ukIpa" not in w_entry:
                        w_entry["ukIpa"] = uk_ipa
                    if rank < w_entry.get("rank", 999999):
                        w_entry["rank"] = rank
                    if structured_forms:
                        cur_forms = w_entry.setdefault("forms", [])
                        cur_f_keys = {f"{x.get('form', '').lower()}|{x.get('label', '')}" for x in cur_forms}
                        for sf in structured_forms:
                            sfk = f"{sf['form'].lower()}|{sf['label']}"
                            if sfk not in cur_f_keys and len(cur_forms) < 8:
                                cur_f_keys.add(sfk)
                                cur_forms.append(sf)

                for ps in parsed_senses:
                    if len(w_entry["senses"]) < 40:
                        w_entry["senses"].append(ps)

    # Fold collected multi-word inflections onto base phrasal verb entries
    for base_phr, form_phr, fo_lbl in folded_phrasal_forms:
        _attach_folded_form(base_phr, form_phr, fo_lbl, idioms_map, words_map, counters)

    print(
        f"[kaikki-en] Finished: {len(words_map):,} words, {len(idioms_map):,} idioms, "
        f"{len(reverse_ar):,} reverse AR forms | folded_phrasals={counters['folded_inflected_idioms']:,}"
    )


def _attach_folded_form(
    base_phr: str,
    form_phr: str,
    fo_lbl: str,
    idioms_map: dict,
    words_map: dict,
    counters: dict,
):
    counters["folded_inflected_idioms"] += 1
    target = idioms_map.get(base_phr)
    if target is not None:
        forms = target.setdefault("forms", [])
        if not any(f.get("form") == form_phr for f in forms) and len(forms) < 8:
            forms.append({"form": form_phr, "label": fo_lbl or "form"})
    w_target = words_map.get(base_phr)
    if w_target is not None:
        forms = w_target.setdefault("forms", [])
        if not any(f.get("form") == form_phr for f in forms) and len(forms) < 8:
            forms.append({"form": form_phr, "label": fo_lbl or "form"})
    # Ensure inflected phrase NEVER sits in idioms_map as a separate entry
    idioms_map.pop(form_phr, None)


def fold_and_prune_inflected_idioms(idioms_map: dict, words_map: dict, counters: dict):
    """
    Global post-pass (runs AFTER Kaikki + WordNet enrichment) that guarantees zero
    inflected-idiom leaks ('divided up', 'shared out', 'taken up', 'heated up',
    'taken with', 'taken for granted', 'played out', 'going away', 'digging up',
    'running away', 'eats with', ...) remain as standalone idioms, folding them into base.
    """
    known_bases = set(idioms_map.keys())
    to_fold = []
    for phrase, meta in list(idioms_map.items()):
        if phrase in CURATED_CORE_IDIOMS:
            continue
        is_infl, base_phr, fo_lbl = resolve_inflected_phrasal_base(
            phrase=phrase,
            first_def=meta.get("def", ""),
            has_any_form_of_sense=False,
            known_base_phrases=known_bases,
        )
        if is_infl:
            to_fold.append((phrase, base_phr, fo_lbl))

    for phrase, base_phr, fo_lbl in to_fold:
        _attach_folded_form(base_phr, phrase, fo_lbl, idioms_map, words_map, counters)
        # Also remove from words_map if it crept in as a standalone multi-word headword
        if " " in phrase:
            words_map.pop(phrase, None)


def enrich_with_wordnet_and_omwn(
    freq_ranks: dict,
    words_map: dict,
    idioms_map: dict,
    reverse_ar: dict,
    omwn_all_synsets: list,
    omwn_en_pos_ar: dict,
    kaikki_ar_en_to_ar: dict,
    tatoeba_examples: dict,
    voc_gloss_profiles: dict = None,
):
    print("[wordnet+omwn] Enriching kept entries & idioms from WordNet + OMWN Arabic...")
    for offset_key, pos_full, definition, examples, eng_lemmas, arb_list, ants in omwn_all_synsets:
        # Prioritize vocalized OMWN lemmas FIRST and deduplicate per skeleton within the synset
        raw_ar_clean = [a for a in arb_list if has_arabic(a) and len(a) <= 64]
        raw_ar_clean.sort(key=lambda a: (0 if has_diacritics(a) else 1, a))
        by_norm = {}
        ar_list_clean = []
        for a in raw_ar_clean:
            nk = normalize_arabic_key(a)
            if not nk:
                continue
            if nk not in by_norm:
                by_norm[nk] = a
                ar_list_clean.append(a)
        ar_str = "؛ ".join(ar_list_clean[:6])

        # Register ALL vocalized OMWN lemmas into voc_gloss_profiles for ambiguous skeleton disambiguation
        if voc_gloss_profiles is not None and ar_list_clean:
            for ar_word in ar_list_clean:
                if has_diacritics(ar_word):
                    _record_voc_profile(voc_gloss_profiles, ar_word, pos_full, definition)
                    for en_l in eng_lemmas:
                        if ASCII_WORD_RE.match(en_l):
                            _record_voc_profile(voc_gloss_profiles, ar_word, pos_full, definition, en_l)

        # Populate OMWN Arabic -> English reverse index ONLY for kept/top EN lemmas
        if ar_list_clean:
            for ar_word in ar_list_clean[:8]:
                norm_ar = normalize_arabic_key(ar_word)
                if not norm_ar:
                    continue
                bucket = reverse_ar[(norm_ar, ar_word)]
                for en_l in eng_lemmas:
                    if ASCII_WORD_RE.match(en_l) and (en_l in words_map or freq_ranks.get(en_l, 999999) <= MAX_TOP_FREQ_WORDS):
                        if en_l not in bucket and len(bucket) < MAX_REVERSE_MATCHES:
                            bucket[en_l] = {
                                "en": en_l,
                                "pos": pos_full,
                                "def": definition[:120],
                                "rank": freq_ranks.get(en_l, 999999),
                                "src": "omwn",
                            }

        # Populate WordNet multi-word expressions into idioms_map ONLY when we have Arabic or real examples
        for en_l in eng_lemmas:
            if " " in en_l and ASCII_WORD_RE.match(en_l) and definition:
                existing = idioms_map.get(en_l)
                ex_txt = examples[0] if examples else ""
                ex_ar = ""
                if en_l in tatoeba_examples:
                    if not ex_txt:
                        ex_txt = tatoeba_examples[en_l][0][0]
                    ex_ar = tatoeba_examples[en_l][0][1]
                if existing is not None:
                    if not existing.get("ar") and ar_str:
                        existing["ar"] = ar_str
                    if not existing.get("ex") and ex_txt:
                        existing["ex"] = ex_txt
                    if not existing.get("exAr") and ex_ar:
                        existing["exAr"] = ex_ar
                elif ar_str or (pos_full == "verb" and ex_txt):
                    idioms_map[en_l] = {
                        "phrase": en_l,
                        "def": definition,
                        "defAr": "",
                        "ar": ar_str,
                        "ex": ex_txt,
                        "exAr": ex_ar,
                        "cat": "PHRASAL_VERB" if pos_full == "verb" else "PHRASE",
                        "rank": freq_ranks.get(en_l, 55_000 + len(idioms_map)),
                    }
            elif " " not in en_l and en_l in words_map:
                w_entry = words_map[en_l]
                if ants:
                    cur = w_entry.setdefault("antonyms", [])
                    for a in ants:
                        if a not in cur and len(cur) < 16:
                            cur.append(a)
                if ar_str and definition and len(w_entry["senses"]) < 24:
                    existing_defs = {s.get("def", "").lower() for s in w_entry["senses"]}
                    if definition.lower() not in existing_defs:
                        s_obj = {"pos": pos_full, "def": definition, "ar": ar_str}
                        if examples:
                            s_obj["examples"] = examples[:MAX_EXAMPLES_PER_SENSE]
                        w_entry["senses"].append(s_obj)

    # Back-fill missing sense["ar"] on already-collected words from OMWN / Kaikki-AR before MT
    filled_cross = 0
    for lower, w_entry in words_map.items():
        if (w_entry.get("lang") or "en") != "en":
            continue
        for s in w_entry.get("senses") or []:
            if (s.get("ar") or "").strip():
                continue
            pos_full = (s.get("pos") or "word").lower()
            cands = omwn_en_pos_ar.get((lower, pos_full)) or kaikki_ar_en_to_ar.get((lower, pos_full)) or kaikki_ar_en_to_ar.get((lower, "*"))
            if cands:
                s["ar"] = "؛ ".join(cands[:6])
                filled_cross += 1
    print(f"[wordnet+omwn] Cross-filled Arabic on {filled_cross:,} additional senses")


# ==============================================================================
# Coverage Enrichment, Round-Trip Definition Translation & Strict Pruning
# ==============================================================================

def enrich_and_prune_coverage(
    words_map: dict,
    idioms_map: dict,
    translator: LocalRoundTripTranslator,
    tatoeba_examples: dict,
    counters: dict,
):
    """
    1) Fills missing sense Arabic ONLY via verified round-trip translation of the sense definition
       (NEVER bare headword translation), prioritizing the top 10,000 most frequent words first.
       Drops any sense that cannot get verified Arabic (`removed_untranslated_senses`).
    2) Fills missing idiom `defAr`, `ex`, and `exAr` via Tatoeba / round-trip translation,
       and drops any idiom missing ANY of (`ar`, `defAr`, `ex`, `exAr`) (`removed_incomplete_idioms`).
    3) Drops empty English entries with 0 surviving senses, 0 colloquial, 0 slang, and no `inflectionOf`.
    """
    # Order English words by rank ascending so top 10k get absolute priority on MT budget
    en_entries = sorted(
        [(k, v) for k, v in words_map.items() if (v.get("lang") or "en") == "en"],
        key=lambda kv: (kv[1].get("rank", 999999), kv[0]),
    )

    mt_senses_used = 0
    for key, entry in en_entries:
        senses = entry.get("senses") or []
        if not senses:
            continue
        rank = entry.get("rank", 999999)
        kept_senses = []
        for idx, s in enumerate(senses):
            ar = (s.get("ar") or "").strip()
            if ar and has_arabic(ar):
                kept_senses.append(s)
                continue
            # Fill missing Arabic from verified round-trip translation of the sense DEFINITION only
            def_text = (s.get("def") or "").strip()
            priority_slot = (rank <= 10_000 and idx < 3)
            if def_text and translator.available and (priority_slot or mt_senses_used < MAX_MT_SENSES):
                verified_ar = translator.translate_definition_verified(def_text)
                if not priority_slot:
                    mt_senses_used += 1
                if verified_ar:
                    s["ar"] = verified_ar
                    kept_senses.append(s)
                    counters["mt_filled_senses"] += 1
                    continue
            counters["removed_untranslated_senses"] += 1

        # Cap excessive per-word senses cleanly while keeping >= 3 everyday senses + verb priority
        if len(kept_senses) > MAX_SENSES_PER_WORD:
            has_verb = any((x.get("pos") or "").lower() == "verb" for x in kept_senses)
            kept_senses.sort(key=lambda x: sense_everyday_priority(x, has_verb))
            kept_senses = kept_senses[:MAX_SENSES_PER_WORD]

        entry["senses"] = kept_senses

    # Prune EN words that ended up completely empty after sense removal
    for key in [
        k for k, v in words_map.items()
        if (v.get("lang") or "en") == "en"
        and not v.get("senses")
        and not v.get("inflectionOf")
        and not v.get("colloquialArabic")
        and not v.get("informalSlang")
    ]:
        words_map.pop(key, None)
        counters["removed_empty_words"] += 1

    # Enrich and prune idioms -> filter noise/mnemonics & useful sentences, require complete ar + defAr + ex + exAr
    idiom_items = sorted(
        idioms_map.items(),
        key=lambda kv: (0 if kv[1].get("ar") else 1, kv[1].get("rank", 999999), kv[0]),
    )
    mt_idioms_used = 0
    for phrase, meta in idiom_items:
        eng_def = (meta.get("def") or "").strip()
        if is_noise_or_mnemonic_idiom(phrase, eng_def):
            idioms_map.pop(phrase, None)
            counters["removed_noise_idioms"] += 1
            continue
        ar = (meta.get("ar") or "").strip()
        def_ar = (meta.get("defAr") or "").strip()
        ex = (meta.get("ex") or "").strip()
        ex_ar = (meta.get("exAr") or "").strip()

        if is_useful_conversational_phrase(phrase, eng_def=eng_def):
            if ar and has_arabic(ar):
                up_item = {
                    "phrase": meta.get("phrase") or phrase,
                    "ar": isolate_bidi_latin(ar),
                    "ex": ex,
                    "exAr": isolate_bidi_latin(ex_ar),
                }
                for tok in re.findall(r"[a-z]{3,}", phrase):
                    if tok not in STOPWORDS_EN and tok in words_map and (words_map[tok].get("lang") or "en") == "en":
                        up = words_map[tok].setdefault("usefulPhrases", [])
                        if not any(x["phrase"].lower() == phrase for x in up) and len(up) < 12:
                            up.append(up_item)
                        break
            idioms_map.pop(phrase, None)
            counters["moved_useful_phrases"] += 1
            continue

        if not ex and phrase in tatoeba_examples:
            ex, t_ex_ar = tatoeba_examples[phrase][0]
            if not ex_ar and t_ex_ar:
                ex_ar = t_ex_ar

        # Attempt round-trip verified translations ONLY if within MT budget
        if translator.available and (mt_idioms_used < MAX_MT_IDIOMS or phrase in CURATED_CORE_IDIOMS):
            domain = translator.infer_domain(eng_def)
            if (not ar or not has_arabic(ar)) and eng_def:
                ar = translator.translate_definition_verified(eng_def, domain_hint=domain)
                mt_idioms_used += 1
            if ar and has_arabic(ar) and eng_def and (not def_ar or not has_arabic(def_ar)):
                def_ar = translator.translate_definition_verified(eng_def, domain_hint=domain) or ar
                mt_idioms_used += 1
            if ar and has_arabic(ar) and ex and (not ex_ar or not has_arabic(ex_ar)):
                ex_ar = translator.translate_definition_verified(ex, domain_hint=domain)
                mt_idioms_used += 1

        # Keep ONLY complete idioms having ALL: ar, defAr, ex, exAr
        is_complete = bool(
            ar and has_arabic(ar)
            and def_ar and has_arabic(def_ar)
            and ex
            and ex_ar and has_arabic(ex_ar)
        )
        if is_complete:
            meta["ar"] = isolate_bidi_latin(ar)
            meta["defAr"] = isolate_bidi_latin(def_ar)
            meta["ex"] = ex
            meta["exAr"] = isolate_bidi_latin(ex_ar)
        else:
            idioms_map.pop(phrase, None)
            counters["removed_incomplete_idioms"] += 1

    print(
        f"[prune] removed_untranslated_senses={counters['removed_untranslated_senses']:,}, "
        f"removed_incomplete_idioms={counters['removed_incomplete_idioms']:,}, "
        f"removed_noise_idioms={counters['removed_noise_idioms']:,}, "
        f"removed_empty_words={counters['removed_empty_words']:,}, "
        f"mt_filled_senses={counters['mt_filled_senses']:,}, "
        f"mt_rejected_rt={translator.rejected_round_trip:,}"
    )


# ==============================================================================
# Arabic Vocalization Reconciliation (Wiktionary First -> Selective Diacritizer)
# ==============================================================================

def apply_curated_idioms(idioms_map: dict):
    for phrase, meta in CURATED_CORE_IDIOMS.items():
        existing = idioms_map.get(phrase)
        if existing is None:
            idioms_map[phrase] = {
                "phrase": phrase,
                "def": meta["def"],
                "defAr": isolate_bidi_latin(meta["defAr"]),
                "ar": isolate_bidi_latin(meta["ar"]),
                "ex": meta["ex"],
                "exAr": isolate_bidi_latin(meta["exAr"]),
                "cat": meta["cat"],
                "rank": 400,
            }
        else:
            existing["ar"] = isolate_bidi_latin(meta["ar"])
            existing["defAr"] = isolate_bidi_latin(meta["defAr"])
            if not existing.get("def"):
                existing["def"] = meta["def"]
            existing["ex"] = meta["ex"]
            existing["exAr"] = isolate_bidi_latin(meta["exAr"])
            existing["cat"] = meta["cat"]
            existing["rank"] = min(existing.get("rank", 999999), 400)


def apply_curated_useful_phrases(words_map: dict):
    for headword, plist in CURATED_USEFUL_PHRASES.items():
        w_entry = words_map.get(headword)
        if w_entry is None:
            continue
        up = w_entry.setdefault("usefulPhrases", [])
        existing_low = {x.get("phrase", "").strip().lower() for x in up}
        for item in plist:
            low = item["phrase"].strip().lower()
            if low not in existing_low:
                up.append({
                    "phrase": item["phrase"],
                    "ar": isolate_bidi_latin(item["ar"]),
                    "ex": item["ex"],
                    "exAr": isolate_bidi_latin(item["exAr"]),
                })
                existing_low.add(low)


def apply_common_names(words_map: dict, reverse_ar: dict):
    for en_name, ar_name, definition in COMMON_FIRST_NAMES:
        norm_ar = normalize_arabic_key(ar_name)
        if norm_ar:
            bucket = reverse_ar[(norm_ar, ar_name)]
            bucket.setdefault(
                en_name,
                {"en": en_name, "pos": "noun", "def": definition, "rank": 400, "src": "names"},
            )
        if en_name not in words_map:
            words_map[en_name] = {
                "word": en_name,
                "lang": "en",
                "rank": 400,
                "senses": [{"pos": "noun", "def": definition, "ar": ar_name}],
            }


def apply_curated_ambiguous_arabic(reverse_ar: dict):
    for norm_skeleton, entries in CURATED_AMBIGUOUS_ARABIC.items():
        norm_ar = normalize_arabic_key(norm_skeleton)
        if not norm_ar:
            continue
        for voc_ar, en_word, pos, definition, rank in entries:
            bucket = reverse_ar[(norm_ar, voc_ar)]
            bucket.setdefault(
                en_word,
                {"en": en_word, "pos": pos, "def": definition, "rank": rank, "src": "curated"},
            )


def vocalize_pack_and_reconcile_reverse(
    words_map: dict,
    idioms_map: dict,
    reverse_ar: dict,
    voc_gloss_profiles: dict = None,
) -> dict:
    """
    1) Harvests real vocalized Arabic forms from Wiktionary (headword, canonical, alt forms,
       plurals, conjugation tables, translations), OMWN, Curated Ambiguous/Core, and Colloquial Seed.
    2) Performs per-match disambiguation on ambiguous skeletons using `(norm_ar, en, pos)` ->
       `(norm_ar, en)` -> orthographic hamza + `(pos + gloss/stem overlap)` WITHOUT guessing tashkeel.
    3) Applies selective_diacritize_arabic ONLY to unambiguous words or where its output agrees
       with at least one source form (and never guesses on ambiguous skeletons).
    4) Groups any remaining unresolved matches on ambiguous skeletons honestly under
       `"status": "ambiguous_unresolved"` with all known vocalized candidates and their meanings
       instead of guessing tashkeel or silently discarding matches.
    Returns `unresolved_meta: dict[norm_ar, dict]` keyed by skeleton.
    """
    voc_counts = defaultdict(Counter)              # norm_ar -> Counter[voc_form]
    pair_voc_pos_counts = defaultdict(Counter)     # (norm_ar, en_lower, norm_pos) -> Counter[voc_form]
    pair_voc_counts = defaultdict(Counter)         # (norm_ar, en_lower) -> Counter[voc_form]
    profiles = defaultdict(lambda: {"pos": set(), "tokens": set()})

    def _register_voc_pair(
        voc_str: str,
        en_hint: str = "",
        pos_hint: str = "",
        def_hint: str = "",
        weight: int = 1,
    ):
        v = (voc_str or "").strip()
        if not v or not has_arabic(v) or not has_diacritics(v):
            return
        nk = normalize_arabic_key(v)
        if not nk:
            return
        if weight > 0:
            voc_counts[nk][v] += weight
        elif v not in voc_counts[nk]:
            voc_counts[nk][v] += 1
        npos = normalize_pos_tag(pos_hint)
        if npos:
            profiles[(nk, v)]["pos"].add(npos)
        if def_hint:
            profiles[(nk, v)]["tokens"].update(LocalRoundTripTranslator._content_tokens(def_hint))
        en_c = _clean_en_lookup_key(en_hint)
        if en_c:
            profiles[(nk, v)]["tokens"].update(LocalRoundTripTranslator._content_tokens(en_c))
            w_eff = max(1, weight)
            pair_voc_counts[(nk, en_c)][v] += w_eff
            if npos:
                pair_voc_pos_counts[(nk, en_c, npos)][v] += w_eff

    if voc_gloss_profiles:
        for (nk, voc_v), prof in voc_gloss_profiles.items():
            if not nk or not voc_v or not has_diacritics(voc_v):
                continue
            voc_counts[nk][voc_v] += 1
            for p in prof.get("pos") or ():
                np_tag = normalize_pos_tag(p)
                if np_tag:
                    profiles[(nk, voc_v)]["pos"].add(np_tag)
            profiles[(nk, voc_v)]["tokens"].update(prof.get("tokens") or ())
            for en_c, np_tag in prof.get("pairs") or ():
                if en_c:
                    pair_voc_counts[(nk, en_c)][voc_v] += 1
                    if np_tag:
                        pair_voc_pos_counts[(nk, en_c, np_tag)][voc_v] += 1

    for (norm_ar, voc_ar), bucket in reverse_ar.items():
        if has_diacritics(voc_ar):
            voc_counts[norm_ar][voc_ar] += max(1, len(bucket))
            for en_k, m_obj in bucket.items():
                _register_voc_pair(
                    voc_ar,
                    en_hint=en_k,
                    pos_hint=m_obj.get("pos", ""),
                    def_hint=m_obj.get("def", ""),
                    weight=0,
                )

    for entry in words_map.values():
        w = (entry.get("word") or "").lower()
        lang = (entry.get("lang") or "en").lower()
        for s in entry.get("senses") or []:
            s_pos = s.get("pos") or ""
            s_def = s.get("def") or ""
            en_hints = [w] if lang == "en" else [cand[1] for cand in _extract_en_lemmas_from_gloss(s_def)[:3]]
            for part in re.split(r"[؛;،]", s.get("ar") or ""):
                if en_hints:
                    for idx_h, eh in enumerate(en_hints):
                        _register_voc_pair(
                            part,
                            en_hint=eh,
                            pos_hint=s_pos,
                            def_hint=s_def,
                            weight=1 if idx_h == 0 else 0,
                        )
                else:
                    _register_voc_pair(part, en_hint="", pos_hint=s_pos, def_hint=s_def)
        for c in entry.get("colloquialArabic") or []:
            c_pos = c.get("partOfSpeech") or ""
            c_def = c.get("glossEn") or ""
            en_hints = [w] if lang == "en" else [cand[1] for cand in _extract_en_lemmas_from_gloss(c_def)[:3]]
            for field in (c.get("arabic"), c.get("msaEquivalent")):
                for part in re.split(r"[؛;،/]", field or ""):
                    if en_hints:
                        for idx_h, eh in enumerate(en_hints):
                            _register_voc_pair(
                                part,
                                en_hint=eh,
                                pos_hint=c_pos,
                                def_hint=c_def,
                                weight=1 if idx_h == 0 else 0,
                            )
                    else:
                        _register_voc_pair(part, en_hint="", pos_hint=c_pos, def_hint=c_def)
    for meta in idioms_map.values():
        for part in re.split(r"[؛;،]", meta.get("ar") or ""):
            _register_voc_pair(part, def_hint=meta.get("def") or "")

    def _strip_trailing_nom_gen_tanween(v: str) -> str:
        return re.sub(r"[\u064c\u064d]+$", "", (v or "").strip())

    def _pick_citation_from_tanween_pool(pool: list) -> str:
        """If every candidate in `pool` is identical modulo trailing ٌ/ٍ, return the clean citation form."""
        if not pool:
            return ""
        roots = {_strip_trailing_nom_gen_tanween(v) for v in pool}
        if len(roots) == 1:
            root = next(iter(roots))
            return root if root in pool else pool[0]
        return ""

    unique_voc_lookup = {}
    for nk, cnt in voc_counts.items():
        if nk in AMBIGUOUS_AR_SKELETONS:
            continue
        by_root = defaultdict(Counter)
        for voc_v, w_cnt in cnt.items():
            by_root[_strip_trailing_nom_gen_tanween(voc_v)][voc_v] += w_cnt
        if len(by_root) == 1:
            root, sub = next(iter(by_root.items()))
            unique_voc_lookup[nk] = root if root in sub else sub.most_common(1)[0][0]
        else:
            root_totals = [(sum(sub.values()), root, sub) for root, sub in by_root.items()]
            root_totals.sort(reverse=True)
            top_tot, top_root, top_sub = root_totals[0]
            if top_tot / max(1, sum(cnt.values())) >= 0.8:
                unique_voc_lookup[nk] = top_root if top_root in top_sub else top_sub.most_common(1)[0][0]

    def _en_key_variants(en_c: str) -> list:
        out = []
        for base in (en_c, re.sub(r"^(?:a|an|the|be)\s+", "", en_c).strip()):
            if base and base not in out:
                out.append(base)
        first = out[0] if out else ""
        if first and " " not in first and len(first) >= 4:
            for cand_stem in (
                (first[:-3] + "y") if first.endswith("ies") and len(first) > 4 else "",
                first[:-2] if first.endswith("es") and len(first) > 4 else "",
                first[:-1] if first.endswith("s") and not first.endswith("ss") else "",
                first[:-3] if first.endswith("ing") and len(first) > 5 else "",
                (first[:-3] + "e") if first.endswith("ing") and len(first) > 5 else "",
                first[:-2] if first.endswith("ed") and len(first) > 4 else "",
                first[:-1] if first.endswith("ed") and len(first) > 4 else "",
            ):
                if cand_stem and cand_stem not in out:
                    out.append(cand_stem)
        return out

    def _score_gloss_winner(pool: list, norm_ar: str, def_toks: set, m_pos: str):
        if not pool or not def_toks:
            return ""
        collapsed_all = _pick_citation_from_tanween_pool(pool)
        if collapsed_all:
            return collapsed_all
        scored = []
        for v in pool:
            ptoks = profiles[(norm_ar, v)]["tokens"]
            exact_ov = len(def_toks & ptoks)
            pref5_ov = 0
            if exact_ov == 0 and ptoks:
                seen_p = set()
                for dt in def_toks:
                    if len(dt) < 5:
                        continue
                    for pt in ptoks:
                        if len(pt) >= 5 and dt[:5] == pt[:5]:
                            seen_p.add(dt)
                            break
                pref5_ov = len(seen_p)
            pos_bonus = 1 if (m_pos and m_pos in profiles[(norm_ar, v)]["pos"]) else 0
            scored.append((exact_ov, pref5_ov, pos_bonus, voc_counts[norm_ar][v], v))
        scored.sort(reverse=True)
        top = scored[0]
        if top[0] >= 1:
            top_tier = [s[4] for s in scored if s[0] == top[0]]
            collapsed_top = _pick_citation_from_tanween_pool(top_tier)
            if collapsed_top:
                return collapsed_top
            if len(scored) == 1 or top[0] > scored[1][0]:
                return top[4]
            # Tie on exact overlap: break only if POS matches uniquely among tied candidates
            if len(scored) >= 2 and top[2] > scored[1][2] and top[2] == 1:
                return top[4]
        elif top[1] >= 1 and top[2] == 1:
            top_tier = [s[4] for s in scored if (s[1], s[2]) == (top[1], top[2])]
            collapsed_top = _pick_citation_from_tanween_pool(top_tier)
            if collapsed_top:
                return collapsed_top
            if len(scored) == 1 or (top[1], top[2]) > (scored[1][1], scored[1][2]):
                return top[4]
        return ""

    def _resolve_match_vocalization(norm_ar: str, bare_voc: str, en_key: str, m_obj: dict) -> str:
        en_c = _clean_en_lookup_key(en_key)
        m_pos = normalize_pos_tag(m_obj.get("pos") or "")
        def_toks = LocalRoundTripTranslator._content_tokens((m_obj.get("def") or "") + " " + en_c)
        en_variants = _en_key_variants(en_c)

        # 1) Exact (norm_ar, en, norm_pos) from Wiktionary/OMWN/Curated/Colloquial
        for ev in en_variants:
            if m_pos:
                pos_cnt = pair_voc_pos_counts.get((norm_ar, ev, m_pos))
                if pos_cnt:
                    collapsed = _pick_citation_from_tanween_pool(list(pos_cnt.keys()))
                    if collapsed:
                        return collapsed
                    win = _score_gloss_winner(list(pos_cnt.keys()), norm_ar, def_toks, m_pos)
                    if win:
                        return win

        # 2) (norm_ar, en) vocalized mapping across POS
        en_vocs_set = set()
        for ev in en_variants:
            ev_cnt = pair_voc_counts.get((norm_ar, ev))
            if ev_cnt:
                collapsed = _pick_citation_from_tanween_pool(list(ev_cnt.keys()))
                if collapsed:
                    return collapsed
                en_vocs_set.update(ev_cnt.keys())

        # 3) Unique skeleton lookup when NOT an ambiguous homograph
        if norm_ar in unique_voc_lookup:
            return unique_voc_lookup[norm_ar]

        # 4) Orthographic hamza narrowing + strict gloss & POS disambiguation
        cands = list(voc_counts.get(norm_ar, {}).keys())
        bare_no_diac = strip_diacritics_keep_hamza(bare_voc)
        if cands:
            orth_cands = cands
            if any(ch in bare_no_diac for ch in "أإآؤئة"):
                exact_orth = [v for v in cands if strip_diacritics_keep_hamza(v) == bare_no_diac]
                if exact_orth:
                    orth_cands = exact_orth
                    # Explicit hamza letter (e.g. إمام vs أمام) uniquely pinpoints candidate
                    collapsed_orth = _pick_citation_from_tanween_pool(exact_orth)
                    if (
                        collapsed_orth
                        and any(ch in bare_no_diac for ch in "أإآؤئ")
                        and norm_ar not in AMBIGUOUS_AR_SKELETONS
                    ):
                        return collapsed_orth

            pos_cands = [v for v in orth_cands if m_pos and m_pos in profiles[(norm_ar, v)]["pos"]]
            if en_vocs_set:
                en_orth = [v for v in orth_cands if v in en_vocs_set]
                en_pos_orth = [v for v in pos_cands if v in en_vocs_set]
                collapsed_epo = _pick_citation_from_tanween_pool(en_pos_orth)
                if collapsed_epo:
                    return collapsed_epo
                collapsed_eo = _pick_citation_from_tanween_pool(en_orth)
                if collapsed_eo:
                    return collapsed_eo

            if norm_ar not in AMBIGUOUS_AR_SKELETONS:
                collapsed_pos = _pick_citation_from_tanween_pool(pos_cands)
                if collapsed_pos:
                    return collapsed_pos
                collapsed_o = _pick_citation_from_tanween_pool(orth_cands)
                if collapsed_o:
                    return collapsed_o

            win = _score_gloss_winner(pos_cands or orth_cands, norm_ar, def_toks, m_pos)
            if win:
                return win
            if pos_cands and orth_cands is not pos_cands:
                win = _score_gloss_winner(orth_cands, norm_ar, def_toks, m_pos)
                if win:
                    return win

        # 5) Selective diacritizer ONLY on non-ambiguous skeletons without source conflict,
        #    OR where its answer agrees with a source vocalized form cleanly.
        sd = selective_diacritize_arabic(bare_voc)
        if sd != bare_voc and has_diacritics(sd):
            if norm_ar not in AMBIGUOUS_AR_SKELETONS and len(cands) == 0:
                return sd
            if sd in cands:
                sd_root = _strip_trailing_nom_gen_tanween(sd)
                cands_roots = {_strip_trailing_nom_gen_tanween(v) for v in cands}
                orth_roots = {_strip_trailing_nom_gen_tanween(v) for v in cands if strip_diacritics_keep_hamza(v) == bare_no_diac}
                if cands_roots == {sd_root} or orth_roots == {sd_root}:
                    return sd
        return bare_voc

    def _vocalize_sense_term(term: str, en_hint: str = "", pos_hint: str = "") -> str:
        t = (term or "").strip()
        if not t or not has_arabic(t) or has_diacritics(t):
            return t
        nk = normalize_arabic_key(t)
        en_c = _clean_en_lookup_key(en_hint)
        p_l = normalize_pos_tag(pos_hint)
        if en_c and p_l:
            collapsed = _pick_citation_from_tanween_pool(list(pair_voc_pos_counts.get((nk, en_c, p_l), {}).keys()))
            if collapsed:
                return collapsed
        en_vocs = pair_voc_counts.get((nk, en_c))
        if en_vocs:
            collapsed = _pick_citation_from_tanween_pool(list(en_vocs.keys()))
            if collapsed:
                return collapsed
        if nk in unique_voc_lookup:
            return unique_voc_lookup[nk]
        cands = list(voc_counts.get(nk, {}).keys())
        sd = selective_diacritize_arabic(t)
        if sd != t and has_diacritics(sd):
            if nk not in AMBIGUOUS_AR_SKELETONS and len(cands) == 0:
                return sd
            if sd in cands:
                sd_root = _strip_trailing_nom_gen_tanween(sd)
                cands_roots = {_strip_trailing_nom_gen_tanween(v) for v in cands}
                orth_roots = {_strip_trailing_nom_gen_tanween(v) for v in cands if strip_diacritics_keep_hamza(v) == strip_diacritics_keep_hamza(t)}
                if cands_roots == {sd_root} or orth_roots == {sd_root}:
                    return sd
        return t

    # Vocalize EN sense & idiom Arabic strings safely
    for entry in words_map.values():
        if (entry.get("lang") or "en") != "en":
            continue
        w_l = entry.get("word", "").lower()
        for s in entry.get("senses") or []:
            ar_val = (s.get("ar") or "").strip()
            if ar_val:
                s_pos = s.get("pos") or ""
                pieces = [_vocalize_sense_term(p, w_l, s_pos) for p in re.split(r"[؛;،]", ar_val) if p.strip()]
                s["ar"] = "؛ ".join(dict.fromkeys(pieces))
    for meta in idioms_map.values():
        if meta.get("ar"):
            pieces = [_vocalize_sense_term(p) for p in re.split(r"[؛;،]", meta["ar"]) if p.strip()]
            meta["ar"] = "؛ ".join(dict.fromkeys(pieces))

    # Reconcile reverse_ar dictionary per match cleanly
    reconciled = defaultdict(dict)
    for (norm_ar, voc_ar), matches in list(reverse_ar.items()):
        if not matches:
            continue
        if has_diacritics(voc_ar):
            dest_bucket = reconciled[(norm_ar, voc_ar)]
            for en_k, m_obj in matches.items():
                if en_k not in dest_bucket and len(dest_bucket) < MAX_REVERSE_MATCHES:
                    dest_bucket[en_k] = m_obj
        else:
            for en_k, m_obj in matches.items():
                target_voc = _resolve_match_vocalization(norm_ar, voc_ar, en_k, m_obj)
                dest_bucket = reconciled[(norm_ar, target_voc)]
                if en_k not in dest_bucket and len(dest_bucket) < MAX_REVERSE_MATCHES:
                    dest_bucket[en_k] = m_obj

    # Reconcile remaining unvocalized buckets honestly:
    # - Non-ambiguous skeleton with exactly 1 vocalized variant: safely fold into that unique variant.
    # - Non-ambiguous skeleton with 0 vocalized variants & multiple bare spellings (e.g. إدارة / ادارة):
    #   deduplicate into best bare spelling without adding harakat.
    # - Ambiguous skeleton (in AMBIGUOUS_AR_SKELETONS, >=2 source vocalized forms, or >=2 variants):
    #   NEVER guess tashkeel and NEVER silently drop matches. Group remaining unvocalized matches
    #   under an honest "ambiguous_unresolved" entry carrying all known vocalized candidates + meanings.
    voc_variants_per_skel = defaultdict(list)
    unvoc_keys_per_skel = defaultdict(list)
    for (norm_ar, voc_ar), matches in reconciled.items():
        if not matches:
            continue
        if has_diacritics(voc_ar):
            if voc_ar not in voc_variants_per_skel[norm_ar]:
                voc_variants_per_skel[norm_ar].append(voc_ar)
        else:
            unvoc_keys_per_skel[norm_ar].append(voc_ar)

    def _collect_candidate_meanings(skel: str, cand_voc: str) -> list:
        bucket = reconciled.get((skel, cand_voc))
        if bucket:
            return sorted(bucket.values(), key=lambda m: (m.get("rank", 999999), m["en"]))[:6]
        out_m = []
        ar_entry = words_map.get(f"ar:{cand_voc}")
        if ar_entry:
            for s in (ar_entry.get("senses") or [])[:4]:
                d_txt = (s.get("def") or "").strip()
                if d_txt:
                    en_lbl = _extract_en_lemmas_from_gloss(d_txt)
                    out_m.append({
                        "en": en_lbl[0][0] if en_lbl else d_txt[:40],
                        "pos": s.get("pos") or "",
                        "def": d_txt[:140],
                        "rank": ar_entry.get("rank", 100000),
                        "src": "wiktionary",
                    })
        if not out_m:
            for (nk_p, en_p), vset in pair_voc_counts.items():
                if nk_p == skel and cand_voc in vset:
                    out_m.append({"en": en_p, "pos": "", "def": en_p, "rank": 100000, "src": "source"})
                    if len(out_m) >= 4:
                        break
        return out_m

    def _pick_best_bare_spelling(bare_keys: list, norm_ar: str) -> str:
        # Prefer explicit hamza / taa-marbuta spelling over stripped alef/heh, else norm_ar
        return sorted(
            bare_keys,
            key=lambda s: (
                0 if any(c in s for c in "أإآؤئةى") else 1,
                0 if s == norm_ar else 1,
                len(s),
                s,
            ),
        )[0]

    unresolved_meta = {}
    for norm_ar, bare_keys in list(unvoc_keys_per_skel.items()):
        variants = voc_variants_per_skel.get(norm_ar, [])
        src_voc_cands = list(voc_counts.get(norm_ar, {}).keys())
        src_roots = {_strip_trailing_nom_gen_tanween(v) for v in src_voc_cands}
        var_roots = {_strip_trailing_nom_gen_tanween(v) for v in variants}
        is_ambiguous_skel = (
            norm_ar in AMBIGUOUS_AR_SKELETONS
            or len(src_roots) >= 2
            or len(var_roots) >= 2
        )

        if not is_ambiguous_skel and len(variants) >= 1 and len(var_roots) == 1:
            preferred_var = _pick_citation_from_tanween_pool(variants) or variants[0]
            for bk in bare_keys:
                leftover = reconciled.pop((norm_ar, bk), {})
                dest = reconciled[(norm_ar, preferred_var)]
                for en_k, m_obj in leftover.items():
                    if en_k not in dest and len(dest) < MAX_REVERSE_MATCHES:
                        dest[en_k] = m_obj
            continue

        # Merge multiple unvocalized bare spellings for this skeleton into one canonical bare bucket
        chosen_bare = _pick_best_bare_spelling(bare_keys, norm_ar)
        merged_leftover = {}
        for bk in bare_keys:
            for en_k, m_obj in reconciled.pop((norm_ar, bk), {}).items():
                if en_k not in merged_leftover and len(merged_leftover) < MAX_REVERSE_MATCHES:
                    merged_leftover[en_k] = m_obj
        if not merged_leftover:
            continue
        reconciled[(norm_ar, chosen_bare)] = merged_leftover

        if is_ambiguous_skel:
            # Build ordered list of ALL known vocalized candidates, each with its own meanings
            ordered_cands = list(dict.fromkeys(
                variants + [v for v, _ in voc_counts.get(norm_ar, Counter()).most_common()]
            ))
            candidates_payload = []
            for cv in ordered_cands[:12]:
                candidates_payload.append({
                    "voc": cv,
                    "matches": _collect_candidate_meanings(norm_ar, cv),
                })
            unresolved_meta[norm_ar] = {
                "voc": chosen_bare,
                "candidates": candidates_payload,
            }

    reverse_ar.clear()
    reverse_ar.update(reconciled)
    return unresolved_meta


def build_reverse_list_from_reconciled(reverse_ar: dict, unresolved_meta: dict = None) -> list:
    reverse_list = []
    unresolved_meta = unresolved_meta or {}
    for (norm_ar, voc_ar), matches_dict in reverse_ar.items():
        if not matches_dict:
            continue
        sorted_matches = sorted(matches_dict.values(), key=lambda m: (m.get("rank", 999999), m["en"]))
        item = {
            "ar": norm_ar,
            "voc": voc_ar,
            "matches": sorted_matches[:MAX_REVERSE_MATCHES],
        }
        if not has_diacritics(voc_ar) and norm_ar in unresolved_meta:
            item["status"] = "ambiguous_unresolved"
            item["candidates"] = unresolved_meta[norm_ar].get("candidates") or []
        reverse_list.append(item)
    reverse_list.sort(
        key=lambda g: (
            0 if has_diacritics(g["voc"]) else 1,
            min((m.get("rank", 999999) for m in g["matches"]), default=999999),
            g["ar"],
            g["voc"],
        )
    )
    return reverse_list


def finalize_word_senses(words_map: dict):
    for entry in words_map.values():
        senses = entry.get("senses") or []
        if senses:
            has_verb = any((s.get("pos") or "").lower() == "verb" for s in senses)
            senses.sort(key=lambda s: sense_everyday_priority(s, has_verb))
            for s in senses:
                if s.get("ar"):
                    s["ar"] = isolate_bidi_latin(s["ar"])
                raw_tags = s.pop("_tags", None) or s.get("tags") or []
                kept = []
                for t in raw_tags:
                    tl = str(t).strip().lower()
                    if tl in KEPT_REGISTER_TAGS and tl not in kept:
                        kept.append(tl)
                if kept:
                    s["tags"] = kept
        for up in entry.get("usefulPhrases") or []:
            if up.get("ar"):
                up["ar"] = isolate_bidi_latin(up["ar"])
            if up.get("exAr"):
                up["exAr"] = isolate_bidi_latin(up["exAr"])
        for col in entry.get("colloquialArabic") or []:
            for f in ("arabic", "msaEquivalent", "exampleAr"):
                if col.get(f):
                    col[f] = isolate_bidi_latin(col[f])
        for sl in entry.get("informalSlang") or []:
            for f in ("arabic", "exampleAr"):
                if sl.get(f):
                    sl[f] = isolate_bidi_latin(sl[f])


# ==============================================================================
# Analysis, Section Size Measurement & Quality Gates
# ==============================================================================

def analyze_arabic_collisions(reverse_list: list) -> dict:
    by_skeleton = defaultdict(list)
    items_by_skeleton = defaultdict(list)
    diacritized_count = 0
    ambiguous_unresolved_count = 0
    for item in reverse_list:
        voc = item.get("voc", "")
        if has_diacritics(voc):
            diacritized_count += 1
        if item.get("status") == "ambiguous_unresolved":
            ambiguous_unresolved_count += 1
        skel = item.get("ar", "")
        by_skeleton[skel].append(voc)
        items_by_skeleton[skel].append(item)

    # Rank each reverse item by minimum match frequency rank for top-10k Arabic metric
    ranked_rev = sorted(
        reverse_list,
        key=lambda item: min((m.get("rank", 999999) for m in (item.get("matches") or [{}])), default=999999),
    )
    top_10k = ranked_rev[:10_000]
    top_10k_diac = sum(1 for item in top_10k if has_diacritics(item.get("voc", "")))
    top_10k_pct = round(top_10k_diac * 100.0 / max(1, len(top_10k)), 2)

    ambiguous_skeletons = {}
    ambiguous_total_forms = 0
    ambiguous_voc_forms = 0
    unresolved_entries = []
    for skel, vocs in by_skeleton.items():
        distinct_vocs = list(dict.fromkeys(v for v in vocs if v))
        items = items_by_skeleton[skel]
        has_explicit_unresolved = any(it.get("status") == "ambiguous_unresolved" for it in items)
        if len(distinct_vocs) >= 2 or has_explicit_unresolved:
            ambiguous_skeletons[skel] = distinct_vocs
            ambiguous_total_forms += len(distinct_vocs)
            ambiguous_voc_forms += sum(1 for v in distinct_vocs if has_diacritics(v))
            unres_items = [it for it in items if not has_diacritics(it.get("voc", ""))]
            if unres_items:
                best_rank = min(
                    (
                        m.get("rank", 999999)
                        for it in unres_items
                        for m in (it.get("matches") or [{}])
                    ),
                    default=999999,
                )
                unres_matches = sum(len(it.get("matches") or []) for it in unres_items)
                known_cands = []
                for it in unres_items:
                    for c in it.get("candidates") or []:
                        cv = c.get("voc") or ""
                        if cv and cv not in known_cands:
                            known_cands.append(cv)
                for dv in distinct_vocs:
                    if has_diacritics(dv) and dv not in known_cands:
                        known_cands.append(dv)
                sample_en = []
                for it in unres_items:
                    for m in it.get("matches") or []:
                        en_s = m.get("en") or ""
                        if en_s and en_s not in sample_en:
                            sample_en.append(en_s)
                        if len(sample_en) >= 3:
                            break
                unresolved_entries.append({
                    "ar": skel,
                    "voc": unres_items[0].get("voc") or skel,
                    "rank": best_rank,
                    "unresolved_matches": unres_matches,
                    "candidate_count": len(known_cands),
                    "candidates": known_cands[:6],
                    "sample_en": sample_en[:3],
                })

    unresolved_entries.sort(key=lambda x: (x["rank"], -x["unresolved_matches"], x["ar"]))
    unresolved_top30 = unresolved_entries[:30]

    ambiguous_diacritized_pct = round(
        ambiguous_voc_forms * 100.0 / max(1, ambiguous_total_forms), 2
    ) if ambiguous_skeletons else 100.0
    total_reverse = max(1, len(reverse_list))
    return {
        "ambiguous_skeletons": len(ambiguous_skeletons),
        "ambiguous_total_forms": ambiguous_total_forms,
        "ambiguous_vocalized_forms": ambiguous_voc_forms,
        "ambiguous_unresolved_count": max(ambiguous_unresolved_count, len(unresolved_entries)),
        "ambiguous_skeletons_diacritized_pct": ambiguous_diacritized_pct,
        "unresolved_ambiguous_top30": unresolved_top30,
        "diacritized_reverse_count": diacritized_count,
        "diacritized_reverse_ratio": round(diacritized_count / total_reverse, 4),
        "diacritized_top10k_count": top_10k_diac,
        "diacritized_top10k_total": len(top_10k),
        "diacritized_top10k_pct": top_10k_pct,
        "sample_collisions": {k: ambiguous_skeletons[k] for k in list(ambiguous_skeletons.keys())[:10]},
    }


def compute_section_sizes(words_list: list, idioms_list: list, reverse_list: list, compressed_total: int = 0) -> dict:
    """Computes raw JSON byte size and proportional compressed MB breakdown per logical section."""
    senses_bytes = 0
    examples_bytes = 0
    colloquial_bytes = 0
    words_meta_bytes = 0

    for w in words_list:
        meta_copy = {
            k: v for k, v in w.items()
            if k not in ("senses", "colloquialArabic", "informalSlang")
        }
        words_meta_bytes += len(json.dumps(meta_copy, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
        for s in w.get("senses") or []:
            exs = s.get("examples") or []
            if exs:
                examples_bytes += len(json.dumps(exs, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
            s_no_ex = {k: v for k, v in s.items() if k != "examples"}
            senses_bytes += len(json.dumps(s_no_ex, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
        col = w.get("colloquialArabic")
        if col:
            colloquial_bytes += len(json.dumps(col, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
        slang = w.get("informalSlang")
        if slang:
            colloquial_bytes += len(json.dumps(slang, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))

    idioms_core_bytes = 0
    for i in idioms_list:
        ex_part = {"ex": i.get("ex", ""), "exAr": i.get("exAr", "")}
        examples_bytes += len(json.dumps(ex_part, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
        i_core = {k: v for k, v in i.items() if k not in ("ex", "exAr")}
        idioms_core_bytes += len(json.dumps(i_core, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))

    reverse_bytes = len(json.dumps(reverse_list, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
    raw_total = max(1, words_meta_bytes + senses_bytes + examples_bytes + colloquial_bytes + idioms_core_bytes + reverse_bytes)
    scale = (compressed_total / raw_total) if compressed_total > 0 else 1.0

    def _entry(b: int) -> dict:
        est_comp = int(b * scale) if compressed_total > 0 else 0
        return {
            "raw_mb": round(b / (1024 * 1024), 2),
            "est_compressed_mb": round(est_comp / (1024 * 1024), 2),
            "share_pct": round(b * 100.0 / raw_total, 1),
        }

    return {
        "senses": _entry(senses_bytes),
        "idioms": _entry(idioms_core_bytes),
        "reverse_ar": _entry(reverse_bytes),
        "colloquial": _entry(colloquial_bytes),
        "examples": _entry(examples_bytes),
        "words_meta": _entry(words_meta_bytes),
        "raw_total_mb": round(raw_total / (1024 * 1024), 2),
    }


def evaluate_pack_quality_gates(
    words_map: dict,
    idioms_map: dict,
    reverse_list: list,
    compressed_bytes: int = 0,
    counters: dict = None,
    section_sizes: dict = None,
) -> dict:
    counters = counters or {}
    form_of_leaks = []
    verb_order_failures = []
    en_words = 0
    ar_words = 0
    total_senses = 0
    senses_with_arabic = 0
    colloquial_word_count = 0
    colloquial_variant_count = 0
    egyptian_variant_count = 0
    dialect_order_failures = []
    slang_word_count = 0
    slang_item_count = 0
    register_tagged_senses = 0
    inflected_entries = 0

    top10k_words_count = 0
    top10k_first3_senses_total = 0
    top10k_first3_senses_with_ar = 0

    for word, entry in words_map.items():
        lang = (entry.get("lang") or "en").lower()
        if lang == "ar":
            ar_words += 1
        else:
            en_words += 1
        if entry.get("inflectionOf"):
            inflected_entries += 1

        col_list = entry.get("colloquialArabic") or []
        if col_list:
            colloquial_word_count += 1
            colloquial_variant_count += len(col_list)
            egyptian_variant_count += sum(1 for c in col_list if (c.get("dialect") or "").lower() == "egyptian")
            dialects_seen = [(c.get("dialect") or "").lower() for c in col_list]
            if "egyptian" in dialects_seen and any(d in ("levantine", "gulf") for d in dialects_seen):
                first_non_eg = min((i for i, d in enumerate(dialects_seen) if d in ("levantine", "gulf")), default=len(dialects_seen))
                last_eg = max(i for i, d in enumerate(dialects_seen) if d == "egyptian")
                if last_eg > first_non_eg:
                    dialect_order_failures.append(word)

        slang_list = entry.get("informalSlang") or []
        if slang_list:
            slang_word_count += 1
            slang_item_count += len(slang_list)

        senses = entry.get("senses") or []
        total_senses += len(senses)
        rank = entry.get("rank", 999999)
        if lang == "en" and rank <= 10_000 and senses:
            top10k_words_count += 1
            for s in senses[:3]:
                top10k_first3_senses_total += 1
                if (s.get("ar") or "").strip() and has_arabic(s["ar"]):
                    top10k_first3_senses_with_ar += 1

        for s in senses:
            d = s.get("def", "")
            is_fo, _, _ = extract_form_of_info(d, None)
            if is_fo:
                form_of_leaks.append(f"{word}: {d}")
            if (s.get("ar") or "").strip() and has_arabic(s["ar"]):
                senses_with_arabic += 1
            if s.get("tags"):
                register_tagged_senses += 1
        pos_list = [(s.get("pos") or "").lower() for s in senses]
        if "verb" in pos_list and pos_list[0] != "verb":
            verb_order_failures.append(word)

    useful_phrases_count = sum(len(entry.get("usefulPhrases") or []) for entry in words_map.values())
    known_bases = set(idioms_map.keys())
    inflected_idiom_leaks = [
        p for p, meta in idioms_map.items()
        if resolve_inflected_phrasal_base(p, meta.get("def", ""), known_base_phrases=known_bases)[0]
        or p in {"eats with", "eats at", "eats away", "eats into", "eats in", "eats of", "eats from", "eats for"}
    ]
    noise_idiom_leaks = [
        p for p, meta in idioms_map.items()
        if is_noise_or_mnemonic_idiom(p, meta.get("def", ""))
        or is_useful_conversational_phrase(p, eng_def=meta.get("def", ""))
    ]
    idioms_with_arabic = sum(1 for meta in idioms_map.values() if (meta.get("ar") or "").strip() and has_arabic(meta["ar"]))
    idioms_complete = sum(
        1 for meta in idioms_map.values()
        if (meta.get("ar") or "").strip() and has_arabic(meta["ar"])
        and (meta.get("defAr") or "").strip() and has_arabic(meta["defAr"])
        and (meta.get("ex") or "").strip()
        and (meta.get("exAr") or "").strip() and has_arabic(meta["exAr"])
    )
    missing_golden = [v for v in GOLDEN_VERBS_30 if v not in words_map]
    collision_stats = analyze_arabic_collisions(reverse_list)

    murr_vocs = {item.get("voc", "") for item in reverse_list if item.get("ar") == "مر"}
    murr_variants_present = len(murr_vocs)

    because_col = [c.get("arabic", "") for c in (words_map.get("because") or {}).get("colloquialArabic", [])]
    want_slang = [s.get("term", "") for s in (words_map.get("want") or {}).get("informalSlang", [])]
    golden_colloquial_ok = ("عَلَشَان" in because_col) and ("wanna" in want_slang)
    missing_golden_idioms = [
        k for k in GOLDEN_15_IDIOMS
        if k not in idioms_map
        or not (idioms_map[k].get("ar") and idioms_map[k].get("defAr") and idioms_map[k].get("ex") and idioms_map[k].get("exAr"))
    ]
    golden_idioms_present = len(missing_golden_idioms) == 0

    senses_with_arabic_pct = round((senses_with_arabic * 100.0 / max(1, total_senses)), 2)
    top10k_first3_arabic_pct = round((top10k_first3_senses_with_ar * 100.0 / max(1, top10k_first3_senses_total)), 2)
    idioms_with_arabic_pct = round((idioms_with_arabic * 100.0 / max(1, len(idioms_map))), 2)
    idioms_complete_pct = round((idioms_complete * 100.0 / max(1, len(idioms_map))), 2)
    diacritized_reverse_pct = round(collision_stats.get("diacritized_reverse_ratio", 0.0) * 100.0, 2)
    diacritized_top10k_pct = collision_stats.get("diacritized_top10k_pct", 0.0)
    ambiguous_diacritized_pct = collision_stats.get("ambiguous_skeletons_diacritized_pct", 0.0)
    ambiguous_total_forms = collision_stats.get("ambiguous_total_forms", 0)
    ambiguous_voc_forms = collision_stats.get("ambiguous_vocalized_forms", 0)
    ambiguous_unresolved_count = collision_stats.get("ambiguous_unresolved_count", 0)
    unresolved_ambiguous_top30 = collision_stats.get("unresolved_ambiguous_top30") or []
    compressed_mb = round(compressed_bytes / (1024 * 1024), 2) if compressed_bytes else 0.0
    size_ok = compressed_bytes == 0 or compressed_bytes < 80 * 1024 * 1024

    gates = [
        {"name": "senses_with_arabic_pct", "value": f"{senses_with_arabic_pct}%", "threshold": ">= 90.0%", "passed": senses_with_arabic_pct >= 90.0},
        {"name": "top10k_first3_arabic_pct", "value": f"{top10k_first3_arabic_pct}% ({top10k_first3_senses_with_ar}/{top10k_first3_senses_total})", "threshold": "100.0%", "passed": top10k_first3_arabic_pct == 100.0 and top10k_first3_senses_total > 0},
        {"name": "idioms_complete_pct", "value": f"{idioms_complete_pct}% ({idioms_complete}/{len(idioms_map)})", "threshold": "100.0%", "passed": len(idioms_map) > 0 and idioms_complete_pct == 100.0},
        {"name": "noise_idiom_leaks", "value": str(len(noise_idiom_leaks)), "threshold": "== 0", "passed": len(noise_idiom_leaks) == 0},
        {"name": "ambiguous_skeletons_diacritized_pct", "value": f"{ambiguous_diacritized_pct}% ({ambiguous_voc_forms}/{ambiguous_total_forms})", "threshold": ">= 97.0%", "passed": collision_stats.get("ambiguous_skeletons", 0) > 0 and ambiguous_diacritized_pct >= 97.0},
        {"name": "diacritized_top10k_pct", "value": f"{diacritized_top10k_pct}%", "threshold": ">= 80.0%", "passed": diacritized_top10k_pct >= 80.0},
        {"name": "diacritized_reverse_pct", "value": f"{diacritized_reverse_pct}%", "threshold": ">= 60.0%", "passed": diacritized_reverse_pct >= 60.0},
        {"name": "form_of_leaks", "value": str(len(form_of_leaks)), "threshold": "== 0", "passed": len(form_of_leaks) == 0},
        {"name": "inflected_idiom_leaks", "value": str(len(inflected_idiom_leaks)), "threshold": "== 0", "passed": len(inflected_idiom_leaks) == 0},
        {"name": "verb_order_failures", "value": str(len(verb_order_failures)), "threshold": "== 0", "passed": len(verb_order_failures) == 0},
        {"name": "dialect_order_failures", "value": str(len(dialect_order_failures)), "threshold": "== 0", "passed": len(dialect_order_failures) == 0},
        {"name": "golden_verbs_present", "value": f"{len(GOLDEN_VERBS_30) - len(missing_golden)}/30", "threshold": "30/30", "passed": len(missing_golden) == 0},
        {"name": "murr_variants_present", "value": str(murr_variants_present), "threshold": ">= 3", "passed": murr_variants_present >= 3},
        {"name": "golden_colloquial_ok", "value": str(golden_colloquial_ok), "threshold": "True", "passed": golden_colloquial_ok},
        {"name": "golden_idioms_15", "value": f"{len(GOLDEN_15_IDIOMS) - len(missing_golden_idioms)}/15", "threshold": "15/15", "passed": golden_idioms_present},
        {"name": "compressed_size_mb", "value": f"{compressed_mb} MB", "threshold": "< 80.0 MB", "passed": size_ok},
    ]

    passed = all(g["passed"] for g in gates)

    report = {
        "total_words": len(words_map),
        "en_words": en_words,
        "ar_words": ar_words,
        "total_senses": total_senses,
        "senses_with_arabic": senses_with_arabic,
        "senses_with_arabic_pct": senses_with_arabic_pct,
        "top10k_words_count": top10k_words_count,
        "top10k_first3_senses_total": top10k_first3_senses_total,
        "top10k_first3_senses_with_ar": top10k_first3_senses_with_ar,
        "top10k_first3_arabic_pct": top10k_first3_arabic_pct,
        "total_idioms": len(idioms_map),
        "idioms_with_arabic": idioms_with_arabic,
        "idioms_with_arabic_pct": idioms_with_arabic_pct,
        "idioms_complete": idioms_complete,
        "idioms_complete_pct": idioms_complete_pct,
        "useful_phrases_count": useful_phrases_count,
        "noise_idiom_leaks": len(noise_idiom_leaks),
        "noise_idiom_samples": noise_idiom_leaks[:10],
        "missing_golden_idioms": missing_golden_idioms,
        "total_reverse_ar": len(reverse_list),
        "diacritized_reverse_count": collision_stats.get("diacritized_reverse_count", 0),
        "diacritized_reverse_pct": diacritized_reverse_pct,
        "diacritized_top10k_count": collision_stats.get("diacritized_top10k_count", 0),
        "diacritized_top10k_total": collision_stats.get("diacritized_top10k_total", 0),
        "diacritized_top10k_pct": diacritized_top10k_pct,
        "ambiguous_skeletons": collision_stats.get("ambiguous_skeletons", 0),
        "ambiguous_total_forms": ambiguous_total_forms,
        "ambiguous_vocalized_forms": ambiguous_voc_forms,
        "ambiguous_unresolved_count": ambiguous_unresolved_count,
        "ambiguous_skeletons_diacritized_pct": ambiguous_diacritized_pct,
        "unresolved_ambiguous_top30": unresolved_ambiguous_top30,
        "colloquial_word_count": colloquial_word_count,
        "colloquial_variant_count": colloquial_variant_count,
        "egyptian_variant_count": egyptian_variant_count,
        "slang_word_count": slang_word_count,
        "slang_item_count": slang_item_count,
        "register_tagged_senses": register_tagged_senses,
        "inflected_entries": inflected_entries,
        "form_of_leaks": len(form_of_leaks),
        "form_of_leak_samples": form_of_leaks[:10],
        "inflected_idiom_leaks": len(inflected_idiom_leaks),
        "inflected_idiom_samples": inflected_idiom_leaks[:10],
        "verb_order_failures": len(verb_order_failures),
        "verb_order_failure_samples": verb_order_failures[:10],
        "dialect_order_failures": len(dialect_order_failures),
        "golden_verbs_present": len(GOLDEN_VERBS_30) - len(missing_golden),
        "golden_verbs_total": len(GOLDEN_VERBS_30),
        "missing_golden_verbs": missing_golden,
        "murr_variants_present": murr_variants_present,
        "golden_colloquial_ok": golden_colloquial_ok,
        "golden_idioms_present": golden_idioms_present,
        "compressed_size_bytes": compressed_bytes,
        "compressed_size_mb": compressed_mb,
        "removed_counts": {
            "untargeted_words": counters.get("removed_untargeted_words", 0),
            "proper_nouns": counters.get("removed_proper_nouns", 0),
            "rare_taxonomic_words": counters.get("removed_rare_taxonomic_words", 0),
            "rare_archaic_senses": counters.get("removed_rare_archaic_senses", 0),
            "untranslated_senses": counters.get("removed_untranslated_senses", 0),
            "incomplete_idioms": counters.get("removed_incomplete_idioms", 0),
            "noise_idioms": counters.get("removed_noise_idioms", 0),
            "moved_useful_phrases": counters.get("moved_useful_phrases", 0),
            "empty_words": counters.get("removed_empty_words", 0),
            "folded_inflected_idioms": counters.get("folded_inflected_idioms", 0),
        },
        "section_sizes": section_sizes or {},
        "gates": gates,
        "passed": passed,
    }
    return report


def print_gate_diagnostics(report: dict):
    rc = report.get("removed_counts") or {}
    if rc:
        print("\n=== PRUNED / FOLDED COUNTS ===", flush=True)
        for k, v in rc.items():
            print(f"  {k}: {v:,}", flush=True)
    ss = report.get("section_sizes") or {}
    if ss:
        print("\n=== PACK SIZE BREAKDOWN PER SECTION ===", flush=True)
        for k in ("senses", "idioms", "reverse_ar", "colloquial", "examples", "words_meta"):
            if k in ss:
                s = ss[k]
                print(
                    f"  {k:<12}: raw={s['raw_mb']:6.2f} MB | est_gz={s['est_compressed_mb']:6.2f} MB | share={s['share_pct']:5.1f}%",
                    flush=True,
                )

    print("\n=== AMBIGUOUS ARABIC DIAGNOSTICS ===", flush=True)
    print(
        f"  ambiguous_skeletons: {report.get('ambiguous_skeletons', 0):,} | "
        f"vocalized_forms: {report.get('ambiguous_vocalized_forms', 0):,}/{report.get('ambiguous_total_forms', 0):,} "
        f"({report.get('ambiguous_skeletons_diacritized_pct', 0.0)}%)",
        flush=True,
    )
    print(f"  ambiguous_unresolved: {report.get('ambiguous_unresolved_count', 0):,}", flush=True)
    top30 = report.get("unresolved_ambiguous_top30") or []
    if top30:
        print("  Top 30 most frequent unresolved ambiguous skeletons:", flush=True)
        for idx, item in enumerate(top30, start=1):
            cands_str = ", ".join(item.get("candidates") or []) or "-"
            samp_str = ", ".join(item.get("sample_en") or []) or "-"
            print(
                f"    {idx:2d}. {item.get('ar', '')} ({item.get('voc', '')}) | rank={item.get('rank', 999999)} | "
                f"unresolved_matches={item.get('unresolved_matches', 0)} | "
                f"candidates={item.get('candidate_count', 0)} [{cands_str}] | sample=[{samp_str}]",
                flush=True,
            )
    else:
        print("  Top 30 most frequent unresolved ambiguous skeletons: (none)", flush=True)

    # Print [gate] ... lines in ONE contiguous block at the very end of the build log
    print("\n=== QUALITY GATE SUMMARY ===", flush=True)
    for g in report.get("gates") or []:
        res = "PASS" if g["passed"] else "FAIL"
        print(
            f"[gate] {g['name']} | value={g['value']} | threshold={g['threshold']} | {res}",
            flush=True,
        )
    failed = [g["name"] for g in (report.get("gates") or []) if not g["passed"]]
    if failed:
        print(f"Failed Gates: {', '.join(failed)}", flush=True)
    print(f"Overall Gate Result: {'PASS' if report.get('passed') else 'FAIL'}\n", flush=True)


def serialize_pack(words_list: list, idioms_list: list, reverse_list: list, out_path: str, collision_stats: dict = None):
    stats = {
        "words": len(words_list),
        "idioms": len(idioms_list),
        "reverse_ar": len(reverse_list),
    }
    if collision_stats:
        stats["ambiguous_skeletons"] = collision_stats.get("ambiguous_skeletons", 0)
        stats["ambiguous_vocalized_forms"] = collision_stats.get("ambiguous_vocalized_forms", 0)
        stats["ambiguous_unresolved_count"] = collision_stats.get("ambiguous_unresolved_count", 0)
        stats["diacritized_reverse_count"] = collision_stats.get("diacritized_reverse_count", 0)
        stats["diacritized_reverse_ratio"] = collision_stats.get("diacritized_reverse_ratio", 0.0)
    payload = {
        "version": 2,
        "generated_at": datetime.datetime.now(datetime.timezone.utc).isoformat(),
        "stats": stats,
        "words": words_list,
        "idioms": idioms_list,
        "reverse_ar": reverse_list,
    }
    tmp_path = out_path + ".tmp"
    with gzip.open(tmp_path, "wt", encoding="utf-8", compresslevel=9) as gz:
        json.dump(payload, gz, ensure_ascii=False, separators=(",", ":"))
    os.replace(tmp_path, out_path)
    return os.path.getsize(out_path)


def write_markdown_report(report: dict, md_path: str, source_label: str):
    lines = [
        f"## Pack Verification Summary ({source_label})",
        f"- **Gate Status**: **{'PASS' if report.get('passed') else 'FAIL'}**",
        f"- **Words Kept**: `{report.get('total_words', 0):,}` (EN: `{report.get('en_words', 0):,}`, AR: `{report.get('ar_words', 0):,}`)",
        f"- **Senses Kept**: `{report.get('total_senses', 0):,}` (`{report.get('senses_with_arabic_pct', 0.0)}%` with Arabic; top-10k first 3 senses: `{report.get('top10k_first3_arabic_pct', 0.0)}%`)",
        f"- **Idioms & Phrasal Verbs Kept**: `{report.get('total_idioms', 0):,}` (`{report.get('idioms_complete_pct', 0.0)}%` complete with Arabic meaning, explanation & translated example; Useful phrases separated: `{report.get('useful_phrases_count', 0):,}`)",
        f"- **Reverse Arabic Forms**: `{report.get('total_reverse_ar', 0):,}` "
        f"(ambiguous skeletons diacritized: `{report.get('ambiguous_skeletons_diacritized_pct', 0.0)}%` across `{report.get('ambiguous_skeletons', 0):,}` skeletons; "
        f"`ambiguous_unresolved`: `{report.get('ambiguous_unresolved_count', 0):,}`; "
        f"top 10k diacritized: `{report.get('diacritized_top10k_pct', 0.0)}%`; "
        f"overall diacritized: `{report.get('diacritized_reverse_pct', 0.0)}%`)",
        f"- **Colloquial & Slang**: `{report.get('colloquial_variant_count', 0):,}` variants across `{report.get('colloquial_word_count', 0):,}` entries (`{report.get('egyptian_variant_count', 0):,}` Egyptian), `{report.get('slang_item_count', 0):,}` slang items",
    ]
    if report.get("compressed_size_bytes", 0) > 0:
        lines.append(
            f"- **Compressed Pack Size**: `{report['compressed_size_bytes']:,}` bytes (`{report.get('compressed_size_mb', 0.0)} MB`)"
        )
    lines.extend([
        "",
        "| Gate | Value | Threshold | Result |",
        "| :--- | :--- | :--- | :--- |",
    ])
    for g in report.get("gates") or []:
        lines.append(f"| `{g['name']}` | `{g['value']}` | `{g['threshold']}` | **{'PASS' if g['passed'] else 'FAIL'}** |")
    top30 = report.get("unresolved_ambiguous_top30") or []
    if top30:
        lines.extend([
            "",
            "### Top 30 Most Frequent Unresolved Ambiguous Skeletons",
            "| # | Skeleton | Rank | Unresolved Matches | Known Candidates | Sample Meanings |",
            "| :--- | :--- | :--- | :--- | :--- | :--- |",
        ])
        for idx, item in enumerate(top30, start=1):
            cands_str = ", ".join(item.get("candidates") or []) or "-"
            samp_str = ", ".join(item.get("sample_en") or []) or "-"
            lines.append(
                f"| `{idx}` | `{item.get('ar', '')}` | `{item.get('rank', 999999)}` | "
                f"`{item.get('unresolved_matches', 0)}` | `{cands_str}` | `{samp_str}` |"
            )
    rc = report.get("removed_counts") or {}
    if any(rc.values()):
        lines.extend(["", "### Pruned / Folded Items"])
        for k, v in rc.items():
            lines.append(f"- `{k}`: `{v:,}`")
    ss = report.get("section_sizes") or {}
    if ss:
        lines.extend([
            "",
            "### Section Size Breakdown",
            "| Section | Raw MB | Est. Compressed MB | Share |",
            "| :--- | :--- | :--- | :--- |",
        ])
        for k in ("senses", "idioms", "reverse_ar", "colloquial", "examples", "words_meta"):
            if k in ss:
                s = ss[k]
                lines.append(f"| `{k}` | `{s['raw_mb']} MB` | `{s['est_compressed_mb']} MB` | `{s['share_pct']}%` |")
    with open(md_path, "w", encoding="utf-8") as mf:
        mf.write("\n".join(lines) + "\n")


# ==============================================================================
# Fixture Verification & Pack Auditor
# ==============================================================================

def run_fixture_verification(out_report_path: str = None, out_pack_path: str = None) -> dict:
    """
    Deterministic multi-source fixture harness testing:
      - targeted vocab filtering (dropping taxonomic / untranslated noise)
      - inflected-idiom leak folding ('divided up', 'shared out', 'taken up', 'heated up',
        'taken with', 'taken for granted', 'played out', 'going away', 'digging up', 'running away',
        'eats with', 'eats away') -> base phrasal verb
      - untranslated sense & incomplete idiom removal + reporting
      - Wiktionary vocalized forms + selective diacritizer (>=90% top-10k, >=80% overall)
      - gate table, section size breakdown, colloquial Egyptian & slang, golden homographs
    """
    import tempfile

    sample_entries = []
    for v in GOLDEN_VERBS_30:
        sample_entries.append({
            "word": v,
            "pos": "noun",
            "senses": [{"glosses": [f"A noun sense of {v}."], "tags": ["rare"]}],
            "translations": [{"code": "ar", "word": "اِسْم", "sense": f"noun sense of {v}"}],
        })
        sample_entries.append({
            "word": v,
            "pos": "verb",
            "senses": [{"glosses": [f"To perform the core action of {v}."], "examples": [{"text": f"I {v} well."}]}],
            "translations": [{"code": "ar", "word": "يَفْعَلُ" if v != "eat" else "يَأْكُلُ", "sense": f"perform the core action of {v}"}],
        })

    # Include an untranslated sense + a taxonomic rare entry + an incomplete idiom to test pruning
    sample_entries.extend([
        {
            "word": "eat",
            "pos": "verb",
            "senses": [{"glosses": ["Rare obscure regional sense lacking translation."]}],
        },
        {
            "word": "taxonomicus_obscurus",
            "pos": "name",
            "tags": ["taxonomic"],
            "senses": [{"glosses": ["A taxonomic genus of beetles."], "tags": ["taxonomic"]}],
        },
        {
            "word": "untranslated_rare_lemma",
            "pos": "noun",
            "senses": [{"glosses": ["Something rare without Arabic in Wiktionary."], "tags": ["archaic"]}],
        },
        {
            "word": "incomplete idiom missing ar",
            "pos": "idiom",
            "senses": [{"glosses": ["An idiom lacking Arabic and examples."], "tags": ["idiomatic"]}],
        },
        {
            "word": "eats", "pos": "verb",
            "senses": [{"glosses": ["third-person singular simple present indicative of eat"], "tags": ["form-of"], "form_of": [{"word": "eat"}]}],
        },
        {
            "word": "ate", "pos": "verb",
            "senses": [{"glosses": ["simple past tense of eat"], "tags": ["form-of"], "form_of": [{"word": "eat"}]}],
        },
        {
            "word": "eaten", "pos": "verb",
            "senses": [{"glosses": ["past participle of eat"], "tags": ["form-of"], "form_of": [{"word": "eat"}]}],
        },
        {
            "word": "children", "pos": "noun",
            "senses": [{"glosses": ["plural of child"], "tags": ["form-of"], "form_of": [{"word": "child"}]}],
        },
        # Exact inflected-idiom leak samples from CI log + their bases:
        {"word": "divide up", "pos": "verb", "tags": ["phrasal"], "senses": [{"glosses": ["To separate into shares or parts."], "examples": [{"text": "Let us divide up the work.", "translation": "لِنُقَسِّمِ الْعَمَلَ."}]}], "translations": [{"code": "ar", "word": "يُقَسِّمُ؛ يُوَزِّعُ", "sense": "separate"}]},
        {"word": "divided up", "pos": "verb", "senses": [{"glosses": ["simple past tense and past participle of divide up"], "tags": ["form-of"], "form_of": [{"word": "divide up"}]}, {"glosses": ["Split into shares."]}]},
        {"word": "share out", "pos": "verb", "tags": ["phrasal"], "senses": [{"glosses": ["To distribute portions fairly."], "examples": [{"text": "Share out the snacks among everyone.", "translation": "وَزِّعِ الْوَجَبَاتِ عَلَى الْجَمِيعِ."}]}], "translations": [{"code": "ar", "word": "يُوَزِّعُ بِالتَّسَاوِي", "sense": "distribute"}]},
        {"word": "shared out", "pos": "verb", "senses": [{"glosses": ["Distributed among a group."]}]},
        {"word": "take up", "pos": "verb", "tags": ["phrasal"], "senses": [{"glosses": ["To start a hobby or occupy space/time."], "examples": [{"text": "She decided to take up painting.", "translation": "قَرَّرَتْ أَنْ تَبْدَأَ الرَّسْمَ."}]}], "translations": [{"code": "ar", "word": "يَبْدَأُ؛ يَشْغَلُ", "sense": "start"}]},
        {"word": "taken up", "pos": "verb", "senses": [{"glosses": ["past participle of take up"], "tags": ["form-of"], "form_of": [{"word": "take up"}]}]},
        {"word": "heat up", "pos": "verb", "tags": ["phrasal"], "senses": [{"glosses": ["To make warm or become hotter."], "examples": [{"text": "Please heat up the soup.", "translation": "مِنْ فَضْلِكَ سَخِّنِ الْحَسَاءَ."}]}], "translations": [{"code": "ar", "word": "يُسَخِّنُ", "sense": "warm"}]},
        {"word": "heated up", "pos": "verb", "senses": [{"glosses": ["Having become warmer or more intense."]}]},
        {"word": "take with", "pos": "verb", "tags": ["phrasal"], "senses": [{"glosses": ["To bring something along."], "examples": [{"text": "Take an umbrella with you.", "translation": "خُذْ مِظَلَّةً مَعَكَ."}]}], "translations": [{"code": "ar", "word": "يَأْخُذُ مَعَهُ", "sense": "bring"}]},
        {"word": "taken with", "pos": "verb", "senses": [{"glosses": ["Charmed by or fascinated with."]}]},
        {"word": "taken for granted", "pos": "verb", "senses": [{"glosses": ["Not properly appreciated."]}]},
        {"word": "play out", "pos": "verb", "tags": ["phrasal"], "senses": [{"glosses": ["To unfold until the end."], "examples": [{"text": "Let us watch how events play out.", "translation": "لِنُرَاقِبْ كَيْفَ تَتَطَوَّرُ الْأَحْدَاثُ."}]}], "translations": [{"code": "ar", "word": "يَجْرِي؛ يَتَطَوَّرُ", "sense": "unfold"}]},
        {"word": "played out", "pos": "verb", "senses": [{"glosses": ["Exhausted or finished."]}]},
        {"word": "go away", "pos": "verb", "tags": ["phrasal"], "senses": [{"glosses": ["To leave a place or disappear."], "examples": [{"text": "Please go away now.", "translation": "اِذْهَبْ بَعِيداً الْآنَ."}]}], "translations": [{"code": "ar", "word": "يَنْصَرِفُ؛ يَغِيبُ", "sense": "leave"}]},
        {"word": "going away", "pos": "verb", "senses": [{"glosses": ["present participle and gerund of go away"], "tags": ["form-of"]}]},
        {"word": "dig up", "pos": "verb", "tags": ["phrasal"], "senses": [{"glosses": ["To unearth from the ground."], "examples": [{"text": "They tried to dig up old records.", "translation": "حَاوَلُوا اِسْتِخْرَاجَ السِّجِلَّاتِ الْقَدِيمَةِ."}]}], "translations": [{"code": "ar", "word": "يَحْفِرُ؛ يَسْتَخْرِجُ", "sense": "unearth"}]},
        {"word": "digging up", "pos": "verb", "senses": [{"glosses": ["Unearthing something buried."]}]},
        {"word": "run away", "pos": "verb", "tags": ["phrasal"], "senses": [{"glosses": ["To flee or escape quickly."], "examples": [{"text": "The cat tried to run away.", "translation": "حَاوَلَ الْقِطُّ أَنْ يَهْرُبَ."}]}], "translations": [{"code": "ar", "word": "يَهْرُبُ؛ يَفِرُّ", "sense": "flee"}]},
        {"word": "running away", "pos": "verb", "senses": [{"glosses": ["Escaping or fleeing."]}]},
        {"word": "eats with", "pos": "verb", "senses": [{"glosses": ["third-person singular simple present indicative of eat with"], "tags": ["form-of"]}]},
        {"word": "eats away", "pos": "verb", "senses": [{"glosses": ["third-person singular simple present indicative of eat away"], "tags": ["form-of"]}]},
        {
            "word": "eat away", "pos": "verb", "tags": ["phrasal"],
            "senses": [{"glosses": ["To erode or corrode gradually."], "tags": ["phrasal"], "examples": [{"text": "Rust can eat away the metal frame.", "translation": "يُمْكِنُ لِلصَّدَأِ أَنْ يُتْلِفَ الْإِطَارَ الْمَعْدِنِيَّ."}]}],
            "translations": [{"code": "ar", "word": "يَتَآكَلُ تَدْرِيجِيًّا", "sense": "erode"}],
        },
        {
            "word": "eat one's words", "pos": "verb",
            "senses": [{"glosses": ["To retract what one said earlier."], "tags": ["idiomatic"], "examples": [{"text": "He had to eat his words after seeing the result.", "translation": "اِضْطُرَّ إِلَى التَّرَاجُعِ عَنْ كَلَامِهِ بَعْدَ رُؤْيَةِ النَّتِيجَةِ."}]}],
            "translations": [{"code": "ar", "word": "يَتَرَاجَعُ عَنْ كَلَامِهِ", "sense": "retract"}],
        },
        {
            "word": "all cows eat grass", "pos": "phrase",
            "senses": [{"glosses": ["Mnemonic for the spaces of the bass clef (A, C, E, G) in music."]}],
            "translations": [{"code": "ar", "word": "تذكرة موسيقية لمسافات A, C, E, G"}],
        },
        {
            "word": "Leopards Eating People's Faces Party", "pos": "noun",
            "senses": [{"glosses": ["A satirical internet meme about voters harmed by policies they supported."]}],
            "translations": [{"code": "ar", "word": "حزب النمور الآكلة للوجوه"}],
        },
        {
            "word": "I don't eat beef", "pos": "phrase",
            "senses": [{"glosses": ["Phrasebook statement declaring one does not eat beef."]}],
            "translations": [{"code": "ar", "word": "أَنَا لَا آكُلُ لَحْمَ الْبَقَرِ"}],
        },
    ])

    words_map = {}
    idioms_map = {}
    reverse_ar = defaultdict(dict)
    freq_ranks = {v: i + 1 for i, v in enumerate(GOLDEN_VERBS_30)}
    counters = defaultdict(int)

    # Exercise Kaikki AR canonical/conjugation/plural extraction + voc_gloss_profiles
    ar_sample_entries = [
        {
            "word": "كتب",
            "pos": "verb",
            "forms": [
                {"form": "كَتَبَ", "tags": ["canonical"]},
                {"form": "يَكْتُبُ", "tags": ["imperfect"]},
            ],
            "senses": [{"glosses": ["write"]}],
        },
        {
            "word": "مدرسة",
            "pos": "noun",
            "head_templates": [{"args": {"1": "مَدْرَسَة"}}],
            "forms": [
                {"form": "مَدَارِس", "tags": ["plural"]},
            ],
            "senses": [{"glosses": ["school"]}],
        },
    ]

    # Also test unvocalized reverse entries that selective diacritizer + Wiktionary vocalization should elevate
    reverse_ar[("مكتبه", "مكتبة")]["library"] = {"en": "library", "pos": "noun", "def": "Collection of books.", "rank": 500, "src": "omwn"}
    reverse_ar[("استخدام", "استخدام")]["use"] = {"en": "use", "pos": "noun", "def": "Act of using.", "rank": 200, "src": "omwn"}
    reverse_ar[("تطوير", "تطوير")]["development"] = {"en": "development", "pos": "noun", "def": "Growth or advancement.", "rank": 350, "src": "omwn"}
    reverse_ar[("يكتب", "يكتب")]["write"] = {"en": "write", "pos": "verb", "def": "to compose text", "rank": 240, "src": "omwn"}

    with tempfile.NamedTemporaryFile(suffix=".jsonl.gz", delete=False) as tf_en, \
         tempfile.NamedTemporaryFile(suffix=".jsonl.gz", delete=False) as tf_ar:
        tmp_gz = tf_en.name
        tmp_ar_gz = tf_ar.name
    try:
        with gzip.open(tmp_ar_gz, "wt", encoding="utf-8") as gz_ar:
            for item in ar_sample_entries:
                gz_ar.write(json.dumps(item, ensure_ascii=False) + "\n")
        kaikki_ar_en_to_ar, voc_gloss_profiles = process_kaikki_arabic(tmp_ar_gz, freq_ranks, words_map, reverse_ar)

        with gzip.open(tmp_gz, "wt", encoding="utf-8") as gz:
            for item in sample_entries:
                gz.write(json.dumps(item, ensure_ascii=False) + "\n")
        process_kaikki_english(
            tmp_gz,
            freq_ranks,
            words_map,
            idioms_map,
            reverse_ar,
            {},
            kaikki_ar_en_to_ar=kaikki_ar_en_to_ar,
            counters=counters,
            voc_gloss_profiles=voc_gloss_profiles,
        )
    finally:
        if os.path.exists(tmp_gz):
            os.remove(tmp_gz)
        if os.path.exists(tmp_ar_gz):
            os.remove(tmp_ar_gz)

    # Give complete defAr to fixture phrasals
    for p, meta in list(idioms_map.items()):
        if not meta.get("defAr") and meta.get("ar"):
            meta["defAr"] = meta["ar"]

    from colloquial_seed_data import apply_colloquial_seed_to_pack
    apply_curated_idioms(idioms_map)
    apply_curated_useful_phrases(words_map)
    apply_common_names(words_map, reverse_ar)
    apply_curated_ambiguous_arabic(reverse_ar)
    apply_colloquial_seed_to_pack(words_map, reverse_ar)
    fold_and_prune_inflected_idioms(idioms_map, words_map, counters)
    enrich_and_prune_coverage(words_map, idioms_map, LocalRoundTripTranslator(enable_mt=False), {}, counters)
    unresolved_meta = vocalize_pack_and_reconcile_reverse(
        words_map, idioms_map, reverse_ar, voc_gloss_profiles=voc_gloss_profiles
    )
    finalize_word_senses(words_map)

    reverse_list = build_reverse_list_from_reconciled(reverse_ar, unresolved_meta)
    words_sorted = sorted(words_map.values(), key=lambda x: (x.get("rank", 999999), x.get("word", "")))
    idioms_sorted = sorted(idioms_map.values(), key=lambda x: (x.get("rank", 999999), x.get("phrase", "")))

    compressed_bytes = 0
    if out_pack_path:
        collision_stats = analyze_arabic_collisions(reverse_list)
        compressed_bytes = serialize_pack(words_sorted, idioms_sorted, reverse_list, out_pack_path, collision_stats=collision_stats)

    section_sizes = compute_section_sizes(words_sorted, idioms_sorted, reverse_list, compressed_total=compressed_bytes)
    report = evaluate_pack_quality_gates(
        words_map=words_map,
        idioms_map=idioms_map,
        reverse_list=reverse_list,
        compressed_bytes=compressed_bytes,
        counters=counters,
        section_sizes=section_sizes,
    )

    assert report["passed"], f"Fixture gate failed: {report}"
    assert "taxonomicus_obscurus" not in words_map and "untranslated_rare_lemma" not in words_map
    assert "incomplete idiom missing ar" not in idioms_map
    assert "all cows eat grass" not in idioms_map and "leopards eating people's faces party" not in idioms_map
    assert "i don't eat beef" not in idioms_map
    assert any(up.get("phrase") == "I don't eat beef" for up in (words_map["eat"].get("usefulPhrases") or []))
    for leak in ("divided up", "shared out", "taken up", "heated up", "taken with", "taken for granted", "played out", "going away", "digging up", "running away", "eats away", "eats with"):
        assert leak not in idioms_map, f"Leak remained: {leak}"
    assert idioms_map["divide up"].get("forms") and any(f["form"] == "divided up" for f in idioms_map["divide up"]["forms"])
    assert idioms_map["eat away"].get("forms") and any(f["form"] == "eats away" for f in idioms_map["eat away"]["forms"])
    assert counters["removed_untranslated_senses"] >= 1
    assert counters["removed_incomplete_idioms"] >= 1
    assert any(g["voc"] == "مَكْتَبَة" for g in reverse_list)
    assert any(g["voc"] == "اِسْتِخْدَام" for g in reverse_list)

    if out_report_path:
        with open(out_report_path, "w", encoding="utf-8") as rf:
            json.dump(report, rf, indent=2, ensure_ascii=False)
    print_gate_diagnostics(report)
    return report


def verify_built_pack(pack_path: str, out_report_path: str = None) -> dict:
    if not os.path.exists(pack_path):
        raise FileNotFoundError(f"Pack not found: {pack_path}")

    compressed_bytes = os.path.getsize(pack_path)
    opener = gzip.open if pack_path.endswith(".gz") else open
    with opener(pack_path, "rt", encoding="utf-8") as fh:
        payload = json.load(fh)

    if isinstance(payload, dict):
        words_list = payload.get("words") or []
        idioms_list = payload.get("idioms") or []
        reverse_list = payload.get("reverse_ar") or []
    elif isinstance(payload, list):
        words_list = payload
        idioms_list = []
        reverse_list = []
    else:
        raise ValueError("Unsupported dictionary pack format")

    words_map = {}
    for w in words_list:
        word_str = (w.get("word") or "").strip()
        lang_str = (w.get("lang") or "en").lower()
        key = f"ar:{word_str}" if lang_str == "ar" else word_str.lower()
        if key:
            words_map[key] = w

    idioms_map = {
        (i.get("phrase") or "").strip().lower(): i
        for i in idioms_list
        if (i.get("phrase") or "").strip()
    }
    section_sizes = compute_section_sizes(words_list, idioms_list, reverse_list, compressed_total=compressed_bytes)

    existing_counters = {}
    if out_report_path and os.path.exists(out_report_path):
        try:
            with open(out_report_path, "r", encoding="utf-8") as erf:
                prev_rep = json.load(erf)
                for k, v in (prev_rep.get("removed_counts") or {}).items():
                    key_map = {
                        "untargeted_words": "removed_untargeted_words",
                        "proper_nouns": "removed_proper_nouns",
                        "rare_taxonomic_words": "removed_rare_taxonomic_words",
                        "rare_archaic_senses": "removed_rare_archaic_senses",
                        "untranslated_senses": "removed_untranslated_senses",
                        "incomplete_idioms": "removed_incomplete_idioms",
                        "noise_idioms": "removed_noise_idioms",
                        "moved_useful_phrases": "moved_useful_phrases",
                        "empty_words": "removed_empty_words",
                        "folded_inflected_idioms": "folded_inflected_idioms",
                    }
                    if k in key_map and v:
                        existing_counters[key_map[k]] = v
        except Exception:
            pass

    report = evaluate_pack_quality_gates(
        words_map=words_map,
        idioms_map=idioms_map,
        reverse_list=reverse_list,
        compressed_bytes=compressed_bytes,
        counters=existing_counters or None,
        section_sizes=section_sizes,
    )
    print_gate_diagnostics(report)
    if out_report_path:
        with open(out_report_path, "w", encoding="utf-8") as rf:
            json.dump(report, rf, indent=2, ensure_ascii=False)
    return report


def main():
    parser = argparse.ArgumentParser(description="Build dictionary-pack.json.gz (< 80 MB)")
    parser.add_argument("--out", default="dictionary-pack.json.gz", help="Output .json.gz file path")
    parser.add_argument("--cache-dir", default="/tmp/lexicon_build_cache", help="Download cache dir")
    parser.add_argument("--fail-on-gate", action="store_true", help="Fail non-zero if quality gates fail")
    parser.add_argument("--verify-fixtures", action="store_true", help="Run deterministic offline quality-gate harness")
    parser.add_argument("--fixture-pack-out", default="", help="Optional .json.gz path to serialize the fixture pack")
    parser.add_argument("--verify-pack", default="", help="Verify an already-built dictionary pack")
    parser.add_argument("--report-out", default="", help="Optional JSON metrics report path")
    parser.add_argument("--markdown-report", default="", help="Optional Markdown pack metrics report path")
    parser.add_argument("--disable-mt", action="store_true", help="Disable Argos Translate EN<->AR step")
    args = parser.parse_args()

    if args.verify_pack:
        report = verify_built_pack(args.verify_pack, args.report_out or None)
        if args.markdown_report:
            write_markdown_report(report, args.markdown_report, source_label=os.path.basename(args.verify_pack))
        if args.fail_on_gate and not report.get("passed"):
            sys.exit(1)
        return

    if args.verify_fixtures:
        report = run_fixture_verification(args.report_out or None, args.fixture_pack_out or None)
        if args.markdown_report:
            write_markdown_report(report, args.markdown_report, source_label="synthetic-fixtures")
        if args.fail_on_gate and not report.get("passed"):
            sys.exit(1)
        return

    os.makedirs(args.cache_dir, exist_ok=True)
    counters = defaultdict(int)
    freq_ranks = load_frequency_ranks(args.cache_dir, max_words=MAX_TOP_FREQ_WORDS)
    tatoeba_examples, tatoeba_en_to_ar = load_tatoeba_pairs(args.cache_dir)
    _, omwn_en_words, omwn_en_pos_ar, omwn_all_synsets = load_omwn_arabic_index(args.cache_dir)

    kaikki_en_path = os.path.join(args.cache_dir, "kaikki-en.jsonl.gz")
    if not os.path.exists(kaikki_en_path):
        if not download_file(KAIKKI_EN_URL, kaikki_en_path, "Kaikki English Wiktionary"):
            sys.exit("FATAL: Could not download Kaikki English Wiktionary dump")

    kaikki_ar_path = os.path.join(args.cache_dir, "kaikki-ar.jsonl.gz")
    if not os.path.exists(kaikki_ar_path):
        download_file(KAIKKI_AR_URL, kaikki_ar_path, "Kaikki Arabic Wiktionary")

    kaikki_arz_path = os.path.join(args.cache_dir, "kaikki-arz.jsonl.gz")
    if not os.path.exists(kaikki_arz_path):
        download_file(KAIKKI_ARZ_URL, kaikki_arz_path, "Kaikki Egyptian Arabic Wiktionary")

    words_map = {}
    idioms_map = {}
    reverse_ar = defaultdict(dict)

    # Stream Arabic & Egyptian Arabic FIRST so EN filtering knows every word translated on AR side too
    kaikki_ar_en_to_ar, voc_gloss_profiles = process_kaikki_arabic(kaikki_ar_path, freq_ranks, words_map, reverse_ar)
    process_kaikki_egyptian_arabic(
        kaikki_arz_path,
        freq_ranks,
        words_map,
        reverse_ar,
        voc_gloss_profiles=voc_gloss_profiles,
    )

    process_kaikki_english(
        gz_path=kaikki_en_path,
        freq_ranks=freq_ranks,
        words_map=words_map,
        idioms_map=idioms_map,
        reverse_ar=reverse_ar,
        tatoeba_examples=tatoeba_examples,
        tatoeba_en_to_ar=tatoeba_en_to_ar,
        omwn_en_words=omwn_en_words,
        omwn_en_pos_ar=omwn_en_pos_ar,
        kaikki_ar_en_to_ar=kaikki_ar_en_to_ar,
        counters=counters,
        voc_gloss_profiles=voc_gloss_profiles,
    )
    enrich_with_wordnet_and_omwn(
        freq_ranks=freq_ranks,
        words_map=words_map,
        idioms_map=idioms_map,
        reverse_ar=reverse_ar,
        omwn_all_synsets=omwn_all_synsets,
        omwn_en_pos_ar=omwn_en_pos_ar,
        kaikki_ar_en_to_ar=kaikki_ar_en_to_ar,
        tatoeba_examples=tatoeba_examples,
        voc_gloss_profiles=voc_gloss_profiles,
    )

    from colloquial_seed_data import apply_colloquial_seed_to_pack
    apply_curated_idioms(idioms_map)
    apply_curated_useful_phrases(words_map)
    apply_common_names(words_map, reverse_ar)
    apply_curated_ambiguous_arabic(reverse_ar)
    apply_colloquial_seed_to_pack(words_map, reverse_ar)
    fold_and_prune_inflected_idioms(idioms_map, words_map, counters)

    translator = LocalRoundTripTranslator(enable_mt=not args.disable_mt)
    enrich_and_prune_coverage(words_map, idioms_map, translator, tatoeba_examples, counters)
    unresolved_meta = vocalize_pack_and_reconcile_reverse(
        words_map, idioms_map, reverse_ar, voc_gloss_profiles=voc_gloss_profiles
    )
    finalize_word_senses(words_map)

    words_sorted = sorted(words_map.values(), key=lambda x: (x.get("rank", 999999), x["word"]))
    idioms_sorted = sorted(idioms_map.values(), key=lambda x: (x.get("rank", 999999), x["phrase"]))

    reverse_list = build_reverse_list_from_reconciled(reverse_ar, unresolved_meta)

    # Serialize FIRST so compressed size & section breakdown are ALWAYS produced (even if gate fails)
    max_words = len(words_sorted)
    max_idioms = len(idioms_sorted)
    max_reverse = len(reverse_list)
    size_bytes = 0
    w_slice = words_sorted
    i_slice = idioms_sorted
    r_slice = reverse_list

    for attempt in range(1, 7):
        w_slice = words_sorted[:max_words]
        i_slice = idioms_sorted[:max_idioms]
        r_slice = reverse_list[:max_reverse]
        slice_collisions = analyze_arabic_collisions(r_slice)
        size_bytes = serialize_pack(w_slice, i_slice, r_slice, args.out, collision_stats=slice_collisions)
        size_mb = size_bytes / (1024 * 1024)
        print(
            f"[pack attempt {attempt}] words={len(w_slice):,}, idioms={len(i_slice):,}, "
            f"reverse_ar={len(r_slice):,}, size={size_mb:.2f} MB"
        )
        if size_bytes <= MAX_PACK_BYTES:
            break
        max_words = max(25_000, int(max_words * 0.78))
        max_reverse = max(35_000, int(max_reverse * 0.78))
        max_idioms = max(2_000, int(max_idioms * 0.85))

    final_words_map = {
        (f"ar:{w['word']}" if (w.get("lang") or "en") == "ar" else w["word"].lower()): w
        for w in w_slice
    }
    final_idioms_map = {i["phrase"].lower(): i for i in i_slice}
    section_sizes = compute_section_sizes(w_slice, i_slice, r_slice, compressed_total=size_bytes)
    gate_report = evaluate_pack_quality_gates(
        words_map=final_words_map,
        idioms_map=final_idioms_map,
        reverse_list=r_slice,
        compressed_bytes=size_bytes,
        counters=counters,
        section_sizes=section_sizes,
    )
    print_gate_diagnostics(gate_report)
    if args.report_out:
        with open(args.report_out, "w", encoding="utf-8") as rf:
            json.dump(gate_report, rf, indent=2, ensure_ascii=False)
    if args.markdown_report:
        write_markdown_report(gate_report, args.markdown_report, source_label=os.path.basename(args.out))

    if args.fail_on_gate and not gate_report.get("passed"):
        sys.exit(1)


if __name__ == "__main__":
    main()
