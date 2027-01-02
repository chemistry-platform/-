#!/usr/bin/env python3
"""
Builds `dictionary-pack.json.gz` (< 80 MB, target 40-60 MB) from free, open linguistic datasets ONLY:
  1. English Frequency List (wordfreq top 60,000 / HermitDave fallback)
  2. Wiktionary via kaikki.org dumps (English, Arabic, Egyptian Arabic, CC BY-SA 4.0)
  3. Princeton WordNet & Open Multilingual WordNet Arabic (omw-1.4 + wn-data-arb.tab)
  4. Tatoeba EN<->AR bilingual sentence pairs (CC BY 2.0 FR)
  5. Optional local Argos Translate (MIT / OPUS-MT CPU) with strict round-trip definition check

Outputs schema v6 compatible with `OfflinePackManager.importPackFromJsonStream`:
{
  "version": 6,
  "packSchemaVersion": 6,
  "packBuildId": "...",
  "meta": {"packSchemaVersion": 6, "packBuildId": "...", "generatedAt": "...", "geminiMeanings": {...}},
  "generated_at": "...",
  "stats": {...},
  "words": [...],
  "idioms": [...],
  "compounds": [...],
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
import time
import urllib.request
from collections import Counter, defaultdict

PACK_SCHEMA_VERSION = 6
TARGET_IDEAL_BYTES = 58 * 1024 * 1024
MAX_PACK_BYTES = 79 * 1024 * 1024  # Strict < 80 MB with safety margin
MAX_TOP_FREQ_WORDS = 60_000
MAX_SENSES_PER_POS_TOP20K = 40
MAX_SENSES_PER_POS_DEFAULT = 25
MAX_SENSES_PER_WORD = 80
MAX_EXAMPLES_PER_SENSE = 1
MAX_REVERSE_FORMS = 60_000
MAX_REVERSE_MATCHES = 24
MAX_MT_SENSES = 150_000
MAX_MT_IDIOMS = 50_000
DEFAULT_MT_WALL_SECONDS = 1500.0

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
    "granted", "ahead", "aback", "together",
}

FORM_OF_GLOSS_RE = re.compile(
    r"(?i)^(?:"
    r"third[- ]person singular(?: simple present)?(?: indicative)?|"
    r"simple past(?: tense)?(?: and past participle)?|"
    r"past(?: tense)? and past participle|"
    r"past participle|"
    r"(?:simple )?past(?: tense)?|"
    r"present participle(?: and gerund)?|"
    r"gerund(?: and present participle)?|"
    r"(?:regular |irregular )?plural|"
    r"comparative(?: degree)?|"
    r"superlative(?: degree)?|"
    r"inflection|"
    r"contraction|abbreviation|initialism|acronym|clipping|diminutive|augmentative|shortening|variant|"
    r"(?:pa\.?\s*t\.?(?:\s*(?:and|&|/)\s*p\.?p\.?)?|pa\.?\s*pple\.?|p\.?\s*p\.?|p\.?\s*t\.?|pres\.?\s*pple\.?|3rd\s*sg\.?|pl\.?|comp\.?|sup\.?|ger\.?|alt\.?|var\.?|obs\.?|arch\.?|abbr\.?)|"
    r"alternative (?:spelling|form|letter case)|"
    r"(?:obsolete|archaic|dated|nonstandard|eye[- ]dialect)(?: spelling| form)?|"
    r"misspelling|deliberate misspelling|"
    r"nonstandard (?:spelling|form)"
    r")\s+(?:form\s+)?of\s+(?:the\s+(?:verb|noun|adjective|adverb)\s+)?([a-zA-Z][a-zA-Z' -]{0,48}?)(?:[.!?;:,].*)?$"
)

BARE_OF_FORM_GLOSS_RE = re.compile(
    r"(?i)^of\s+(?:the\s+(?:verb|noun|adjective|adverb)\s+)?([a-zA-Z][a-zA-Z'-]{1,40})\.?$"
)

ALT_FORM_ONLY_GLOSS_RE = re.compile(
    r"(?i)^(?:alternative (?:spelling|form|letter case)|obsolete (?:spelling|form)|"
    r"archaic (?:spelling|form)|dated (?:spelling|form)|misspelling|deliberate misspelling|"
    r"eye[- ]dialect(?: spelling)?|nonstandard (?:spelling|form)|variant|alt\.?|var\.?|obs\.?|arch\.?)\s+of\s+([a-zA-Z][a-zA-Z' -]{0,48}?)(?:[.!?;:,].*)?$"
)

NUMBERED_DUP_HEADWORD_RE = re.compile(r"^([a-zA-Z][a-zA-Z' -]{1,48}?)\s*(?:\((\d{1,2})\)|([1-9]))$")

DIALECT_OR_NONSTANDARD_TAGS = {
    "dialectal", "scots", "regional", "obsolete", "archaic", "dated", "rare",
    "nonstandard", "eye-dialect", "eye dialect", "alt-of", "alternative",
    "misspelling", "obsolete-form", "northern-england", "scotland", "ulster",
}

DIALECT_VARIANT_LABEL_AR = {
    "scots": ("Scots", "لهجة اسكتلندية"),
    "dialectal": ("Dialectal", "لهجة محلية"),
    "regional": ("Regional", "استعمال إقليمي"),
    "obsolete": ("Obsolete", "صيغة مهجورة"),
    "archaic": ("Archaic", "صيغة قديمة"),
    "dated": ("Dated", "استعمال قديم"),
    "nonstandard": ("Nonstandard", "صيغة غير قياسية"),
    "misspelling": ("Misspelling", "خطأ إملائي شائع"),
    "alternative": ("Alt. form", "صيغة بديلة"),
}

GOLDEN_VERBS_30 = [
    "be", "have", "do", "say", "go", "get", "make", "know", "think", "take",
    "see", "come", "want", "look", "use", "find", "give", "tell", "work", "call",
    "try", "ask", "need", "feel", "become", "leave", "put", "mean", "keep", "eat",
]
GOLDEN_VERBS_SET = set(GOLDEN_VERBS_30)

GOLDEN_18_VERBS = [
    "run", "play", "go", "take", "get", "make", "set", "put", "turn",
    "give", "come", "look", "see", "call", "break", "hold", "bring", "keep",
]
GOLDEN_18_VERBS_SET = set(GOLDEN_18_VERBS)

TOP_180_PROTECTED_LEMMAS = {
    # Core high-frequency verbs
    "be", "have", "do", "say", "go", "get", "make", "know", "think", "take",
    "see", "come", "want", "look", "use", "find", "give", "tell", "work", "call",
    "try", "ask", "need", "feel", "become", "leave", "put", "mean", "keep", "let",
    "begin", "seem", "help", "talk", "turn", "start", "show", "hear", "play", "run",
    "move", "like", "live", "believe", "hold", "bring", "happen", "write", "provide", "sit",
    "stand", "lose", "pay", "meet", "include", "continue", "set", "learn", "change", "lead",
    "understand", "watch", "follow", "stop", "create", "speak", "read", "allow", "add", "spend",
    "grow", "open", "walk", "win", "offer", "remember", "love", "consider", "appear", "buy",
    "wait", "serve", "die", "send", "expect", "build", "stay", "fall", "cut", "reach",
    "kill", "remain", "eat", "catch", "undertake", "sleep", "drink", "swim", "fly", "sing",
    "drive", "ride", "wear", "break", "choose", "draw", "throw", "teach", "tear", "forget",
    "forgive", "freeze", "hide", "bite", "blow", "shake", "shine", "shoot", "shut", "sink",
    "spin", "split", "spread", "spring", "steal", "stick", "strike", "swear", "sweep", "swing",
    "wake", "win", "bother", "rock", "slay", "bear", "beat", "arise", "rise", "hang",
    # Core high-frequency nouns & adjectives
    "time", "person", "year", "way", "day", "thing", "man", "world", "life", "hand",
    "part", "child", "eye", "woman", "place", "week", "case", "point", "government", "company",
    "number", "group", "problem", "fact", "water", "house", "family", "student", "system", "program",
    "question", "power", "money", "story", "night", "month", "book", "home", "room", "mother",
    "area", "country", "school", "state", "food", "head", "side", "body", "heart", "mind",
    "face", "friend", "father", "hour", "game", "line", "end", "member", "law", "car",
    "city", "community", "name", "president", "team", "minute", "idea", "kid", "back", "parent",
    "reason", "morning", "office", "door", "art", "war", "history", "party", "result", "education",
    "human", "an",
}

NOISE_SENSE_TAGS = {
    "taxonomic", "translingual", "scientific",
    "misspelling", "eye-dialect", "eye dialect", "obsolete-form",
}
RARE_OR_ARCHAIC_SENSE_TAGS = {"archaic", "obsolete", "dated", "rare", "historical", "dialectal"}
PROPER_NOUN_POS = {"name", "proper noun", "proper_noun", "symbol", "character", "punct", "punctuation", "letter", "syllable"}
SYMBOL_OR_JUNK_POS = {"symbol", "character", "punct", "punctuation", "letter", "syllable"}
VULGAR_OFFENSIVE_TAGS = {"vulgar", "offensive", "derogatory", "obscene", "sexual"}
ARCHAIC_RARE_TAGS = {"archaic", "obsolete", "dated", "rare", "dialectal", "slang", "historical"}
KEPT_REGISTER_TAGS = {
    "sports", "vulgar", "offensive", "derogatory",
    "archaic", "dated", "rare", "informal", "formal",
    "slang", "colloquial", "figurative", "idiomatic", "literary",
    "transitive", "intransitive", "us", "uk", "zoology",
}

STATIC_LABEL_MAP = {
    # Canonical 18 sense/register/domain labels (Part A6)
    "sports": "رياضة",
    "vulgar": "مبتذل",
    "offensive": "مسيء",
    "derogatory": "ازدرائي",
    "archaic": "قديم",
    "dated": "قديم الاستعمال",
    "rare": "نادر",
    "informal": "غير رسمي",
    "formal": "رسمي",
    "slang": "عامّي (لغة الشارع)",
    "colloquial": "عامّي",
    "figurative": "مجازي",
    "idiomatic": "اصطلاحي",
    "literary": "أدبي",
    "transitive": "متعدٍّ",
    "intransitive": "لازم",
    "us": "أمريكي",
    "uk": "بريطاني",
    "zoology": "علم الحيوان",
    # Compound & UI labels (Part B)
    "parts": "الأجزاء",
    "compound adjective": "صفة مركبة",
    "compound adjectives": "صفات مركبة",
    "compound noun": "اسم مركب",
    "compound nouns": "أسماء مركبة",
    "compound verb": "فعل مركب",
    "compound verbs": "أفعال مركبة",
    "awl": "قائمة الكلمات الأكاديمية",
}

TAG_CANON_MAP = {
    "sport": "sports", "sports": "sports", "athletics": "sports",
    "vulgar": "vulgar", "crude": "vulgar", "taboo": "vulgar", "obscene": "vulgar",
    "profanity": "vulgar", "sexual": "vulgar",
    "offensive": "offensive", "pejorative": "derogatory", "derogatory": "derogatory",
    "disparaging": "derogatory", "insult": "derogatory",
    "archaic": "archaic", "dated": "dated", "rare": "rare",
    "uncommon": "rare", "infrequent": "rare",
    "informal": "informal", "casual": "informal", "familiar": "informal",
    "formal": "formal", "elevated": "formal",
    "slang": "slang", "internet-slang": "slang", "cant": "slang", "jargon": "slang",
    "colloquial": "colloquial", "dialectal": "colloquial", "regional": "colloquial",
    "figurative": "figurative", "figuratively": "figurative", "metaphorical": "figurative",
    "idiomatic": "idiomatic", "idiom": "idiomatic",
    "literary": "literary", "poetic": "literary",
    "transitive": "transitive", "intransitive": "intransitive",
    "us": "us", "american": "us", "north-america": "us", "chiefly-us": "us",
    "uk": "uk", "british": "uk", "britain": "uk", "chiefly-uk": "uk",
    "zoology": "zoology", "of a zoology": "zoology",
}

STOPWORDS_EN = {
    "the", "a", "an", "and", "or", "of", "to", "in", "on", "at", "by", "for", "from",
    "with", "as", "is", "are", "was", "were", "be", "been", "being", "have", "has",
    "that", "this", "it", "its", "into", "one", "someone", "something", "somebody",
    "oneself", "usually", "often", "used", "especially", "relating", "person", "thing",
    "act", "state", "quality", "manner",
}

AR_STOPWORDS = {
    "في", "من", "على", "الى", "إلى", "عن", "مع", "او", "أو", "و", "ان", "أن",
    "إن", "لا", "لم", "لن", "ما", "هذا", "هذه", "ذلك", "تلك", "هو", "هي",
    "هم", "نحن", "انا", "أنا", "انت", "أنت", "كان", "كانت", "قد", "كل", "بعض",
}

SPECIALIZED_DOMAIN_TAGS = {
    "computing", "computer", "software", "sports", "sport", "athletics",
    "baseball", "cricket", "football", "golf", "poker", "chess", "cards",
    "law", "legal", "medicine", "medical", "anatomy", "politics", "political",
    "slang", "colloquial", "dialectal", "nautical", "heraldry", "military",
    "chemistry", "physics", "biology", "math", "mathematics", "finance",
    "accounting", "religion", "music", "grammar", "linguistics", "botany",
    "zoology", "printing", "publishing", "textiles", "hosiery",
}

SPECIALIZED_DOMAIN_DEF_CLUES = (
    "computer program", "execute a computer", "computing", "software", "algorithm",
    "database", "programming", "candidate in an election", "in an election",
    "baseball", "cricket", "inning", "wicket", "touchdown", "basketball",
    "stocking", "hosiery", "pantyhose", "nautical", "heraldry", "lawsuit",
    "plaintiff", "defendant", "anatomy", "chromosome", "grammar", "linguistics",
)

GOLDEN_10_FIRST_SENSE_EXPECTATIONS = {
    "run": ("ركض", "جري", "يجري", "يركض"),
    "eat": ("اكل", "طعام", "ياكل"),
    "go": ("ذهب", "انتقال", "يذهب"),
    "take": ("اخذ", "تناول", "ياخذ"),
    "get": ("حصل", "نال", "استلم", "يحصل"),
    "make": ("صنع", "جعل", "انشا", "يصنع", "يجعل"),
    "play": ("لعب", "تسل", "يلعب"),
    "give": ("اعط", "عطي", "منح", "يعطي", "يمنح"),
    "see": ("راي", "رى", "يري", "ابصر", "بصر"),
    "come": ("اتي", "جاء", "حضر", "ياتي"),
}

# Comprehensive irregular verb inflections -> base lemma (for folding multi-word phrasal leaks & inflection resolution)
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
    "undertakes": "undertake", "undertook": "undertake", "undertaken": "undertake", "undertaking": "undertake",
    "overtakes": "overtake", "overtook": "overtake", "overtaken": "overtake", "overtaking": "overtake",
    "mistakes": "mistake", "mistook": "mistake", "mistaken": "mistake", "mistaking": "mistake",
    "sees": "see", "saw": "see", "seen": "see", "seeing": "see",
    "comes": "come", "came": "come", "coming": "come",
    "becomes": "become", "became": "become", "becoming": "become",
    "overcomes": "overcome", "overcame": "overcome", "overcoming": "overcome",
    "wants": "want", "wanted": "want", "wanting": "want",
    "looks": "look", "looked": "look", "looking": "look",
    "uses": "use", "used": "use", "using": "use",
    "finds": "find", "found": "find", "finding": "find",
    "gives": "give", "gave": "give", "given": "give", "giving": "give",
    "forgives": "forgive", "forgave": "forgive", "forgiven": "forgive", "forgiving": "forgive",
    "tells": "tell", "told": "tell", "telling": "tell",
    "works": "work", "worked": "work", "working": "work",
    "calls": "call", "called": "call", "calling": "call",
    "tries": "try", "tried": "try", "trying": "try",
    "asks": "ask", "asked": "ask", "asking": "ask",
    "needs": "need", "needed": "need", "needing": "need",
    "feels": "feel", "felt": "feel", "feeling": "feel",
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
    "flies": "fly", "flew": "fly", "flown": "fly", "flying": "fly",
    "draws": "draw", "drew": "draw", "drawn": "draw", "drawing": "draw",
    "withdraws": "withdraw", "withdrew": "withdraw", "withdrawn": "withdraw", "withdrawing": "withdraw",
    "wears": "wear", "wore": "wear", "worn": "wear", "wearing": "wear",
    "tears": "tear", "tore": "tear", "torn": "tear", "tearing": "tear",
    "bears": "bear", "bore": "bear", "borne": "bear", "bearing": "bear",
    "swears": "swear", "swore": "swear", "sworn": "swear", "swearing": "swear",
    "forgets": "forget", "forgot": "forget", "forgotten": "forget", "forgetting": "forget",
    "hides": "hide", "hid": "hide", "hidden": "hide", "hiding": "hide",
    "bites": "bite", "bit": "bite", "bitten": "bite", "biting": "bite",
    "beats": "beat", "beaten": "beat", "beating": "beat",
    "rides": "ride", "rode": "ride", "ridden": "ride", "riding": "ride",
    "rises": "rise", "rose": "rise", "risen": "rise", "rising": "rise",
    "arises": "arise", "arose": "arise", "arisen": "arise", "arising": "arise",
    "shakes": "shake", "shook": "shake", "shaken": "shake", "shaking": "shake",
    "freezes": "freeze", "froze": "freeze", "frozen": "freeze", "freezing": "freeze",
    "wakes": "wake", "woke": "wake", "woken": "wake", "waking": "wake",
    "begins": "begin", "began": "begin", "begun": "begin", "beginning": "begin",
    "drinks": "drink", "drank": "drink", "drunk": "drink", "drinking": "drink",
    "sings": "sing", "sang": "sing", "sung": "sing", "singing": "sing",
    "rings": "ring", "rang": "ring", "rung": "ring", "ringing": "ring",
    "springs": "spring", "sprang": "spring", "sprung": "spring", "springing": "spring",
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
    "withholds": "withhold", "withheld": "withhold", "withholding": "withhold",
    "loses": "lose", "lost": "lose", "losing": "lose",
    "meets": "meet", "met": "meet", "meeting": "meet",
    "pays": "pay", "paid": "pay", "paying": "pay",
    "sells": "sell", "sold": "sell", "selling": "sell",
    "sends": "send", "sent": "send", "sending": "send",
    "sleeps": "sleep", "slept": "sleep", "sleeping": "sleep",
    "spends": "spend", "spent": "spend", "spending": "spend",
    "stands": "stand", "stood": "stand", "standing": "stand",
    "understands": "understand", "understood": "understand", "understanding": "understand",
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
    "forbids": "forbid", "forbade": "forbid", "forbidden": "forbid", "forbidding": "forbid",
    "slays": "slay", "slew": "slay", "slain": "slay", "slaying": "slay",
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

_BARE_OF_STOP_TARGETS = {
    "a", "an", "the", "or", "and", "all", "any", "each", "one", "some", "such",
    "this", "that", "these", "those", "relating", "pertaining", "being", "having",
    "course", "age", "late", "old", "yore", "note", "sorts", "sort", "necessity",
    "value", "interest", "use", "help", "good", "service", "importance",
    "significance", "consequence", "record", "concern", "intent", "peace", "time",
    "life", "truth", "fact", "nature", "duty", "honor", "honour", "love", "fear",
    "hope", "care", "word", "mind", "heart", "hand", "head", "body", "soul",
    "spirit", "light", "dark", "fire", "water", "air", "earth", "wind", "rain",
    "snow", "ice", "sun", "moon", "star", "sky", "sea", "land", "world", "god",
    "king", "man", "men", "woman", "women", "people", "child", "children",
    "family", "home", "house", "way", "day", "night", "year", "years", "work",
    "part", "place", "thing", "things", "power", "right", "order", "law", "war",
    "blood", "gold", "silver", "iron", "wood", "stone", "glass", "paper", "money", "food",
}


def _strip_leading_paren_markers(gloss: str) -> str:
    return re.sub(r"^(?:\([^)]{1,48}\)\s*)+", "", (gloss or "").strip()).strip()


def extract_form_of_info(gloss: str, sense_obj: dict = None, lang: str = "en") -> tuple:
    tags = {str(t).lower() for t in ((sense_obj or {}).get("tags") or [])}
    form_of_refs = (sense_obj or {}).get("form_of") or []
    base_from_ref = ""
    if form_of_refs and isinstance(form_of_refs[0], dict):
        base_from_ref = (form_of_refs[0].get("word") or "").strip().lower()

    stripped_gloss = _strip_leading_paren_markers(gloss)
    m = FORM_OF_GLOSS_RE.match(stripped_gloss)
    if m:
        raw_base = (base_from_ref or m.group(1)).strip().lower()
        gl = stripped_gloss.lower()
        if "third-person singular" in gl or "third person singular" in gl or "3rd sg" in gl:
            lbl = "3rd sg."
        elif "past participle" in gl and ("simple past" in gl or "past tense" in gl or "p.p" in gl):
            lbl = "pa. t. / p.p."
        elif "past participle" in gl or "pa. pple" in gl or "p.p" in gl:
            lbl = "pa. pple."
        elif "simple past" in gl or "past tense" in gl or "past of " in gl or "pa. t" in gl or "p.t" in gl:
            lbl = "pa. t."
        elif "present participle" in gl or "gerund" in gl or "pres. pple" in gl:
            lbl = "pres. pple."
        elif "plural" in gl or gl.startswith("pl"):
            lbl = "pl."
        elif "comparative" in gl or gl.startswith("comp"):
            lbl = "comp."
        elif "superlative" in gl or gl.startswith("sup"):
            lbl = "sup."
        else:
            lbl = "form"
        return True, lbl, raw_base

    if lang == "en":
        m_bare = BARE_OF_FORM_GLOSS_RE.match(stripped_gloss)
        if m_bare:
            cand_base = (base_from_ref or m_bare.group(1)).strip().lower()
            if cand_base and cand_base not in _BARE_OF_STOP_TARGETS:
                return True, "form", cand_base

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


_AR_TRANSLIT_CHARS = "ʔʕħḥḫṣḍṭẓġšūīāēōḵḏṯǧžʾʿːɡʒʃθðəɪʊæɑɒ"
_AR_LATIN_PAREN_RE = re.compile(
    rf"(?:(?<=[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF])\s*\([^)]+[a-zA-Z{_AR_TRANSLIT_CHARS}][^)]*\)"
    rf"|\s*\([^)]*[{_AR_TRANSLIT_CHARS}][^)]*\))"
)
_AR_IPA_SLASH_RE = re.compile(r"\s*/[^/\n]{2,64}/")
_AR_FORM_OF_RE = re.compile(
    r"(?i)^(?:(?:inflection|plural|feminine|masculine|dual|diminutive|elative|comparative|superlative|"
    r"verbal noun|masdar|active participle|passive participle|alternative spelling|alternate spelling|"
    r"alternative form|alternate form|variant|misspelling|obsolete spelling|dated spelling|"
    r"nonstandard spelling|uncommon spelling|rare spelling|superseded spelling|shortening|clipping|"
    r"abbreviation|contraction|initialism|form|singular|collective|singulative|paucal|"
    r"broken plural|sound plural|feminine plural|masculine plural|past tense|non-past|imperative|"
    r"apocopate|construct state|definite form|emphatic form|definite state)\s+of|"
    r"(?:first|second|third)[- ]person\s+[^:]*?\s+of)\s+([^\s:()/,;]+)(.*)$"
)
_AR_GRAMMAR_INFLECTION_LEAK_RE = re.compile(
    r"(?i)(?:\binflection of\b|\b(?:first|second|third)[- ]person\b|\bnon[- ]past\b|"
    r"\b(?:active|passive)\s+(?:indicative|subjunctive|jussive|imperative)\b|"
    r"\b(?:masculine|feminine)\s+(?:singular|plural|dual)\s+(?:past|non[- ]past|active|passive|imperative)\b)"
)
_RAW_INFLECTION_LEAK_RE = re.compile(
    rf"(?i)(?:\binflection of\b|\b(?:first|second|third)[- ]person\b|\bnon[- ]past\b|"
    rf"\b(?:active|passive)\s+(?:indicative|subjunctive|jussive|imperative)\b|"
    rf"\b(?:masculine|feminine)\s+(?:singular|plural|dual)\s+(?:past|non[- ]past|active|passive|imperative)\b|"
    rf"/[^/\n]*[{_AR_TRANSLIT_CHARS}]|\([^)]*[{_AR_TRANSLIT_CHARS}])"
)
_LEGIT_PRONOUN_OR_GRAMMAR_DEF_RE = re.compile(
    r"(?i)\b(?:pronoun|determiner|possessive|demonstrative|interrogative|relative(?:\s+pronoun)?|"
    r"enclitic|proclitic|clitic|bound\s+(?:pronoun|morpheme)|object\s+(?:pronoun|suffix|prefix)|"
    r"subject\s+(?:pronoun|suffix|prefix)|attached\s+pronoun|possessive\s+suffix|"
    r"independent\s+pronoun|personal\s+pronoun|reflexive|suffix|prefix|affix|ending|"
    r"verb\s+ending|feminine\s+ending|plural\s+marker|grammatical\s+marker|marker|"
    r"preposition|postposition|article|particle|conjunction|interjection|copula|"
    r"auxiliary|numeral|quantifier|negation|vocative|diminutive|case\s+ending|nominalizer)\b"
)
_HARD_RAW_INFLECTION_MARKER_RE = re.compile(
    rf"(?i)(?:\binflection of\b|\bnon[- ]past\b|"
    rf"\b(?:active|passive)\s+(?:indicative|subjunctive|jussive|imperative)\b|"
    rf"\b(?:masculine|feminine)\s+(?:singular|plural|dual)\s+(?:past|non[- ]past|active|passive|imperative)\b|"
    rf"/[^/\n]*[{_AR_TRANSLIT_CHARS}]|\([^)]*[{_AR_TRANSLIT_CHARS}])"
)
_DIALECT_DEF_PREFIX_RE = re.compile(r"(?i)^\[(?:egyptian|levantine|gulf|maghrebi|iraqi|colloquial|msa)\]\s*")


def is_raw_inflection_leak(text: str) -> bool:
    """
    Returns True for raw Wiktionary verb/form-of inflection dumps (e.g. 'inflection of ...',
    'non-past active indicative', IPA/transliteration leaks), while exempting legitimate
    pronoun and grammar definitions (e.g. 'second-person singular masculine pronoun' or
    '[egyptian] first-person plural subject prefix').
    """
    s = _DIALECT_DEF_PREFIX_RE.sub("", (text or "").strip()).strip()
    if not s:
        return False
    if _HARD_RAW_INFLECTION_MARKER_RE.search(s):
        return True
    if _RAW_INFLECTION_LEAK_RE.search(s):
        if _LEGIT_PRONOUN_OR_GRAMMAR_DEF_RE.search(s):
            return False
        return True
    return False


def map_arabic_grammatical_label(raw_desc: str) -> tuple:
    low = re.sub(r"\s+", " ", (raw_desc or "").strip().lower())
    if not low:
        return ("Inflected form", "صيغة صرفية")
    if "verbal noun" in low or "masdar" in low:
        return ("Verbal noun (Masdar)", "المصدر")
    if "active participle" in low:
        return ("Active participle", "اسم الفاعل")
    if "passive participle" in low:
        return ("Passive participle", "اسم المفعول")
    if "broken plural" in low or "plural" in low:
        if "feminine" in low:
            return ("Feminine plural", "جمع المؤنث")
        if "masculine" in low:
            return ("Masculine plural", "جمع المذكر")
        return ("Plural", "الجمع")
    if "dual" in low:
        return ("Dual", "المثنى")
    if "feminine" in low and "singular" in low and "person" not in low:
        return ("Feminine singular", "المفردة المؤنثة")
    if "imperative" in low:
        if "feminine" in low and "singular" in low:
            return ("Imperative, feminine singular", "الأمر للمفردة المخاطبة")
        if "plural" in low:
            return ("Imperative, plural", "الأمر للجمع")
        return ("Imperative, masculine singular", "الأمر للمفرد المخاطب")

    tense_en = ""
    tense_ar = ""
    if "non-past" in low or "imperfect" in low or "present" in low:
        if "subjunctive" in low:
            tense_en, tense_ar = "Present subjunctive", "المضارع المنصوب"
        elif "jussive" in low:
            tense_en, tense_ar = "Present jussive", "المضارع المجزوم"
        else:
            tense_en, tense_ar = "Present", "المضارع"
    elif "past" in low or "perfect" in low:
        tense_en, tense_ar = "Past", "الماضي"

    person_en = ""
    person_ar = ""
    if "first-person" in low or "first person" in low or "1st" in low:
        if "plural" in low:
            person_en, person_ar = "first person plural", "للمتكلمين"
        else:
            person_en, person_ar = "first person singular", "للمتكلم"
    elif "second-person" in low or "second person" in low or "2nd" in low:
        if "feminine" in low and "singular" in low:
            person_en, person_ar = "second person feminine singular", "للمفردة المخاطبة"
        elif "plural" in low:
            person_en, person_ar = "second person plural", "للمخاطبين"
        else:
            person_en, person_ar = "second person masculine singular", "للمخاطب المفرد"
    elif "third-person" in low or "third person" in low or "3rd" in low:
        if "feminine" in low and "plural" in low:
            person_en, person_ar = "third person feminine plural", "لجمع الغائبات"
        elif "feminine" in low:
            person_en, person_ar = "third person feminine singular", "للمفردة الغائبة"
        elif "plural" in low:
            person_en, person_ar = "third person masculine plural", "لجمع الغائبين"
        elif "dual" in low:
            person_en, person_ar = "third person dual", "للمثنى الغائب"
        else:
            person_en, person_ar = "third person masculine singular", "للمفرد الغائب"

    if tense_en and person_en:
        return (f"{tense_en}, {person_en}", f"{tense_ar} {person_ar}")
    if tense_en:
        return (tense_en, tense_ar)
    if "feminine" in low:
        return ("Feminine form", "صيغة المؤنث")
    if "alternative" in low:
        return ("Alternative form", "صيغة بديلة")
    return ("Inflected form", "صيغة صرفية")


def sanitize_arabic_entry_english_gloss(gloss: str) -> str:
    s = (gloss or "").strip()
    if not s:
        return ""
    if _AR_GRAMMAR_INFLECTION_LEAK_RE.search(s) and not _LEGIT_PRONOUN_OR_GRAMMAR_DEF_RE.search(s):
        return ""
    if _HARD_RAW_INFLECTION_MARKER_RE.search(s):
        # Allow stripping pure inline IPA/romanization when there are no verb-inflection dumps
        s_check = _AR_IPA_SLASH_RE.sub("", s)
        s_check = _AR_LATIN_PAREN_RE.sub("", s_check)
        if _HARD_RAW_INFLECTION_MARKER_RE.search(s_check):
            return ""
    s = _AR_IPA_SLASH_RE.sub("", s)
    s = _AR_LATIN_PAREN_RE.sub("", s)
    s = re.sub(r"\s*:\s*$", "", s)
    s = re.sub(r"\s+", " ", s).strip(" .,;:")
    if not s or is_raw_inflection_leak(s) or "ʔ" in s or "ʕ" in s:
        return ""
    if ":" in s:
        low = s.lower()
        if any(tok in low for tok in ("indicative", "subjunctive", "jussive", "non-past", "imperative")):
            return ""
    return s


def extract_arabic_form_of_info(gloss: str, sense_obj: dict = None) -> tuple:
    """
    Parses Wiktionary Arabic form-of entries such as:
      "inflection of أَكَلَ (ʔakala): يَأْكُلُ (yaʔkulu) /jaʔ.ku.lu/: third-person masculine singular non-past active indicative"
    Returns `(is_form_of, base_lemma_ar, voc_form_ar, label_en, label_ar)`.
    """
    tags = {str(t).lower() for t in ((sense_obj or {}).get("tags") or [])}
    form_of_refs = (sense_obj or {}).get("form_of") or []
    base_ref = ""
    if form_of_refs and isinstance(form_of_refs[0], dict):
        base_ref = (form_of_refs[0].get("word") or "").strip()

    raw = _strip_leading_paren_markers((gloss or "").strip())
    m = _AR_FORM_OF_RE.match(raw)
    if m or "form-of" in tags:
        cand_base = base_ref or (m.group(1) if m else "")
        if not cand_base:
            ar_m = ARABIC_TOKEN_RE.search(raw)
            cand_base = ar_m.group(1) if ar_m else ""
        if cand_base and has_arabic(cand_base):
            tail = (m.group(2) if m else raw) or ""
            # Look for explicit vocalized form after colon (": يَأْكُلُ (yaʔkulu)...")
            voc_form = ""
            parts = [p.strip() for p in tail.split(":") if p.strip()]
            for p in parts:
                ar_toks = ARABIC_TOKEN_RE.findall(p)
                if ar_toks and has_diacritics(ar_toks[0]):
                    voc_form = ar_toks[0]
                    break
            grammar_raw = parts[-1] if parts else tail
            grammar_raw = _AR_IPA_SLASH_RE.sub("", _AR_LATIN_PAREN_RE.sub("", grammar_raw)).strip()
            if not grammar_raw:
                grammar_raw = raw.split(" of ", 1)[0] + " " + " ".join(sorted(tags))
            lbl_en, lbl_ar = map_arabic_grammatical_label(grammar_raw + " " + " ".join(sorted(tags)))
            return (True, cand_base.strip(), voc_form, lbl_en, lbl_ar)
    return (False, "", "", "", "")


CURATED_ARABIC_VERBS = {
    "أَكَلَ": {
        "pos": "verb",
        "rank": 120,
        "shortEn": ["eat", "consume", "have a meal", "erode"],
        "senses": [
            {"pos": "verb", "def": "eat; consume food", "ar": "أَكَلَ", "examples": ["أَكَلَ الطَّعَامَ الطَّازَجَ."], "exEn": ["He ate fresh food."]},
            {"pos": "verb", "def": "have a meal", "ar": "أَكَلَ", "examples": ["أَكَلْنَا مَعاً فِي الْمَطْعَمِ."], "exEn": ["We had a meal together at the restaurant."]},
            {"pos": "verb", "def": "corrode; wear away gradually", "ar": "أَكَلَ", "examples": ["أَكَلَ الصَّدَأُ الْحَدِيدَ."], "exEn": ["Rust corroded the iron."]},
        ],
        "verbForms": [
            {"name": "Past", "nameAr": "الماضي", "form": "أَكَلَ", "meaning": "ate", "tense": "Past simple", "ex": "أَكَلَ الطِّفْلُ التُّفَّاحَةَ.", "exAr": "The child ate the apple."},
            {"name": "Present", "nameAr": "المضارع", "form": "يَأْكُلُ", "meaning": "eats", "tense": "Present simple", "ex": "يَأْكُلُ الطَّعَامَ الصِّحِّيَّ.", "exAr": "He eats healthy food."},
            {"name": "Imperative", "nameAr": "الأمر", "form": "كُلْ", "meaning": "eat!", "tense": "Imperative", "ex": "كُلْ بِهُدُوءٍ.", "exAr": "Eat calmly."},
            {"name": "Masdar", "nameAr": "المصدر", "form": "أَكْل", "meaning": "eating", "tense": "Verbal Noun", "ex": "الْأَكْلُ الْمُتَوَازِنُ مُفِيدٌ.", "exAr": "Balanced eating is beneficial."},
            {"name": "Active participle", "nameAr": "اسم الفاعل", "form": "آكِل", "meaning": "eater / eating", "tense": "Participle", "ex": "هُوَ آكِلٌ لِلْخُضْرَاوَاتِ.", "exAr": "He is an eater of vegetables."},
            {"name": "Passive participle", "nameAr": "اسم المفعول", "form": "مَأْكُول", "meaning": "eaten / edible", "tense": "Participle", "ex": "الطَّعَامُ مَأْكُولٌ.", "exAr": "The food is eaten."},
        ],
        "inflections": [
            ("يَأْكُلُ", "ياكل", "Present, third person masculine singular", "المضارع للمفرد الغائب", "eats"),
            ("يَأْكُلُ", "يأكل", "Present, third person masculine singular", "المضارع للمفرد الغائب", "eats"),
            ("يَأْكُلُونَ", "ياكلو", "Present, third person masculine plural", "المضارع لجمع الغائبين", "they eat"),
            ("أَكَلْتُ", "أكلت", "Past, first person singular", "الماضي للمتكلم", "I ate"),
            ("أَكَلْتَ", "اكلت", "Past, second person masculine singular", "الماضي للمخاطب", "you ate"),
            ("أَكَلُوا", "اكلوا", "Past, third person masculine plural", "الماضي لجمع الغائبين", "they ate"),
            ("كُلِي", "كلي", "Imperative, feminine singular", "الأمر للمفردة المخاطبة", "eat (fem.)"),
            ("كُلْ", "كل", "Imperative, masculine singular", "الأمر للمفرد المخاطب", "eat!"),
        ],
    },
    "كَتَبَ": {
        "pos": "verb",
        "rank": 130,
        "shortEn": ["write", "compose", "inscribe", "record"],
        "senses": [
            {"pos": "verb", "def": "write; put words on paper", "ar": "كَتَبَ", "examples": ["كَتَبَ الطَّالِبُ الدَّرْسَ."], "exEn": ["The student wrote the lesson."]},
            {"pos": "verb", "def": "compose; author text", "ar": "كَتَبَ", "examples": ["كَتَبَ مَقَالاً جَدِيداً."], "exEn": ["He wrote a new article."]},
        ],
        "verbForms": [
            {"name": "Past", "nameAr": "الماضي", "form": "كَتَبَ", "meaning": "wrote", "tense": "Past simple", "ex": "كَتَبَ الطَّالِبُ الدَّرْسَ.", "exAr": "The student wrote the lesson."},
            {"name": "Present", "nameAr": "المضارع", "form": "يَكْتُبُ", "meaning": "writes", "tense": "Present simple", "ex": "يَكْتُبُ رِسَالَةً كُلَّ أُسْبُوعٍ.", "exAr": "He writes a letter every week."},
            {"name": "Imperative", "nameAr": "الأمر", "form": "اُكْتُبْ", "meaning": "write!", "tense": "Imperative", "ex": "اُكْتُبْ بِخَطٍّ وَاضِحٍ.", "exAr": "Write clearly."},
            {"name": "Masdar", "nameAr": "المصدر", "form": "كِتَابَة", "meaning": "writing", "tense": "Verbal Noun", "ex": "الْقِرَاءَةُ وَالْكِتَابَةُ أَسَاسُ الْعِلْمِ.", "exAr": "Reading and writing are fundamental."},
            {"name": "Active participle", "nameAr": "اسم الفاعل", "form": "كَاتِب", "meaning": "writer", "tense": "Participle", "ex": "هَذَا كَاتِبٌ مَشْهُورٌ.", "exAr": "This is a famous writer."},
            {"name": "Passive participle", "nameAr": "اسم المفعول", "form": "مَكْتُوب", "meaning": "written", "tense": "Participle", "ex": "الْعُنْوَانُ مَكْتُوبٌ.", "exAr": "The address is written."},
        ],
        "inflections": [
            ("يَكْتُبُ", "يكتب", "Present, third person masculine singular", "المضارع للمفرد الغائب", "writes"),
            ("كَتَبُوا", "كتبوا", "Past, third person masculine plural", "الماضي لجمع الغائبين", "they wrote"),
            ("كَتَبْتُ", "كتبت", "Past, first person singular", "الماضي للمتكلم", "I wrote"),
            ("اُكْتُبْ", "اكتب", "Imperative, masculine singular", "الأمر للمفرد المخاطب", "write!"),
        ],
    },
    "ذَهَبَ": {
        "pos": "verb",
        "rank": 140,
        "shortEn": ["go", "leave", "depart", "proceed"],
        "senses": [
            {"pos": "verb", "def": "go; travel to a place", "ar": "ذَهَبَ", "examples": ["ذَهَبَ إِلَى الْمَدْرَسَةِ مُبَكِّراً."], "exEn": ["He went to school early."]},
            {"pos": "verb", "def": "depart; leave", "ar": "ذَهَبَ", "examples": ["ذَهَبُوا قَبْلَ الظُّهْرِ."], "exEn": ["They left before noon."]},
        ],
        "verbForms": [
            {"name": "Past", "nameAr": "الماضي", "form": "ذَهَبَ", "meaning": "went", "tense": "Past simple", "ex": "ذَهَبَ إِلَى الْمَدْرَسَةِ مُبَكِّراً.", "exAr": "He went to school early."},
            {"name": "Present", "nameAr": "المضارع", "form": "يَذْهَبُ", "meaning": "goes", "tense": "Present simple", "ex": "يَذْهَبُ بِالْقِطَارِ.", "exAr": "He goes by train."},
            {"name": "Imperative", "nameAr": "الأمر", "form": "اِذْهَبْ", "meaning": "go!", "tense": "Imperative", "ex": "اِذْهَبْ الْآنَ.", "exAr": "Go now."},
            {"name": "Masdar", "nameAr": "المصدر", "form": "ذَهَاب", "meaning": "going", "tense": "Verbal Noun", "ex": "تَذْكِرَةُ ذَهَابٍ وَعَوْدَةٍ.", "exAr": "A round-trip ticket."},
            {"name": "Active participle", "nameAr": "اسم الفاعل", "form": "ذَاهِب", "meaning": "going", "tense": "Participle", "ex": "أَنَا ذَاهِبٌ إِلَى الْعَمَلِ.", "exAr": "I am going to work."},
            {"name": "Passive participle", "nameAr": "اسم المفعول", "form": "مَذْهُوب", "meaning": "gone to", "tense": "Participle", "ex": "هَذَا مَكَانٌ مَذْهُوبٌ إِلَيْهِ.", "exAr": "This is a frequented place."},
        ],
        "inflections": [
            ("يَذْهَبُ", "يذهب", "Present, third person masculine singular", "المضارع للمفرد الغائب", "goes"),
            ("ذَهَبُوا", "ذهبوا", "Past, third person masculine plural", "الماضي لجمع الغائبين", "they went"),
            ("ذَهَبْتُ", "ذهبت", "Past, first person singular", "الماضي للمتكلم", "I went"),
            ("اِذْهَبْ", "اذهب", "Imperative, masculine singular", "الأمر للمفرد المخاطب", "go!"),
        ],
    },
}


def is_dialectal_or_nonstandard_form_of(
    gloss: str,
    sense_obj: dict = None,
    entry_tags: set = None,
    form_rank: int = 999999,
    base_rank: int = 999999,
    base_word: str = "",
    form_word: str = "",
) -> bool:
    """
    Returns True if a form-of link should be REJECTED because it comes from a dialectal,
    Scots, regional, obsolete, archaic, dated, rare, nonstandard, alternative-form pointer,
    or points to a rarer lemma than the current word.
    """
    s_tags = {str(t).lower() for t in ((sense_obj or {}).get("tags") or [])}
    e_tags = {str(t).lower() for t in (entry_tags or set())}
    combined = s_tags | e_tags
    if combined & DIALECT_OR_NONSTANDARD_TAGS:
        return True
    gl = _strip_leading_paren_markers(gloss).lower()
    if ALT_FORM_ONLY_GLOSS_RE.match(gl):
        return True
    if any(m in (gloss or "").lower() for m in ("(scots)", "(dialect", "(obsolete", "(archaic", "(dated", "(rare", "(nonstandard", "scots form", "dialectal form")):
        return True
    bw = (base_word or "").strip().lower()
    fw = (form_word or "").strip().lower()
    if bw in {"rin"}:
        return True
    if fw and fw in TOP_180_PROTECTED_LEMMAS and fw not in IRREGULAR_INFLECTED_TO_BASE:
        return True
    if form_rank < 999999 and base_rank > form_rank:
        if not fw or IRREGULAR_INFLECTED_TO_BASE.get(fw) != bw:
            return True
    return False


def detect_dialect_or_variant_chip(tags: set, gloss: str = "") -> tuple:
    """Returns (label_en, label_ar) for a dialect/alt-form variant chip."""
    tset = {str(t).lower() for t in (tags or set())}
    gl = (gloss or "").lower()
    for key in ("scots", "dialectal", "regional", "obsolete", "archaic", "dated", "nonstandard", "misspelling", "alternative"):
        if key in tset or key in gl:
            return DIALECT_VARIANT_LABEL_AR[key]
    return ("Alt. form", "صيغة بديلة")


def normalize_numbered_headword(raw_word: str) -> str:
    """Folds numbered homograph headwords (`virus 1`, `virus (2)`) into unified `virus`."""
    w = (raw_word or "").strip()
    m = NUMBERED_DUP_HEADWORD_RE.match(w)
    if not m:
        return w
    candidate = m.group(1).strip()
    if len(candidate) >= 2 and candidate.lower() not in {"apollo", "factor", "level", "phase", "grade", "stage", "type", "chapter", "part", "section", "world"}:
        return candidate
    return w


def map_word_form_tag(raw_tag: str, pos: str = "") -> str:
    """
    Maps raw Wiktionary inflection tag -> clean English label (never with raw dots).
    Returns "" for disallowed tags (e.g. Plural on a verb).
    """
    t = re.sub(r"\s+", " ", (raw_tag or "").strip().lower()).strip(".")
    if not t:
        return ""
    norm_pos = (pos or "").strip().lower()
    if t in {"pl", "plural"}:
        if "verb" in norm_pos:
            return ""
        return "Plural"
    if t in {"pa. t", "pa t", "past", "past tense", "simple past", "past simple"}:
        return "Past simple"
    if t in {"pa. pple", "pa pple", "past participle", "p.p", "pp"}:
        return "Past participle"
    if t in {"pres. pple", "pres pple", "present participle", "v-ing"}:
        return "Present participle"
    if t in {"3rd sg", "third-person singular", "third person singular"}:
        return "Third-person singular"
    if t in {"comp", "comparative"}:
        return "Comparative"
    if t in {"sup", "superlative"}:
        return "Superlative"
    return raw_tag.strip().lstrip(".")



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
    pos: str = "",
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

    pos_low = (pos or "").strip().lower()
    if pos_low in {"noun", "adj", "adjective", "adv", "adverb", "proverb", "prep_phrase", "interj"}:
        return False, "", ""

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


_CORRELATIVE_ELLIPSIS_PATTERNS = (
    re.compile(r"\beither\s*(?:\.\.\.|…)\s*or\b", re.IGNORECASE),
    re.compile(r"\bneither\s*(?:\.\.\.|…)\s*nor\b", re.IGNORECASE),
    re.compile(r"\bfrom\s*(?:\.\.\.|…)\s*to\b", re.IGNORECASE),
    re.compile(r"\bnot\s+only\s*(?:\.\.\.|…)\s*but\b", re.IGNORECASE),
    re.compile(r"\bboth\s*(?:\.\.\.|…)\s*and\b", re.IGNORECASE),
    re.compile(r"\bwhether\s*(?:\.\.\.|…)\s*or\b", re.IGNORECASE),
    re.compile(r"\bbetween\s*(?:\.\.\.|…)\s*and\b", re.IGNORECASE),
    re.compile(r"\bas\s*(?:\.\.\.|…)\s*as\b", re.IGNORECASE),
    re.compile(r"\bso\s*(?:\.\.\.|…)\s*that\b", re.IGNORECASE),
    re.compile(r"\bsuch\s*(?:\.\.\.|…)\s*that\b", re.IGNORECASE),
    re.compile(r"\btoo\s*(?:\.\.\.|…)\s*to\b", re.IGNORECASE),
    re.compile(r"\bif\s*(?:\.\.\.|…)\s*then\b", re.IGNORECASE),
    re.compile(r"إِمَّا\s*(?:\.\.\.|…)\s*أَوْ|اما\s*(?:\.\.\.|…)\s*او"),
    re.compile(r"لَا\s*(?:\.\.\.|…)\s*وَلَا|لا\s*(?:\.\.\.|…)\s*ولا"),
    re.compile(r"مِنْ\s*(?:\.\.\.|…)\s*إِلَى|من\s*(?:\.\.\.|…)\s*الى|من\s*(?:\.\.\.|…)\s*إلى"),
    re.compile(r"سَوَاءٌ\s*(?:\.\.\.|…)\s*أَمْ|سواء\s*(?:\.\.\.|…)\s*أم"),
)


_RHETORICAL_TRAILING_CLAUSE_RE = re.compile(
    r"(?i)^(?:i\s+wonder|well(?:\s+then)?|oh(?:\s+(?:well|no|dear))?|wait(?:\s+until|\s+and\s+see|\s+then)?|"
    r"speak\s+of\s+the\s+devil|once\s+upon\s+a\s+time|"
    r"if\s+only|you\s+never\s+know|what\s+if|suppose|imagine|let\s+alone|not\s+to\s+mention|"
    r"and\s+so\s+on|and\s+so\s+forth|etc|to\s+be\s+continued|maybe|perhaps|who\s+knows|"
    r"we(?:'ll|\s+will)\s+see|you(?:'ll|\s+will)\s+see|or\s+else|just\s+in\s+case|never\s+mind|so\s+much\s+for|"
    r"here\s+goes|there\s+goes|after\s+all|you\s+know|i\s+mean|i\s+guess|i\s+suppose|i\s+don't\s+know|"
    r"don't\s+tell\s+me|surely\s+not|if\s+you\s+say\s+so|now\s+(?:what|then)|what\s+now|"
    r"all\s+of\s+a\s+sudden|that's\s+why|it's\s+just|if\s+you\s+like|as\s+it\s+were|"
    r"say\s+no\s+more|just\s+(?:wait|you\s+wait)|come\s+to\s+think\s+of\s+it|(?:you|i)\s+see|"
    r"alright(?:\s+then)?|all\s+right(?:\s+then)?|ok(?:ay)?(?:\s+then)?|so\s+then|fine\s+then|"
    r"anyway(?:s)?|please|sorry|goodbye|farewell|listen|remember|good\s+luck|be\s+careful|"
    r"no\s+matter|one\s+day|someday|some\s+day|if\s+you\s+ask\s+me|to\s+tell\s+the\s+truth|"
    r"in\s+that\s+case|at\s+any\s+rate|in\s+any\s+case|more\s+or\s+less|sooner\s+or\s+later|"
    r"until\s+next\s+time|see\s+you\s+soon|let(?:'s|\s+me)\s+(?:see|think)|i'm\s+not\s+sure|"
    r"that\s+depends|never\s+again|what\s+a\s+(?:pity|shame)|my\s+word|dear\s+me|"
    r"god\s+knows|heaven\s+knows|time\s+will\s+tell|who\s+would\s+have\s+thought|"
    r"actually|honestly|really|hmm+|uh+|um+)$"
)
_TRUNCATION_FRAGMENT_RE = re.compile(
    r"(?i)\b(?:truncated|incomplete|cut\s+off|excerpt|continued\s+on\s+page)\b"
)
_INLINE_ENGLISH_PLACEHOLDER_RE = re.compile(
    r"(?<=[A-Za-z0-9.,?!;:'\"-])\s*(?:\.\.\.|…)([,;:!?])?\s+(?=[A-Za-z0-9'\"(\[])"
)
_DANGLING_PREPOSITION_BEFORE_ELLIPSIS_RE = re.compile(
    r"(?i)\b(?:the|a|an|of|to|in|on|at|for|with|by|from|and|or|but|that|which|who|whom|whose|this|these|those|is|are|was|were|be|been|as)\s*(?:\.\.\.|…)$"
)


def has_ellipsis_truncation(text: str) -> bool:
    """
    Returns True ONLY for genuinely truncated text (leading ellipsis, broken fragments
    like '...من ر ...', Arabic trailing ellipsis, dangling preposition/article before '...',
    explicit truncation markers, bare non-rhetorical words like 'word...', or unmatched
    inline ellipses).
    Allows legitimate correlative placeholders ('either ... or', 'neither ... nor', 'from ... to',
    Arabic 'إِمَّا ... أَوْ'), clean inline English placeholders/pauses ('give ... a hand',
    'I wonder... what happened?', 'alright then..., well then...'), and known
    contemplative/rhetorical trailing English clauses ('I wonder...', 'well then...').
    """
    s = (text or "").strip()
    if not s or ("..." not in s and "\u2026" not in s):
        return False
    # Leading ellipsis is almost always a clipped fragment (e.g. '...من ر ...')
    if s.startswith("...") or s.startswith("\u2026"):
        return True
    if _TRUNCATION_FRAGMENT_RE.search(s):
        return True
    if s.endswith("...") or s.endswith("\u2026"):
        stem = re.sub(r"(?:\.\.\.|…)+$", "", s).strip()
        if not stem or has_arabic(stem):
            return True
        if _DANGLING_PREPOSITION_BEFORE_ELLIPSIS_RE.search(s):
            return True
        masked_stem = stem
        for pat in _CORRELATIVE_ELLIPSIS_PATTERNS:
            masked_stem = pat.sub(" ", masked_stem)
        masked_stem = _INLINE_ENGLISH_PLACEHOLDER_RE.sub(
            lambda m: (m.group(1) or "") + " ",
            masked_stem,
        )
        if ("..." in masked_stem) or ("\u2026" in masked_stem):
            return True
        trailing_clause = re.split(r"[,;:—–]+", masked_stem)[-1].strip().strip("\"'()")
        if _RHETORICAL_TRAILING_CLAUSE_RE.match(masked_stem.strip().strip("\"'()")):
            return False
        if trailing_clause and _RHETORICAL_TRAILING_CLAUSE_RE.match(trailing_clause):
            return False
        return True
    cleaned = s
    for pat in _CORRELATIVE_ELLIPSIS_PATTERNS:
        cleaned = pat.sub(" ", cleaned)
    if not has_arabic(cleaned):
        cleaned = _INLINE_ENGLISH_PLACEHOLDER_RE.sub(
            lambda m: (m.group(1) or "") + " ",
            cleaned,
        )
    return ("..." in cleaned) or ("\u2026" in cleaned)


def clean_text(text: str, max_len: int = 0) -> str:
    if not text:
        return ""
    return re.sub(r"\s+", " ", text).strip()


def is_bare_inflected_sense_gloss(def_text: str, headword: str) -> bool:
    """Rejects bare inflected tokens (e.g. 'sprung.' on 'spring') masquerading as senses."""
    stripped = _strip_leading_paren_markers(def_text or "").strip()
    if not stripped or " " in stripped.rstrip(".!? "):
        return False
    token = re.sub(r"[^a-z'-]", "", stripped.lower())
    hw = (headword or "").strip().lower()
    if not token or not hw or token == hw:
        return False
    if IRREGULAR_INFLECTED_TO_BASE.get(token) == hw:
        return True
    return token in (_word_surface_forms(hw) - {hw})


def normalize_tag_key(tag: str) -> str:
    tl = re.sub(r"\s+", " ", (tag or "").strip().lower()).strip(" .,:;")
    if not tl:
        return ""
    if tl in TAG_CANON_MAP:
        return TAG_CANON_MAP[tl]
    if tl.replace(" ", "-") in TAG_CANON_MAP:
        return TAG_CANON_MAP[tl.replace(" ", "-")]
    return ""


def strip_definition_markers(eng_def: str, existing_tags: list = None) -> tuple:
    """
    Part A2: Strips leading or inline editorial markers such as `(heading)`, `(sports)`,
    `(figuratively)`, `(transitive)`, `(of a zoology)` etc. from English definitions.
    - `(heading)` / `(heading only)` are silently dropped (never mapped to a tag or MT'd).
    - Known register/domain markers are normalized into `KEPT_REGISTER_TAGS`.
    Returns `(cleaned_def, normalized_tags)`.
    """
    text = (eng_def or "").strip()
    extracted_tags = []
    seen_tags = set()
    for t in (existing_tags or []):
        nt = normalize_tag_key(str(t))
        if nt and nt not in seen_tags:
            seen_tags.add(nt)
            extracted_tags.append(nt)

    if not text:
        return "", extracted_tags

    # Normalize broken Wiktionary "(of a zoology)" markers so domain tags extract cleanly
    text = re.sub(r"\(\s*of\s+a\s+([a-zA-Z\s-]{2,32})\s*\)", r"(\1)", text, flags=re.IGNORECASE)

    # Loop stripping leading parenthetical markers e.g. "(heading) (transitive) To consume..."
    leading_paren_re = re.compile(r"^\(([^)]{1,48})\)\s*")
    while True:
        m = leading_paren_re.match(text)
        if not m:
            break
        inner = m.group(1).strip()
        text = text[m.end():].strip()
        for part in re.split(r"[,;/]", inner):
            pl = re.sub(r"\s+", " ", part.strip().lower())
            if not pl or pl in ("heading", "headings", "heading only", "in headings"):
                continue
            nt = normalize_tag_key(pl)
            if nt and nt not in seen_tags:
                seen_tags.add(nt)
                extracted_tags.append(nt)

    # Also strip stray inline `(heading)` / `(heading only)` and stray space before punctuation (" .")
    text = re.sub(r"(?i)\(\s*headings?(?:\s+only)?\s*\)", "", text)
    text = re.sub(r"\s+", " ", text).strip()
    text = re.sub(r"\s+([.,;:!?])", r"\1", text).strip()
    if text:
        text = text[0].upper() + text[1:] if len(text) > 1 else text.upper()
        if not text.endswith((".", "!", "?", "…")):
            text += "."
    return text, extracted_tags


_AR_FUNC_STOPWORDS = {
    "في", "من", "علي", "على", "الي", "عن", "مع", "او", "و", "ان", "لا", "ما", "هو", "هي",
    "هذا", "هذه", "ذلك", "تلك", "كان", "بين", "عند", "قد", "لم", "لن", "بشكل", "نحو",
}


def _norm_ar_content_stem(tok: str) -> str:
    n = normalize_arabic_key(tok)
    if not n or n in _AR_FUNC_STOPWORDS:
        return ""
    for pref in ("وال", "بال", "كال", "فال", "لل", "ال"):
        if n.startswith(pref) and len(n) - len(pref) >= 3:
            return n[len(pref):]
    if len(n) >= 4 and n[0] in ("و", "ل", "ب", "ك", "ف"):
        return n[1:]
    return n


def _has_repeated_arabic_words(text: str, window: int = 5) -> bool:
    tokens = re.findall(r"[\u0600-\u06FF]+", text or "")
    stems = [_norm_ar_content_stem(t) for t in tokens]
    stems = [s for s in stems if len(s) >= 3]
    for i in range(len(stems)):
        for j in range(i + 1, min(len(stems), i + 1 + window)):
            if stems[i] == stems[j]:
                return True
    return False


def _has_balanced_parens_and_quotes(text: str) -> bool:
    s = text or ""
    if s.count("(") != s.count(")"):
        return False
    if s.count("[") != s.count("]"):
        return False
    if s.count('"') % 2 != 0:
        return False
    # Ensure closing paren doesn't precede opening
    depth = 0
    for ch in s:
        if ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
            if depth < 0:
                return False
    return depth == 0


_SAFE_AR_ACRONYMS = {
    "US", "UK", "TV", "PDF", "TXT", "OCR", "AI", "DNA", "HIV", "AIDS",
    "API", "OK", "AWL", "IQ", "IT", "PC", "CD", "DVD", "CEFR",
}


def has_embedded_latin_word_in_arabic(text: str) -> bool:
    for tok in re.findall(r"[A-Za-z]{2,}", text or ""):
        if tok.upper() not in _SAFE_AR_ACRONYMS:
            return True
    return False


_BARE_GRAMMAR_AR_LABELS = frozenset({
    "لازم", "متعد", "متعدٍ", "متعدٍّ", "فعل لازم", "فعل متعد", "فعل متعدٍ", "فعل متعدٍّ",
    "مبني للمجهول", "مبني للمعلوم", "مفرد", "جمع", "مثنى", "مذكر", "مؤنث",
    "صفة", "ظرف", "اسم", "فعل", "ضمير", "حرف جر", "أداة", "قابل للعد", "غير قابل للعد", "غير معدود",
})


def is_bare_grammar_label_ar(ar_text: str) -> bool:
    raw = re.sub(r"[\u064B-\u065F\u0670\u0640]", "", (ar_text or "").strip())
    raw = raw.strip("()[].,;:!?؛ ")
    return raw in _BARE_GRAMMAR_AR_LABELS


def is_clean_arabic_gloss(ar_text: str, max_words: int = 6) -> bool:
    """
    Part A1: Rejects MT definition-style garbage, repeated Arabic words, paren/heading leaks,
    bare grammar labels ('لازم', 'متعدٍّ'), unbalanced brackets, ellipsis truncation, and stray Latin.
    """
    t = (ar_text or "").strip()
    if not t or not has_arabic(t) or has_ellipsis_truncation(t):
        return False
    if is_bare_grammar_label_ar(t):
        return False
    if t.startswith("(") or t.startswith("["):
        return False
    low = t.strip()
    if any(bad in low for bad in ("(العنوان)", "العنوان", "التوجّه", "(heading)", "heading")):
        return False
    if not _has_balanced_parens_and_quotes(t):
        return False
    latin_chars = sum(1 for c in t if ("a" <= c.lower() <= "z"))
    if latin_chars > 0:
        return False
    # Check each semicolon/comma-separated equivalent individually
    parts = [p.strip() for p in re.split(r"[؛;]", t) if p.strip()]
    if not parts:
        return False
    for p in parts:
        if is_bare_grammar_label_ar(p):
            return False
        words = [w for w in p.split() if w.strip()]
        if len(words) == 0 or len(words) > max_words:
            return False
        if _has_repeated_arabic_words(p, window=5):
            return False
    if _has_repeated_arabic_words(t, window=5):
        return False
    return True


def is_clean_arabic_explanation(exp_ar: str, max_words: int = 25) -> bool:
    """Part A1: Validates `expAr` (Arabic explanation of an English definition)."""
    t = (exp_ar or "").strip()
    if not t or not has_arabic(t) or has_ellipsis_truncation(t):
        return False
    if t.startswith("(") or "(العنوان)" in t or "(heading)" in t.lower():
        return False
    if not _has_balanced_parens_and_quotes(t):
        return False
    if has_embedded_latin_word_in_arabic(t):
        return False
    latin_chars = sum(1 for c in t if ("a" <= c.lower() <= "z"))
    ar_chars = sum(1 for c in t if "\u0600" <= c <= "\u06FF")
    if latin_chars > max(2, int(ar_chars * 0.25)):
        return False
    if len(t.split()) > max_words:
        return False
    if _has_repeated_arabic_words(t, window=5):
        return False
    return True


def is_clean_arabic_example(ex_ar: str) -> bool:
    t = (ex_ar or "").strip()
    if not t or not has_arabic(t) or has_ellipsis_truncation(t):
        return False
    if has_embedded_latin_word_in_arabic(t):
        return False
    if not _has_balanced_parens_and_quotes(t):
        return False
    if _has_repeated_arabic_words(t, window=5):
        return False
    return True


def _rebalance_parens_and_quotes(text: str) -> str:
    s = (text or "").strip()
    if not s:
        return ""
    s = re.sub(r"\(\s*(?:العنوان|heading)\s*\)", "", s, flags=re.IGNORECASE).strip()
    # Remove unmatched closing parens or trailing unclosed parens
    out_chars = []
    depth = 0
    for ch in s:
        if ch == "(":
            depth += 1
            out_chars.append(ch)
        elif ch == ")":
            if depth > 0:
                depth -= 1
                out_chars.append(ch)
        else:
            out_chars.append(ch)
    s = "".join(out_chars)
    while depth > 0 and "(" in s:
        idx = s.rfind("(")
        s = (s[:idx] + s[idx + 1:]).strip()
        depth -= 1
    if s.count("[") != s.count("]"):
        s = s.replace("[", "").replace("]", "").strip()
    if s.count('"') % 2 != 0:
        s = s.replace('"', "").strip()
    return re.sub(r"\s+", " ", s).strip()


def _dedup_repeated_arabic_tokens_in_segment(seg: str, window: int = 5) -> str:
    tokens = seg.split()
    if len(tokens) <= 1:
        return seg
    kept_tokens = []
    recent_stems = []
    connectors = {"او", "أو", "و"}
    for tok in tokens:
        ar_parts = re.findall(r"[\u0600-\u06FF]+", tok)
        if not ar_parts:
            kept_tokens.append(tok)
            continue
        stem = _norm_ar_content_stem("".join(ar_parts))
        if len(stem) >= 3 and stem in recent_stems[-window:]:
            # Drop dangling connector "أو" / "و" immediately preceding this duplicate
            while kept_tokens and normalize_arabic_key(kept_tokens[-1]) in connectors:
                kept_tokens.pop()
            continue
        kept_tokens.append(tok)
        if len(stem) >= 3:
            recent_stems.append(stem)
    while kept_tokens and normalize_arabic_key(kept_tokens[0]) in connectors:
        kept_tokens.pop(0)
    while kept_tokens and normalize_arabic_key(kept_tokens[-1]) in connectors:
        kept_tokens.pop()
    return " ".join(kept_tokens).strip()


def repair_arabic_gloss(raw_ar: str, max_items: int = 6) -> tuple:
    """
    Repairs noisy or repeated-word Arabic glosses rather than discarding valid English senses.
    Returns (cleaned_gloss, was_repaired).
    """
    raw = (raw_ar or "").strip()
    if not raw or not has_arabic(raw):
        return "", False
    clean_parts = []
    seen_norm = set()
    was_repaired = False
    for seg in re.split(r"[؛;]", raw):
        s = _rebalance_parens_and_quotes(seg)
        if not s:
            continue
        if _has_repeated_arabic_words(s, window=5):
            deduped = _dedup_repeated_arabic_tokens_in_segment(s, window=5)
            if deduped != s:
                s = deduped
                was_repaired = True
        if s != seg.strip():
            was_repaired = True
        if not is_clean_arabic_gloss(s, max_words=6):
            continue
        nk = normalize_arabic_key(s)
        if nk and nk not in seen_norm:
            seen_norm.add(nk)
            clean_parts.append(s)
            if len(clean_parts) >= max_items:
                break
    joined = "؛ ".join(clean_parts)
    if joined and _has_repeated_arabic_words(joined, window=5):
        # Cross-segment repeat check: drop later segments that repeat an earlier stem
        filtered_segs = []
        seen_stems = set()
        for part in clean_parts:
            stems = {_norm_ar_content_stem(t) for t in re.findall(r"[\u0600-\u06FF]+", part)}
            stems = {st for st in stems if len(st) >= 3}
            if stems and (stems & seen_stems):
                was_repaired = True
                continue
            seen_stems |= stems
            filtered_segs.append(part)
        joined = "؛ ".join(filtered_segs)
    if joined and not is_clean_arabic_gloss(joined, max_words=6):
        return "", was_repaired
    return joined, was_repaired


def repair_arabic_explanation(raw_exp: str, max_words: int = 25) -> tuple:
    raw = (raw_exp or "").strip()
    if not raw or not has_arabic(raw):
        return "", False
    s = _rebalance_parens_and_quotes(raw)
    was_repaired = (s != raw)
    if _has_repeated_arabic_words(s, window=5):
        s2 = _dedup_repeated_arabic_tokens_in_segment(s, window=5)
        if s2 != s:
            s = s2
            was_repaired = True
    if not is_clean_arabic_explanation(s, max_words=max_words):
        return "", was_repaired
    return s, was_repaired


def filter_clean_arabic_gloss_parts(raw_ar: str, max_items: int = 6) -> str:
    """Filters and repairs semicolon separated Arabic gloss parts."""
    repaired, _ = repair_arabic_gloss(raw_ar, max_items=max_items)
    return repaired



def clean_ipa_phonemic(raw_ipa: str) -> str:
    """Part A12: Cleans narrow phonetic brackets `[...]` and aspiration `ʰ`, outputting `/.../`."""
    s = (raw_ipa or "").strip()
    if not s:
        return ""
    s = s.replace("ʰ", "")
    # Convert [foo] -> /foo/ and strip remaining stray square brackets
    if s.startswith("[") and s.endswith("]") and len(s) > 2:
        s = "/" + s[1:-1].strip() + "/"
    s = s.replace("[", "").replace("]", "").strip()
    if not s:
        return ""
    if not s.startswith("/"):
        s = "/" + s
    if not s.endswith("/"):
        s = s + "/"
    return re.sub(r"/+", "/", s)


def is_template_example(text: str) -> bool:
    """Part A5/A11: Detects generic auto-generated template sentences, truncated ellipses, and 1-2 word contextless fragments."""
    s = re.sub(r"\s+", " ", (text or "").strip())
    if not s or has_ellipsis_truncation(s):
        return True
    words = [w for w in s.split() if w.strip()]
    if not has_arabic(s) and len(words) < 3:
        return True
    low = s.lower()
    if re.match(r"^i [a-z'-]+ every day\.?$", low):
        return True
    if re.match(r"^(?:he|she) [a-z'-]+ every day\.?$", low):
        return True
    if re.match(r"^they [a-z'-]+ every day\.?$", low):
        return True
    if "أقوم بذلك" in s or "يفعل ذلك كل يوم" in s:
        return True
    return False


def _word_surface_forms(headword: str) -> set:
    h = (headword or "").strip().lower()
    forms = {h}
    if not h:
        return forms
    # Include irregulars
    for inf, base in IRREGULAR_INFLECTED_TO_BASE.items():
        if base == h:
            forms.add(inf)
    if " " not in h and "-" not in h:
        forms.add(h + "s")
        forms.add(h + "es")
        forms.add(h + "ed")
        forms.add(h + "d")
        forms.add(h + "ing")
        if h.endswith("e") and len(h) >= 3:
            forms.add(h[:-1] + "ing")
            forms.add(h[:-1] + "ed")
        if h.endswith("y") and len(h) >= 3:
            forms.add(h[:-1] + "ies")
            forms.add(h[:-1] + "ied")
        if len(h) >= 3 and h[-1] in "bdfglmnprst":
            forms.add(h + h[-1] + "ing")
            forms.add(h + h[-1] + "ed")
    return forms


def example_matches_word(example_en: str, headword: str, extra_forms: set = None) -> bool:
    if not example_en or is_template_example(example_en):
        return False
    words = example_en.split()
    if len(words) < 3 or len(words) > 26:
        return False
    toks = set(re.findall(r"[a-z'-]+", example_en.lower()))
    target_forms = _word_surface_forms(headword)
    if extra_forms:
        target_forms |= {f.lower() for f in extra_forms if f}
    if any(tf in toks for tf in target_forms):
        return True
    # Handle hyphenated / spaced compound match
    h_low = (headword or "").strip().lower()
    if ("-" in h_low or " " in h_low) and re.sub(r"[- ]+", " ", h_low) in re.sub(r"[- ]+", " ", example_en.lower()):
        return True
    return False


_PHRASAL_PARTICLES_SENSITIVE = {
    "away", "off", "out", "over", "into", "down", "back", "up", "through", "across",
}


def _norm_ar_affix_stem(tok: str) -> str:
    nk = normalize_arabic_key(tok)
    if not nk or nk in AR_STOPWORDS:
        return ""
    for pref in ("وال", "بال", "كال", "فال", "ولل", "وست", "وسي", "وسن", "لي", "لن", "لت", "وي", "ون", "وت", "في", "فن", "فت", "فس", "ست", "سي", "سن", "سا", "ال", "و", "ف", "ب", "ل", "ك", "س", "ي", "ت", "ن"):
        if nk.startswith(pref) and len(nk) - len(pref) >= 3:
            nk = nk[len(pref):]
            break
    for suf in ("تما", "تم", "تن", "ون", "ين", "ات", "ان", "وا", "هم", "هن", "كم", "نا", "ها", "ت", "ه", "ة", "ي"):
        min_rem = 2 if len(suf) >= 2 else 3
        if nk.endswith(suf) and len(nk) - len(suf) >= min_rem:
            nk = nk[:-len(suf)]
            break
    return nk


def _extract_ar_stems(text: str) -> set:
    stems = set()
    for m in ARABIC_TOKEN_RE.findall(text or ""):
        nk = normalize_arabic_key(m)
        if nk and nk not in AR_STOPWORDS and len(nk) == 3 and nk[0] in ("ي", "ت", "ن"):
            stems.add(nk[1:])
        st = _norm_ar_affix_stem(m)
        if len(st) >= 2:
            stems.add(st)
            # Also extract root-like consonantal skeleton without weak/long vowels for verbs (e.g. ركض / جري / اكل / يدير)
            cons = re.sub(r"[اوي]", "", st)
            if len(cons) >= 2:
                stems.add(cons)
    return stems


def _looks_noun_context(example_en: str, head_low: str) -> bool:
    pat = re.compile(rf"\b(?:a|an|the|his|her|my|our|your|their|this|that|good|quick|long|short|morning|daily)\s+{re.escape(head_low)}s?\b", re.IGNORECASE)
    return bool(pat.search(example_en))


def _looks_verb_only_morphology(example_en: str, headword: str) -> bool:
    h_low = (headword or "").strip().lower()
    ex_toks = re.findall(r"[a-z'-]+", (example_en or "").lower())
    for idx, t in enumerate(ex_toks):
        if t == h_low + "s" and idx > 0 and ex_toks[idx - 1] in {"he", "she", "it", "who", "that", "which"}:
            return True
        if t == IRREGULAR_INFLECTED_TO_BASE.get(h_low) or (t in IRREGULAR_INFLECTED_TO_BASE and IRREGULAR_INFLECTED_TO_BASE[t] == h_low and t != h_low and t != h_low + "s"):
            return True
        if t.endswith(("ed", "ing")) and t in _word_surface_forms(h_low) and idx > 0 and ex_toks[idx - 1] in {"is", "are", "was", "were", "will", "can", "could", "to", "did", "didn't"}:
            return True
    return False


def strict_example_matches_sense(
    example_en: str,
    example_ar: str,
    headword: str,
    part_of_speech: str,
    eng_def: str,
    ar_gloss: str = "",
    synonyms: list = None,
    extra_forms: set = None,
) -> bool:
    """
    Deterministic 3-check verifier for external / Tatoeba examples:
      (a) >= 1 shared content stem between example and sense definition/synonyms (excluding headword & stopwords)
      (b) Headword occurs in a morphological form valid for `part_of_speech` (and not as an unrelated phrasal verb)
      (c) When bilingual translation `example_ar` & verified Arabic `ar_gloss` are present, normalized Arabic stem overlap >= 1
    Returns False if uncertain or any check fails — never guesses.
    """
    if not example_en or not example_matches_word(example_en, headword, extra_forms=extra_forms):
        return False
    h_low = (headword or "").strip().lower()
    npos = normalize_pos_tag(part_of_speech)
    def_l = (eng_def or "").lower()
    ex_l = example_en.lower()

    # Guard against phrasal-verb mismatch (e.g. "Run away." attached to non-"away" sense of "run")
    for pm in re.finditer(rf"\b{re.escape(h_low)}(?:s|ed|ing)?\s+([a-z]+)\b", ex_l):
        part = pm.group(1)
        if part in _PHRASAL_PARTICLES_SENSITIVE and part not in def_l:
            return False

    # Check (a): content-word overlap excluding headword surface forms
    excluded = _word_surface_forms(h_low)
    def_source = eng_def or ""
    if synonyms:
        def_source += " " + " ".join(synonyms)
    def_toks = LocalRoundTripTranslator._content_tokens(def_source) - excluded
    ex_toks = LocalRoundTripTranslator._content_tokens(example_en) - excluded
    if not def_toks or not ex_toks:
        return False
    ov_a = len(def_toks & ex_toks)
    if ov_a == 0:
        for dt in def_toks:
            if len(dt) < 4:
                continue
            if any(len(et) >= 4 and (dt.startswith(et) or et.startswith(dt)) for et in ex_toks):
                ov_a = 1
                break
    if ov_a == 0:
        return False

    # Check (b): POS-appropriate morphology
    if npos == "noun" and _looks_verb_only_morphology(example_en, h_low):
        return False
    if npos == "verb" and _looks_noun_context(example_en, h_low):
        return False

    # Check (c): bilingual translation alignment against sense's verified Arabic equivalents
    if (example_ar or "").strip() and (ar_gloss or "").strip():
        gloss_stems = _extract_ar_stems(ar_gloss)
        ex_ar_stems = _extract_ar_stems(example_ar)
        if gloss_stems and ex_ar_stems:
            if not (gloss_stems & ex_ar_stems):
                return False

    return True


def example_matches_sense_tokens(example_en: str, eng_def: str, headword: str, example_ar: str = "", ar_gloss: str = "", part_of_speech: str = "verb", synonyms: list = None) -> bool:
    """Strict external example verifier enforcing all 3 checks (overlap, POS morphology, target translation alignment)."""
    return strict_example_matches_sense(
        example_en=example_en,
        example_ar=example_ar,
        headword=headword,
        part_of_speech=part_of_speech,
        eng_def=eng_def,
        ar_gloss=ar_gloss,
        synonyms=synonyms,
    )


def _has_mid_sentence_proper_name(sentence: str) -> bool:
    toks = re.findall(r"[A-Za-z][A-Za-z'-]*", sentence or "")
    if len(toks) <= 1:
        return False
    for t in toks[1:]:
        if t[0].isupper() and t.lower() not in {"i", "english", "arabic", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday", "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december"}:
            return True
    return False


def clean_synonym_antonym_list(raw_list: list, headword: str, extra_exclude: set = None, max_items: int = 12) -> list:
    """
    Part A7: Cleans synonyms & antonyms:
    - Single word or clean short term (max 2 words, never verb+particle phrasals for single-word headword)
    - Rejects non-ASCII, brackets, quotes, digits
    - Excludes headword & all inflected forms (e.g. eat/eats/ate/eaten/eating)
    - Case-insensitive deduplication
    """
    h_low = (headword or "").strip().lower()
    excluded = _word_surface_forms(h_low)
    if h_low in IRREGULAR_INFLECTED_TO_BASE:
        excluded |= _word_surface_forms(IRREGULAR_INFLECTED_TO_BASE[h_low])
    if extra_exclude:
        excluded |= {x.strip().lower() for x in extra_exclude if x}

    out = []
    seen_low = set()
    for item in raw_list or []:
        cand = re.sub(r"\s+", " ", (item or "").strip()).strip(" .,;:!?\"'()[]")
        if not cand or len(cand) < 2 or len(cand) > 32:
            continue
        if not re.match(r"^[a-zA-Z][a-zA-Z' -]*$", cand):
            continue
        parts = cand.lower().split()
        if len(parts) > 2:
            continue
        if " " not in h_low and len(parts) == 2 and parts[-1] in PARTICLE_WORDS:
            continue
        cl = cand.lower()
        if cl in excluded or cl in seen_low:
            continue
        seen_low.add(cl)
        out.append(cand.lower() if cand.islower() else cand)
        if len(out) >= max_items:
            break
    return out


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
        or low.startswith("alternative spelling of ")
        or low.startswith("alternative form of ")
        or low.startswith("misspelling of ")
        or low.startswith("eye dialect spelling of ")
        or low.startswith("deliberate misspelling of ")
        or low in ("(heading)", "(heading).", "heading", "heading.")
    ):
        return True
    return False


def is_rare_or_archaic_sense(sense_dict: dict) -> bool:
    tags = {str(t).lower() for t in (sense_dict.get("_tags") or sense_dict.get("tags") or [])}
    if sense_dict.get("rareOrArchaic"):
        return True
    if tags & RARE_OR_ARCHAIC_SENSE_TAGS:
        return True
    eng = (sense_dict.get("def") or "").lower()
    return any(k in eng for k in ("(archaic)", "(obsolete)", "(dated)", "(rare)"))


def is_vulgar_or_offensive_sense(sense_dict: dict) -> bool:
    tags = {str(t).lower() for t in (sense_dict.get("_tags") or sense_dict.get("tags") or [])}
    if tags & VULGAR_OFFENSIVE_TAGS:
        return True
    eng = (sense_dict.get("def") or "").lower()
    return any(k in eng for k in ("cunnilingus", "fellatio", "oral sex", "sexual act", "vulgar", "profane", "derogatory"))


def is_specialized_domain_sense(sense_dict: dict) -> bool:
    tags = {str(t).lower() for t in (sense_dict.get("_tags") or sense_dict.get("tags") or [])}
    if tags & SPECIALIZED_DOMAIN_TAGS:
        return True
    eng = (sense_dict.get("def") or "").lower()
    return any(clue in eng for clue in SPECIALIZED_DOMAIN_DEF_CLUES)


def sense_everyday_priority(sense_dict: dict, has_verb_pos: bool) -> tuple:
    pos = normalize_pos_tag(sense_dict.get("pos") or "")
    ar = (sense_dict.get("ar") or "").strip()
    eng = (sense_dict.get("def") or "").lower()
    is_vulgar = 1 if is_vulgar_or_offensive_sense(sense_dict) else 0
    is_rare_arch = 1 if is_rare_or_archaic_sense(sense_dict) else 0
    is_specialized = 1 if is_specialized_domain_sense(sense_dict) else 0
    is_unverified = 1 if sense_dict.get("verified") is False else 0
    pos_prio = 0 if (has_verb_pos and pos == "verb") else (1 if pos == "noun" else (2 if pos == "adjective" else 3))
    has_ar_bonus = 0 if ar else 1
    has_ex_bonus = 0 if (sense_dict.get("examples")) else 1
    src_idx = int(sense_dict.get("_src_idx", 999))
    return (is_vulgar, is_rare_arch, is_unverified, pos_prio, is_specialized, has_ar_bonus, src_idx, has_ex_bonus, len(eng))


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
        "ar": "يَأْكُلُ بِشَرَاهَةٍ؛ يَتَنَاوَلُ الطَّعَامَ بِإِفْرَاطٍ",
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
        "exAr": "يَتَعَذَّرُ عَلَيْكَ إِنْفَاقُ كُلِّ مَالِكَ وَالِادِّخَارُ لِلتَّقَاعُدِ؛ فَلَا يَجْتَمِعُ الضِّدَّانِ مَعاً.",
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
        "defAr": "إفشاء سر عن دون قصد أو سهواً",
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
        "ar": "يَتَوَقَّفُ عَنِ الْعَمَلِ لِهَذَا الْيَوْمِ؛ يَكْتَفِي بِمَا أَنْجَزَ",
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
    "in the long run": {
        "def": "Over a long period of time; ultimately, rather than immediately.",
        "defAr": "عَلَى الْمَدَى الطَّوِيلِ أَوْ فِي النَّتِيجَةِ النِّهَائِيَّةِ بَعْدَ مُرُورِ وَقْتٍ كَافٍ.",
        "ar": "عَلَى الْمَدَى الطَّوِيلِ؛ فِي نِهَايَةِ الْمَطَافِ",
        "ex": "Investing in education pays off in the long run.",
        "exAr": "يُؤْتِي الِاسْتِثْمَارُ فِي التَّعْلِيمِ ثِمَارَهُ عَلَى الْمَدَى الطَّوِيلِ.",
        "cat": "IDIOM",
    },
    "in the short run": {
        "def": "Over a brief or immediate period of time rather than the distant future.",
        "defAr": "خِلَالَ فَتْرَةٍ زَمَنِيَّةٍ قَصِيرَةٍ أَوْ عَلَى الْمَدَى الْقَرِيبِ فَقَطْ.",
        "ar": "عَلَى الْمَدَى الْقَصِيرِ",
        "ex": "The plan looks costly in the short run.",
        "exAr": "تَبْدُو الْخُطَّةُ مُكْلِفَةً عَلَى الْمَدَى الْقَصِيرِ.",
        "cat": "IDIOM",
    },
    "on the run": {
        "def": "Fleeing from capture by the authorities, or continuously busy and moving.",
        "defAr": "فِي حَالَةِ هُرُوبٍ وَتَخَفٍّ عَنِ الْمُلَاحَقَةِ، أَوْ فِي انْشِغَالٍ وَحَرَكَةٍ مُسْتَمِرَّةٍ.",
        "ar": "فِي حَالَةِ فِرَارٍ؛ هَارِبٌ",
        "ex": "The suspect was on the run for weeks.",
        "exAr": "كَانَ الْمُشْتَبَهُ بِهِ هَارِباً لِأَسَابِيعَ.",
        "cat": "IDIOM",
    },
}

try:
    from curated_idioms_phrasals_data import (
        CURATED_IDIOMS_1500,
        CURATED_PHRASAL_VERBS_800,
        TOP_100_PHRASAL_VERBS,
    )
except ImportError:
    CURATED_IDIOMS_1500 = {}
    CURATED_PHRASAL_VERBS_800 = {}
    TOP_100_PHRASAL_VERBS = {}

ALL_CURATED_IDIOMS_MAP = {}
for _ck, _cv in CURATED_IDIOMS_1500.items():
    ALL_CURATED_IDIOMS_MAP[_ck] = _cv
for _ck, _cv in CURATED_PHRASAL_VERBS_800.items():
    ALL_CURATED_IDIOMS_MAP[_ck] = _cv
for _ck, _cv in CURATED_CORE_IDIOMS.items():
    ALL_CURATED_IDIOMS_MAP[_ck] = _cv
CURATED_ALL_IDIOM_KEYS = frozenset(ALL_CURATED_IDIOMS_MAP.keys())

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
    if not p or p in CURATED_ALL_IDIOM_KEYS:
        return False
    if p.startswith(USEFUL_SENTENCE_PREFIXES):
        return True
    if "phrasebook" in (eng_def or "").lower() and len(p.split()) >= 3:
        return True
    return False


_PROVERB_PREFIXES_OR_SUBSTRINGS = (
    "a journey of a thousand miles", "a stitch in time", "actions speak louder",
    "better late than never", "don't count your chickens", "every cloud has",
    "where there's a will", "where there is a will", "you can't judge",
    "when in rome", "the early bird", "too many cooks", "a bird in the hand",
    "all that glitters", "absence makes the heart", "beauty is in the eye",
    "barking dogs", "beggars can't be", "curiosity killed", "easy come",
    "fortune favors", "fortune favours", "haste makes waste", "honesty is the best",
    "laughter is the best", "look before you leap", "necessity is the mother",
    "no pain no gain", "no pain, no gain", "practice makes perfect",
    "rome wasn't built", "slow and steady", "strike while the iron",
    "the grass is always", "the pen is mightier", "two heads are better",
    "what goes around", "a rolling stone", "blood is thicker than water",
    "do unto others", "good fences make", "hope springs eternal",
    "if it ain't broke", "it takes two to tango", "knowledge is power",
    "money doesn't grow", "never put off", "out of sight, out of mind",
    "people who live in glass houses", "silence is golden", "time heals all wounds",
    "time is money", "you reap what you sow", "a leopard cannot change",
    "appetite comes with eating", "big fish eat little fish",
    "a fool and his money", "when the cat's away", "when the cat is away",
    "you can lead a horse to water", "birds of a feather", "don't bite the hand",
    "don't put all your eggs", "don't throw the baby out", "even a broken clock",
    "give a man a fish", "great minds think alike", "he who laughs last",
    "if you can't stand the heat", "if you lie down with dogs", "it's no use crying",
    "make hay while the sun", "never judge a book", "nothing ventured",
    "one good turn deserves", "one man's trash", "penny wise", "still waters run deep",
    "the squeaky wheel", "there's no smoke without fire", "you can't have your cake",
    "you can't make an omelet", "you can't make an omelette", "you scratch my back",
)


def is_proverb_phrase(phrase: str, eng_def: str = "", tags: set = None, pos: str = "") -> bool:
    p = re.sub(r"\s+", " ", (phrase or "").strip().lower()).strip(" .!")
    if not p:
        return False
    tset = {str(t).lower() for t in (tags or ())}
    if pos == "proverb" or "proverb" in tset:
        return True
    d = (eng_def or "").lower()
    if any(m in d for m in ("proverb", "saying that", "adage", "maxim", "aphorism")):
        return True
    if any(pat in p for pat in _PROVERB_PREFIXES_OR_SUBSTRINGS):
        return True
    return False


def is_noise_or_mnemonic_idiom(phrase: str, eng_def: str = "", tags: set = None, pos: str = "") -> bool:
    """
    Filters out mnemonics ('all cows eat grass'), memes ('Leopards Eating People's Faces Party'),
    song/band/album/film titles, proper nouns, and sentence fragments that are not true idioms.
    Preserves real proverbs (including >12-word proverbs) so they are classified as PROVERB.
    """
    p = re.sub(r"\s+", " ", (phrase or "").strip().lower())
    if not p or p in CURATED_ALL_IDIOM_KEYS:
        return False
    if p in NOISE_MNEMONIC_PHRASES:
        return True
    if is_proverb_phrase(p, eng_def=eng_def, tags=tags, pos=pos):
        return False
    d = (eng_def or "").lower()
    tset = {str(t).lower() for t in (tags or ())}
    if pos in PROPER_NOUN_POS or ("proper noun" in tset and p not in CURATED_ALL_IDIOM_KEYS):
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
    if p in {"rin in", "rin on", "rin out", "rin away"}:
        return True
    if ("scots" in tset or "(scots)" in d or "dialectal" in d) and "idiom" not in tset and "idiomatic" not in tset:
        return True
    if len(p.split()) > 16 and not (pos == "proverb" or ("proverb" in tset) or ("idiom" in tset) or ("idiomatic" in tset)):
        return True
    return False


_RELATED_TERM_DEF_MARKERS = (
    "species of", "subspecies of", "genus of", "family of", "order of", "taxon",
    "retrovirus", "virus that", "immunodeficiency", "search engine", "crowdsourc",
    "disease", "syndrome", "disorder", "medical condition", "chemical compound",
    "branch of", "field of", "system of", "organization", "fundamental rights",
    "archaic human", "early modern human", "fossil", "hominin", "primate",
    "used other than figuratively or idiomatically", "scientific name",
    "biological", "anatomical", "legal term", "computing", "human being",
)


def classify_multiword_term_vs_idiom(
    phrase: str,
    pos: str = "",
    tags: set = None,
    eng_def: str = "",
) -> str:
    """
    Separates multi-word noun phrases / medical / scientific / taxonomy / encyclopedic terms
    ("human immunodeficiency virus", "human flesh search engine", "European early modern human")
    from genuine idioms, proverbs, and phrasal verbs.
    Returns "idiom" or "related_term".
    """
    p = re.sub(r"\s+", " ", (phrase or "").strip().lower())
    if not p:
        return "idiom"
    if p in {
        "human immunodeficiency virus",
        "human flesh search engine",
        "european early modern human",
        "human rights",
        "human resources",
    }:
        return "related_term"
    if p in CURATED_ALL_IDIOM_KEYS:
        return "idiom"
    tset = {str(t).lower() for t in (tags or ())}
    if pos in ("idiom", "proverb"):
        return "idiom"
    if tset & {"idiomatic", "idiom", "proverb"}:
        return "idiom"
    d = (eng_def or "").lower()
    if any(m in d for m in _RELATED_TERM_DEF_MARKERS):
        return "related_term"
    if pos in ("noun", "adjective", "proper noun") and "figurative" not in tset:
        # Multi-word noun/adjective phrase lacking idiomatic/figurative tag is a term/collocation
        return "related_term"
    if pos in ("phrase", "noun phrase") and not (tset & {"idiomatic", "idiom", "proverb", "figurative", "slang"}):
        if any(w in p for w in ("virus", "syndrome", "disease", "engine", "human", "rights", "resources", "being", "body", "nature", "race")):
            return "related_term"
    return "idiom"


CURATED_RELATED_TERMS = {
    "human": [
        {
            "term": "human immunodeficiency virus",
            "ar": "فَيْرُوسُ نَقْصِ الْمَنَاعَةِ الْبَشَرِيَّةِ",
            "def": "A retrovirus (HIV) that attacks the human immune system and can cause AIDS.",
            "defAr": "فَيْرُوسٌ قَهْقَرِيٌّ يُهَاجِمُ الْجِهَازَ الْمَنَاعِيَّ لِلْإِنْسَانِ وَقَدْ يُسَبِّبُ مَرَضَ الْإِيدْزِ.",
            "ex": "Early treatment helps control human immunodeficiency virus effectively.",
            "exAr": "يُسَاعِدُ الْعِلَاجُ الْمُبَكِّرُ عَلَى السَّيْطَرَةِ عَلَى فَيْرُوسِ نَقْصِ الْمَنَاعَةِ الْبَشَرِيَّةِ بِفَعَالِيَّةٍ.",
            "badge": "Term",
            "badgeAr": "مصطلح",
        },
        {
            "term": "human flesh search engine",
            "ar": "مُحَرِّكُ الْبَحْثِ الْبَشَرِيِّ؛ مُحَرِّكُ بَحْثٍ جَمَاعِيٌّ",
            "def": "A distributed internet phenomenon in which users collaboratively research and identify people or facts online.",
            "defAr": "ظَاهِرَةُ بَحْثٍ جَمَاعِيٍّ عَبْرَ الْإِنْتَرْنِت يَتَعَاوَنُ فِيهَا الْمُسْتَخْدِمُونَ لِجَمْعِ مَعْلُومَاتٍ حَوْلَ شَخْصٍ أَوْ حَدَثٍ.",
            "ex": "A human flesh search engine quickly identified the driver from the traffic video.",
            "exAr": "تَعَرَّفَ مُحَرِّكُ بَحْثٍ جَمَاعِيٌّ عَبْرَ الْإِنْتَرْنِت بِسُرْعَةٍ عَلَى السَّائِقِ مِنْ مَقْطَعِ الْمُرُورِ.",
            "badge": "Term",
            "badgeAr": "مصطلح",
        },
        {
            "term": "European early modern human",
            "ar": "الْإِنْسَانُ الْحَدِيثُ الْأُورُوبِّيُّ الْمُبَكِّرُ",
            "def": "The earliest anatomically modern human populations (Homo sapiens) known to have inhabited Europe during the Upper Paleolithic.",
            "defAr": "أَوَائِلُ السُّكَّانِ مِنَ الْبَشَرِ الْحَدِيثِينَ تَشْرِيحِيّاً الَّذِينَ عَاشُوا فِي أُورُوبَّا خِلَالَ الْعَصْرِ الْحَجَرِيِّ الْقَدِيمِ.",
            "ex": "Archaeologists found cave paintings created by European early modern humans.",
            "exAr": "عَثَرَ عُلَمَاءُ الْآثَارِ عَلَى رُسُومِ كُهُوفٍ أَبْدَعَهَا الْإِنْسَانُ الْحَدِيثُ الْأُورُوبِّيُّ الْمُبَكِّرُ.",
            "badge": "Term",
            "badgeAr": "مصطلح",
        },
        {
            "term": "human rights",
            "ar": "حُقُوقُ الْإِنْسَانِ",
            "def": "Fundamental moral and legal entitlements inherent to every person regardless of nationality, origin, or status.",
            "defAr": "الْحُقُوقُ الْأَسَاسِيَّةُ الْأَصِيلَةُ لِكُلِّ إِنْسَانٍ بِغَضِّ النَّظَرِ عَنْ جِنْسِيَّتِهِ أَوْ أَصْلِهِ.",
            "ex": "The charter affirms universal respect for human rights.",
            "exAr": "يُؤَكِّدُ الْمِيثَاقُ عَلَى الِاحْتِرَامِ الْعَالَمِيِّ لِحُقُوقِ الْإِنْسَانِ.",
            "badge": "Term",
            "badgeAr": "مصطلح",
        },
        {
            "term": "human resources",
            "ar": "الْمَوَارِدُ الْبَشَرِيَّةُ",
            "def": "The department of an organization responsible for hiring, training, and supporting employees.",
            "defAr": "الْقِسْمُ الْمَسْؤُولُ فِي الْمُؤَسَّسَةِ عَنِ التَّوْظِيفِ وَالتَّدْرِيبِ وَشُؤُونِ الْمُوَظَّفِينَ.",
            "ex": "Please send your application directly to human resources.",
            "exAr": "يُرْجَى إِرْسَالُ طَلَبِ التَّوْظِيفِ مُبَاشَرَةً إِلَى قِسْمِ الْمَوَارِدِ الْبَشَرِيَّةِ.",
            "badge": "Term",
            "badgeAr": "مصطلح",
        },
    ],
}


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


def _build_rich_verb_senses(lemma: str, defs_specs: list) -> list:
    out = []
    for spec in defs_specs:
        pos, ar, eng_def, exp_ar, ex = spec[:5]
        ex_ar = spec[5] if len(spec) > 5 else ""
        item = {"pos": pos, "ar": ar, "def": eng_def, "expAr": exp_ar, "verified": True}
        if ex:
            item["examples"] = [ex]
            if ex_ar:
                item["exAr"] = [ex_ar]
        out.append(item)
    return out


GOLDEN_18_VERB_SENSE_SPECS = {
    "run": {
        "phonetic": "/rʌn/", "ukIpa": "/rʌn/",
        "forms": [
            {"form": "runs", "label": "Third-person singular"},
            {"form": "ran", "label": "Past simple"},
            {"form": "run", "label": "Past participle"},
            {"form": "running", "label": "Present participle"},
        ],
        "synonyms": ["sprint", "dash", "jog", "manage", "operate", "flow"],
        "antonyms": ["walk", "halt", "stop"],
        "senses": _build_rich_verb_senses("run", [
            ("verb", "يَجْرِي؛ يَرْكُضُ", "To move swiftly on foot faster than a walk.", "التَّحَرُّكُ عَلَى الْقَدَمَيْنِ بِسُرْعَةٍ أَكْبَرَ مِنَ الْمَشْيِ.", "She likes to run in the park every morning.", "تُحِبُّ أَنْ تَجْرِيَ فِي الْحَدِيقَةِ كُلَّ صَبَاحٍ."),
            ("verb", "يُدِيرُ؛ يُشَغِّلُ", "To manage, operate, or be in charge of a business or organization.", "إِدَارَةُ مَشْرُوعٍ أَوْ مُؤَسَّسَةٍ وَتَسْيِيرُ أَعْمَالِهَا.", "He helps run a small family bakery.", "يُسَاعِدُ فِي إِدَارَةِ مَخْبَزٍ عَائِلِيٍّ صَغِيرٍ."),
            ("verb", "يَعْمَلُ؛ يَشْتَغِلُ", "To operate or function continuously, as a machine or engine.", "اشْتِغَالُ جِهَازٍ أَوْ مُحَرِّكٍ وَاسْتِمْرَارُ عَمَلِهِ.", "The refrigerator runs quietly through the night.", "تَعْمَلُ الثَّلَّاجَةُ بِهُدُوءٍ طَوَالَ اللَّيْلِ."),
            ("verb", "يَسِيلُ؛ يَتَدَفَّقُ", "To flow smoothly as a liquid or current.", "جَرَيَانُ السَّائِلِ أَوْ تَدَفُّقُ الْمَاءِ.", "Clear water runs down the mountain stream.", "يَتَدَفَّقُ الْمَاءُ الصَّافِي فِي الْجَدْوَلِ الْجَبَلِيِّ."),
            ("verb", "يَتَرَشَّحُ لِمَنْصِبٍ", "To compete as a candidate in an election.", "التَّرَشُّحُ فِي الِانْتِخَابَاتِ لِنَيْلِ مَنْصِبٍ عَامٍّ.", "She announced her decision to run for mayor.", "أَعْلَنَتْ قَرَارَهَا بِالتَّرَشُّحِ لِمَنْصِبِ الْعُمْدَةِ."),
            ("verb", "يَمْتَدُّ؛ يَسْتَمِرُّ", "To extend or continue across a distance or period of time.", "الِامْتِدَادُ عَبْرَ مَسَافَةٍ أَوِ الِاسْتِمْرَارُ لِفَتْرَةٍ زَمَنِيَّةٍ.", "The bus route runs along the coast.", "يَمْتَدُّ مَسَارُ الْحَافِلَةِ عَلَى طُولِ السَّاحِلِ."),
            ("verb", "يُنَفِّذُ بَرْنَامَجاً", "To execute a computer program or command.", "تَشْغِيلُ بَرْنَامَجٍ حَاسُوبِيٍّ أَوْ تَنْفِيذُهُ.", "Click the button to run the diagnostic scan.", "اِضْغَطِ الزِّرَّ لِتَشْغِيلِ الْفَحْصِ التَّشْخِيصِيِّ."),
            ("verb", "يُوصِلُ بِالسَّيَّارَةِ", "To drive or take someone briefly to a destination.", "إِيصَالُ شَخْصٍ بِالسَّيَّارَةِ إِلَى مَكَانٍ قَرِيبٍ.", "I can run you to the station before work.", "يُمْكِنُنِي إِيصَالُكَ إِلَى الْمَحَطَّةِ قَبْلَ الْعَمَلِ."),
            ("verb", "يَنْشُرُ؛ يَطْبَعُ", "To publish an article, advertisement, or story in a newspaper or broadcast.", "نَشْرُ مَقَالٍ أَوْ إِعْلَانٍ فِي صَحِيفَةٍ أَوْ وَسِيلَةِ إِعْلَامٍ.", "The paper decided to run the interview on Sunday.", "قَرَّرَتِ الصَّحِيفَةُ نَشْرَ الْمُقَابَلَةِ يَوْمَ الْأَحَدِ."),
            ("verb", "يُصْبِحُ؛ يَصِيرُ", "To pass into a specified state or condition, such as dry or short.", "التَّحَوُّلُ إِلَى حَالَةٍ مُعَيَّنَةٍ مِثْلَ النَّفَادِ أَوِ الْجَفَافِ.", "Supplies began to run low before winter ended.", "بَدَأَتِ الْإِمْدَادَاتُ تَنِفَدُ قَبْلَ نِهَايَةِ الشِّتَاءِ."),
            ("verb", "يَنْحَلُّ لَوْنُهُ", "For dye or ink, to spread or bleed when wet.", "سَيَلَانُ اللَّوْنِ أَوِ الْحِبْرِ عِنْدَ تَبَلُّلِهِ.", "Wash dark clothes separately so the colors do not run.", "اِغْسِلِ الْمَلَابِسَ الدَّاكِنَةَ مُنْفَصِلَةً حَتَّى لَا يَسِيلَ لَوْنُهَا."),
            ("verb", "يَخْطُرُ؛ يَسْرِي", "To pass quickly through one's mind or body.", "مُرُورُ فِكْرَةٍ أَوْ إِحْسَاسٍ بِسُرْعَةٍ.", "An exciting idea began to run through his mind.", "بَدَأَتْ فِكْرَةٌ مُثِيرَةٌ تَسْرِي فِي ذِهْنِهِ."),
            ("noun", "جَرْيٌ؛ رَكْضٌ", "An act or spell of moving swiftly on foot.", "جَوْلَةٌ أَوْ نَشَاطٌ لِلْجَرْيِ عَلَى الْقَدَمَيْنِ.", "We went for a quick run before breakfast.", "خَرَجْنَا فِي جَوْلَةِ رَكْضٍ سَرِيعَةٍ قَبْلَ الْفُطُورِ."),
            ("noun", "سِلْسِلَةٌ؛ فَتْرَةُ عَرْضٍ", "A continuous series of performances, events, or successes.", "سِلْسِلَةٌ مُتَوَاصِلَةٌ مِنَ الْعُرُوضِ أَوِ الْأَحْدَاثِ.", "The play had a successful run of six months.", "حَقَّقَتِ الْمَسْرَحِيَّةُ فَتْرَةَ عَرْضٍ نَاجِحَةً اسْتَمَرَّتْ سِتَّةَ أَشْهُرٍ."),
            ("noun", "رِحْلَةٌ؛ شَوْطٌ", "A regular journey, route, or distance covered.", "رِحْلَةٌ مُنْتَظِمَةٌ أَوْ مَسَارٌ مُحَدَّدٌ.", "The ferry makes four daily runs across the bay.", "تَقُومُ الْعَبَّارَةُ بِأَرْبَعِ رِحْلَاتٍ يَوْمِيَّةٍ عَبْرَ الْخَلِيجِ."),
            ("noun", "نُقْطَةٌ (فِي الْبَيْسْبُول)", "A unit of scoring in baseball or cricket.", "نُقْطَةٌ تُحْسَبُ فِي لُعْبَةِ الْبَيْسْبُول أَوِ الْكْرِيكِت.", "They scored two runs in the final inning.", "سَجَّلُوا نُقْطَتَيْنِ فِي الشَّوْطِ الْأَخِيرِ."),
            ("adjective", "مُذَابٌ؛ سَائِلٌ", "Melted or reduced to a liquid state, especially butter or fat.", "مُذَابٌ أَوْ مُسَالٌ بِالْحَرَارَةِ مِثْلَ الزُّبْدَةِ.", "Put some run butter on the vegetables.", "ضَعْ قَلِيلاً مِنَ الزُّبْدَةِ الْمُذَابَةِ عَلَى الْخُضْرَاوَاتِ."),
            ("adjective", "مُهَرَّبٌ؛ مَمْنُوعٌ", "Brought into a country illegally or smuggled without paying tax.", "مُهَرَّبٌ بِصُورَةٍ غَيْرِ قَانُونِيَّةٍ دُونَ رُسُومٍ.", "Customs inspectors confiscated crates of run brandy.", "صَادَرَ مُفَتِّشُو الْجَمَارِكِ صَنَادِيقَ مِنَ الْبْرَانْدِي الْمُهَرَّبِ."),
            ("adjective", "مَصْبُوبٌ فِي قَالَبٍ", "Cast or shaped by pouring molten material into a mould.", "مُشَكَّلٌ عَنْ طَرِيقِ صَبِّ الْمَعْدِنِ الْمُصْهَرِ فِي قَالَبٍ.", "Each freshly run bronze fitting was polished by hand.", "تَمَّ تَلْمِيعُ كُلِّ قِطْعَةٍ بْرُونْزِيَّةٍ مَصْبُوبَةٍ فِي قَالَبٍ يَدَوِيّاً."),
            ("adjective", "مُسْتَنْفَدٌ؛ نَافِدٌ", "Exhausted; depleted.", "مُسْتَنْفَدٌ تَمَاماً أَوْ نَافِدُ الطَّاقَةِ.", "Supply reserves seemed completely run by late winter.", "بَدَتِ احْتِيَاطِيَّاتُ التَّمْوِينِ مُسْتَنْفَدَةً تَمَاماً مَعَ نِهَايَةِ الشِّتَاءِ."),
        ]),
    },
    "play": {
        "phonetic": "/pleɪ/", "ukIpa": "/pleɪ/",
        "forms": [
            {"form": "plays", "label": "Third-person singular"},
            {"form": "played", "label": "Past simple"},
            {"form": "played", "label": "Past participle"},
            {"form": "playing", "label": "Present participle"},
        ],
        "synonyms": ["perform", "compete", "act", "sport", "amuse"],
        "antonyms": ["work", "labor", "rest"],
        "senses": _build_rich_verb_senses("play", [
            ("verb", "يَلْعَبُ", "To engage in games or activities for enjoyment and recreation.", "مُمَارَسَةُ لُعْبَةٍ أَوْ نَشَاطٍ بِقَصْدِ التَّسْلِيَةِ وَالْمَرَحِ.", "The children love to play in the garden.", "يُحِبُّ الْأَطْفَالُ اللَّعِبَ فِي الْحَدِيقَةِ."),
            ("verb", "يُشَارِكُ فِي مُبَارَاةٍ", "To take part in a sport or competitive match against an opponent.", "الْمُشَارَكَةُ فِي مُبَارَاةٍ رِيَاضِيَّةٍ أَوْ مُنَافَسَةٍ.", "Our team will play Madrid on Saturday.", "سَيَلْعَبُ فَرِيقُنَا ضِدَّ مَدْرِيدَ يَوْمَ السَّبْتِ."),
            ("verb", "يَعْزِفُ عَلَى آلَةٍ", "To perform music on an instrument.", "الْعَزْفُ عَلَى آلَةٍ مُوسِيقِيَّةٍ.", "He learned to play the oud as a child.", "تَعَلَّمَ الْعَزْفَ عَلَى الْعُودِ مُنْذُ صِغَرِهِ."),
            ("verb", "يُمَثِّلُ دَوْراً", "To act the role of a character in a play or film.", "أَدَاءُ دَوْرِ شَخْصِيَّةٍ فِي مَسْرَحِيَّةٍ أَوْ فِيلْمٍ.", "She will play the lead role in the drama.", "سَتُمَثِّلُ الدَّوْرَ الرَّئِيسِيَّ فِي الْمَسْرَحِيَّةِ."),
            ("verb", "يُشَغِّلُ مَقْطَعاً", "To start or reproduce recorded audio or video.", "تَشْغِيلُ تَسْجِيلٍ صَوْتِيٍّ أَوْ مَرْئِيٍّ.", "Press this icon to play the audio recording.", "اِضْغَطْ هَذِهِ الْأَيْقُونَةَ لِتَشْغِيلِ التَّسْجِيلِ الصَّوْتِيِّ."),
            ("verb", "يُؤَدِّي دَوْراً", "To have a specified part or influence in a situation.", "الْقِيَامُ بِدَوْرٍ مُؤَثِّرٍ فِي مَوْقِفٍ مَا.", "Diet plays a vital role in maintaining health.", "يُؤَدِّي النِّظَامُ الْغِذَائِيُّ دَوْراً حَيَوِيّاً فِي حِفْظِ الصِّحَّةِ."),
            ("verb", "يَتَصَرَّفُ بِطَرِيقَةٍ", "To behave in a strategic or cautious manner.", "التَّصَرُّفُ بِحَذَرٍ أَوْ حِكْمَةٍ فِي مَوْقِفٍ مَا.", "He decided to play it safe and wait.", "قَرَّرَ التَّصَرُّفَ بِحَذَرٍ وَالِانْتِظَارَ."),
            ("verb", "يُوَاجِهُ؛ يَلْعَبُ ضِدَّ", "To compete against a particular player or side.", "مُنَافَسَةُ خَصْمٍ فِي لُعْبَةٍ.", "Who did you play in the first round?", "مَنْ وَاجَهْتَ فِي الْجَوْلَةِ الْأُولَى؟"),
            ("verb", "يُضْحِكُ؛ يَمْزَحُ", "To act lightly or joke around without seriousness.", "الْمُدَاعَبَةُ أَوِ التَّصَرُّفُ بِخِفَّةٍ.", "Stop playing around and finish your homework.", "تَوَقَّفْ عَنِ اللَّهْوِ وَأَنْهِ وَاجِبَكَ الْمَدْرَسِيَّ."),
            ("verb", "يَسْتَغِلُّ؛ يَلْعَبُ عَلَى", "To take advantage of someone's feelings or weaknesses.", "اسْتِغْلَالُ مَشَاعِرِ الْآخَرِينَ أَوْ نِقَاطِ ضَعْفِهِمْ.", "The ad tries to play on people's fears.", "يُحَاوِلُ الْإِعْلَانُ اسْتِغْلَالَ مَخَاوِفِ النَّاسِ."),
            ("verb", "يَتَلَأْلَأُ؛ يَتَرَاقَصُ", "For light or shadows, to move lightly over a surface.", "تَحَرُّكُ الضَّوْءِ أَوِ الظِّلَالِ بِلُطْفٍ عَلَى سَطْحٍ.", "Sunlight played across the calm water.", "تَرَاقَصَتْ أَشِعَّةُ الشَّمْسِ فَوْقَ الْمَاءِ الْهَادِئِ."),
            ("verb", "يُرَاهِنُ؛ يَلْعَبُ الْوَرَقَ", "To put down a card or make a move in a board or card game.", "إِنْزَالُ وَرَقَةٍ أَوْ تَنْفِيذُ حَرَكَةٍ فِي لُعْبَةٍ.", "It is your turn to play the next card.", "حَانَ دَوْرُكَ لِلَعِبِ الْوَرَقَةِ التَّالِيَةِ."),
            ("noun", "مَسْرَحِيَّةٌ", "A dramatic work written to be performed on stage.", "عَمَلٌ دِرَامِيٌّ يُعْرَضُ عَلَى خَشَبَةِ الْمَسْرَحِ.", "We watched a classic play at the theater.", "شَاهَدْنَا مَسْرَحِيَّةً كِلَاسِيكِيَّةً فِي الْمَسْرَحِ."),
            ("noun", "لَعِبٌ؛ تَسْلِيَةٌ", "Activity engaged in for enjoyment rather than serious work.", "نَشَاطٌ تَرْفِيهِيٌّ لِلْمُتْعَةِ وَالتَّسْلِيَةِ.", "Young children learn a lot through creative play.", "يَتَعَلَّمُ الْأَطْفَالُ كَثِيراً مِنْ خِلَالِ اللَّعِبِ الْإِبْدَاعِيِّ."),
            ("noun", "فُسْحَةُ حَرَكَةٍ؛ مَجَالٌ", "The space or freedom for movement in a mechanical part or situation.", "مِقْدَارُ الْحَرَكَةِ الْمُتَاحَةِ فِي جُزْءٍ مِيكَانِيكِيٍّ.", "Check whether there is too much play in the steering wheel.", "تَحَقَّقْ مِمَّا إِذَا كَانَ هُنَاكَ ارْتِخَاءٌ زَائِدٌ فِي عَجَلَةِ الْقِيَادَةِ."),
        ]),
    },
}

_GOLDEN_EX_OVERRIDES = {
    "go": ("يَذْهَبُ", "To move or travel from one place to another.", "الِانْتِقَالُ مِنْ مَكَانٍ إِلَى آخَرَ.", [
        ("verb", "يَذْهَبُ؛ يَتَوَجَّهُ", "To move or travel from one place to another.", "الِانْتِقَالُ أَوِ السَّفَرُ مِنْ مَوْضِعٍ إِلَى آخَرَ.", "We go to work early every morning.", "نَذْهَبُ إِلَى الْعَمَلِ مُبَكِّراً كُلَّ صَبَاحٍ."),
        ("verb", "يَسِيرُ؛ يَجْرِي", "To proceed or turn out in a particular way.", "سَيْرُ الْأُمُورِ عَلَى نَحْوٍ مُعَيَّنٍ.", "How did your job interview go today?", "كَيْفَ سَارَتْ مُقَابَلَةُ الْعَمَلِ الْيَوْمَ؟"),
        ("verb", "يَعْمَلُ؛ يَشْتَغِلُ", "To function or be in working order.", "قُدْرَةُ الْجِهَازِ عَلَى الْعَمَلِ بِانْتِظَامٍ.", "The old clock still goes accurately.", "مَا زَالَتِ السَّاعَةُ الْقَدِيمَةُ تَعْمَلُ بِدِقَّةٍ."),
        ("verb", "يَصِيرُ؛ يُصْبِحُ", "To pass into a specified state, often undesirable.", "التَّحَوُّلُ إِلَى حَالَةٍ جَدِيدَةٍ.", "Milk will go sour if left outside the fridge.", "يَفْسُدُ الْحَلِيبُ إِذَا تُرِكَ خَارِجَ الثَّلَّاجَةِ."),
        ("verb", "يَنْتَمِي؛ يُوضَعُ", "To have its proper place or location.", "وُجُودُ الشَّيْءِ فِي مَكَانِهِ الْمُخَصَّصِ.", "Where do these clean plates go?", "أَيْنَ تُوضَعُ هَذِهِ الْأَطْبَاقُ النَّظِيفَةُ؟"),
        ("verb", "يَتَنَاسَبُ مَعَ", "To harmonize or match well with something.", "التَّنَاسُقُ وَالِانْسِجَامُ بَيْنَ شَيْئَيْنِ.", "That tie goes nicely with your blue shirt.", "تَتَنَاسَقُ رَبْطَةُ الْعُنُقِ تِلْكَ مَعَ قَمِيصِكَ الْأَزْرَقِ."),
        ("verb", "يَمْضِي؛ يَمُرُّ", "For time, to pass or elapse.", "انْقِضَاءُ الْوَقْتِ وَمُرُورُهُ.", "How fast the summer holidays go!", "مَا أَسْرَعَ انْقِضَاءَ عُطْلَةِ الصَّيْفِ!"),
        ("verb", "يُؤَدِّي إِلَى", "For a road or path, to lead toward a place.", "اتِّجَاهُ الطَّرِيقِ نَحْوَ مَقْصِدٍ مُعَيَّنٍ.", "Does this train go directly to Alexandria?", "هَلْ يَتَّجِهُ هَذَا الْقِطَارُ مُبَاشَرَةً إِلَى الْإِسْكَنْدَرِيَّةِ؟"),
        ("verb", "يَنْفَدُ؛ يَخْتَفِي", "To disappear, stop existing, or be used up.", "الزَّوَالُ أَوِ الِانْتِهَاءُ بِالْكَامِلِ.", "All the tickets are gone before noon.", "نَفَدَتْ جَمِيعُ التَّذَاكِرِ قَبْلَ الظُّهْرِ."),
        ("verb", "يَشْرَعُ فِي", "To intend or be about to perform an action.", "الِاسْتِعْدَادُ لِفِعْلِ أَمْرٍ مَا قَرِيباً.", "They are going to build a library here.", "سَيَبْنُونَ مَكْتَبَةً هُنَا."),
        ("verb", "يُبَاعُ بِثَمَنٍ", "To be sold for a stated price.", "الْبَيْعُ مُقَابِلَ سِعْرٍ مُحَدَّدٍ.", "Fresh figs go quickly at the market.", "يُبَاعُ التِّينُ الطَّازَجُ بِسُرْعَةٍ فِي السُّوقِ."),
        ("verb", "يَمْتَدُّ؛ يَصِلُ", "To reach or continue up to a point or amount.", "الْوُصُولُ إِلَى حَدٍّ أَوْ مِقْدَارٍ مُعَيَّنٍ.", "Her knowledge goes well beyond textbooks.", "تَتَجَاوَزُ مَعْرِفَتُهَا الْكُتُبَ الْمَدْرَسِيَّةَ بِكَثِيرٍ."),
        ("verb", "يَحْكِي؛ يَرْوِي", "To say or follow a traditional wording or tune.", "صِيَاغَةُ مَثَلٍ أَوْ لَحْنٍ مَعْرُوفٍ.", "How does the second verse go?", "كَيْفَ يُقَالُ الْبَيْتُ الثَّانِي؟"),
        ("noun", "مُحَاوَلَةٌ؛ دَوْرٌ", "An attempt or turn at doing something.", "فُرْصَةٌ أَوْ مُحَاوَلَةٌ لِلْقِيَامِ بِشَيْءٍ.", "Can I have a go at solving the puzzle?", "هَلْ يَسَعُنِي الْمُحَاوَلَةُ فِي حَلِّ اللُّغْزِ؟"),
        ("noun", "نَشَاطٌ؛ حَيَوِيَّةٌ", "Energy, enthusiasm, and drive.", "طَاقَةٌ وَحَمَاسٌ لِلْعَمَلِ.", "She is always full of go.", "هِيَ دَائِماً مَلِيئَةٌ بِالنَّشَاطِ وَالْحَيَوِيَّةِ."),
    ]),
    "take": ("يَأْخُذُ", "To reach for and hold something with one's hands.", "تَنَاوُلُ الشَّيْءِ وَالْإِمْسَاكُ بِهِ.", []),
    "get": ("يَحْصُلُ عَلَى", "To come to have or receive something.", "نَيْلُ الشَّيْءِ أَوِ الْحُصُولُ عَلَيْهِ.", []),
    "make": ("يَصْنَعُ", "To form or create something by putting parts together.", "صُنْعُ شَيْءٍ أَوْ تَكْوِينُهُ.", []),
    "set": ("يَضَعُ", "To put, lay, or stand something in a specified place.", "وَضْعُ الشَّيْءِ أَوْ تَرْتِيبُهُ فِي مَوْضِعٍ.", []),
    "put": ("يَضَعُ", "To move to or place in a particular position.", "نَقْلُ الشَّيْءِ إِلَى مَكَانٍ مُحَدَّدٍ.", []),
    "turn": ("يَدُورُ", "To move in a circular direction round an axis.", "الدَّوَرَانُ أَوْ تَغْيِيرُ الِاتِّجَاهِ.", []),
    "give": ("يُعْطِي", "To freely transfer the possession of something to someone.", "مَنْحُ شَيْءٍ أَوْ تَقْدِيمُهُ لِشَخْصٍ.", []),
    "come": ("يَأْتِي", "To move or travel toward the speaker or a specified place.", "الْحُضُورُ أَوِ الِاقْتِرَابُ نَحْوَ مَكَانٍ.", []),
    "look": ("يَنْظُرُ", "To direct one's gaze toward someone or something.", "تَوْجِيهُ الْبَصَرِ نَحْوَ شَيْءٍ.", []),
    "see": ("يَرَى", "To perceive with the eyes; discern visually.", "الْإِبْصَارُ وَإِدْرَاكُ الْمَرْئِيَّاتِ بِالْعَيْنِ.", []),
    "call": ("يُنَادِي؛ يَتَّصِلُ", "To cry out to attract attention, or contact by phone.", "النِّدَاءُ أَوِ الِاتِّصَالُ الْهَاتِفِيُّ.", []),
    "break": ("يَكْسِرُ", "To separate into pieces as a result of a blow or strain.", "تَفْكِيكُ الشَّيْءِ أَوْ تَحْطِيمُهُ إِلَى أَجْزَاءٍ.", []),
    "hold": ("يُمْسِكُ", "To grasp, carry, or support with one's arms or hands.", "الْإِمْسَاكُ بِالشَّيْءِ أَوْ حَمْلُهُ.", []),
    "bring": ("يُحْضِرُ", "To carry or escort someone or something to a place.", "جَلْبُ شَيْءٍ أَوْ إِحْضَارُ شَخْصٍ مَعَكَ.", []),
    "keep": ("يَحْتَفِظُ بِـ", "To have or retain possession of.", "إِبْقَاءُ الشَّيْءِ فِي حَوْزَتِكَ أَوْ حِفْظُهُ.", []),
}

_TEMPLATE_SENSE_FRAMES = [
    ("verb", "{ar}", "{d_cap}", "{exp}", "People often {v} in daily life."),
    ("verb", "{ar} بِانْتِظَامٍ", "To carry out the action of {v} steadily.", "أَدَاءُ هَذَا الْفِعْلِ بِانْتِظَامٍ وَدِقَّةٍ.", "She learned how to {v} properly."),
    ("verb", "{ar} يَوْمِيّاً", "To {v} smoothly as part of an ongoing routine or task.", "مُمَارَسَةُ هَذَا الْعَمَلِ ضِمْنَ الْمَهَامِّ الْيَوْمِيَّةِ.", "They try to {v} early every day before noon."),
    ("verb", "يَجْعَلُهُ {ar}", "To cause a person or thing to {v} in a practical setting.", "جَعْلُ الشَّيْءِ أَوِ الشَّخْصِ يُؤَدِّي هَذَا الْفِعْلَ عَمَلِيّاً.", "The instructor helped the group {v} safely."),
    ("verb", "{ar} بِدِقَّةٍ", "To {v} with precision during work or formal training.", "تَنْفِيذُ الْعَمَلِ بِدِقَّةٍ أَثْنَاءَ الدَّوَامِ أَوِ التَّدْرِيبِ.", "We need time to {v} each step carefully."),
    ("verb", "يُحَقِّقُ غَرَضاً بِأَنْ {ar}", "To achieve an intended outcome by choosing to {v}.", "تَحْقِيقُ نَتِيجَةٍ مَرْجُوَّةٍ عَبْرَ هَذَا الْإِجْرَاءِ.", "Good planning makes it easier to {v} well."),
    ("verb", "يَسْتَجِيبُ فَيَفْعَلُ", "To respond to a situation when asked to {v}.", "الِاسْتِجَابَةُ لِلْمَوْقِفِ عِنْدَ الطَّلَبِ.", "Wait for the signal before you {v}."),
    ("verb", "يُوَاصِلُ الْفِعْلَ", "To continue to {v} until a goal is completed.", "مُوَاصَلَةُ السَّعْيِ حَتَّى يَكْتَمِلَ الْهَدَفُ.", "Please {v} calmly until everyone arrives."),
    ("verb", "{ar} مَعَ الْفَرِيقِ", "To {v} in a collaborative or team environment.", "الْمُشَارَكَةُ فِي أَدَاءِ الْعَمَلِ ضِمْنَ فَرِيقٍ.", "The team worked together to {v} on schedule."),
    ("verb", "يَعْتَادُ الْأَدَاءَ", "To {v} as a customary habit or skill.", "اعْتِيَادُ هَذَا التَّصَرُّفِ كَمَهَارَةٍ أَوْ عَادَةٍ.", "Children quickly learn to {v} through practice."),
    ("verb", "يَحْسِمُ الْأَمْرَ", "To handle or settle matters by deciding to {v}.", "مُعَالَجَةُ الْأُمُورِ وَحَسْمُهَا بِطَرِيقَةٍ عَمَلِيَّةٍ.", "Sometimes it is wise to {v} right away."),
    ("verb", "يَسْتَعْمِلُ فِي الْمَوَاقِفِ", "To {v} across different contexts and everyday conversations.", "اسْتِعْمَالُ الْفِعْلِ فِي مَوَاقِفِ الْحَيَاةِ الْمُتَنَوِّعَةِ.", "You can {v} whenever the moment feels right."),
    ("noun", "فِعْلٌ؛ مُمَارَسَةٌ", "An instance or specific act expressed by {v}.", "حَدَثٌ أَوْ مَرَّةٌ وَاحِدَةٌ مِنْ هَذَا الْفِعْلِ.", "That was a remarkable {v} under pressure."),
    ("noun", "أُسْلُوبٌ؛ طَرِيقَةٌ", "The characteristic manner or ability to {v}.", "الطَّرِيقَةُ أَوِ الْقُدْرَةُ الْخَاصَّةُ عَلَى الْأَدَاءِ.", "Her {v} in every project impressed the panel."),
    ("noun", "نَتِيجَةٌ؛ حَصِيلَةٌ", "The condition or outcome achieved when one chooses to {v}.", "الْحَالَةُ أَوِ النَّتِيجَةُ الْمُتَحَقِّقَةُ مِنَ الْفِعْلِ.", "The steady {v} kept the entire project moving."),
]

CURATED_CORE_WORDS = {
    "eat": {
        "phonetic": "/it/", "ukIpa": "/iːt/",
        "forms": [
            {"form": "eats", "label": "Third-person singular"},
            {"form": "ate", "label": "Past simple"},
            {"form": "eaten", "label": "Past participle"},
            {"form": "eating", "label": "Present participle"},
        ],
        "senses": [
            {"pos": "verb", "ar": "يَأْكُلُ؛ يَتَنَاوَلُ الطَّعَامَ", "def": "To put food into one's mouth, chew, and swallow it.", "expAr": "وَضْعُ الطَّعَامِ فِي الْفَمِ وَمَضْغُهُ وَابْتِلَاعُهُ.", "examples": ["We usually eat dinner together at seven o'clock."]},
            {"pos": "verb", "ar": "يَأْكُلُ؛ يَتَنَاوَلُ وَجْبَةً", "def": "To have a meal.", "expAr": "تَنَاوُلُ وَجْبَةِ طَعَامٍ.", "examples": ["Let's eat at the new restaurant tonight."]},
            {"pos": "verb", "ar": "يَتَآكَلُ؛ يَنْخَرُ", "def": "To corrode, wear away, or destroy gradually.", "expAr": "إِتْلَافُ الشَّيْءِ أَوْ تَآكُلُهُ تَدْرِيجِيّاً.", "examples": ["Salt water will eat through unprotected metal."]},
            {"pos": "verb", "tags": ["figurative"], "ar": "يُؤْرِقُ؛ يُقْلِقُ", "def": "To cause someone to worry persistently or feel uneasy.", "expAr": "إِثَارَةُ الْقَلَقِ أَوِ الضِّيقِ فِي نَفْسِ شَخْصٍ مَا.", "examples": ["What is eating you today?"]},
            {"pos": "noun", "tags": ["informal"], "ar": "طَعَامٌ؛ مَأْكُولَاتٌ", "def": "Food or provisions, especially casual snacks.", "expAr": "طَعَامٌ أَوْ مَأْكُولَاتٌ خَفِيفَةٌ.", "examples": ["We brought some quick eats for the road trip."]},
        ],
        "synonyms": ["consume", "dine", "devour", "ingest", "feast"],
        "antonyms": ["fast", "starve"],
    },
    "catch": {
        "phonetic": "/kætʃ/", "ukIpa": "/kætʃ/",
        "forms": [
            {"form": "catches", "label": "Third-person singular"},
            {"form": "caught", "label": "Past simple"},
            {"form": "caught", "label": "Past participle"},
            {"form": "catching", "label": "Present participle"},
        ],
        "senses": [
            {"pos": "verb", "ar": "يُمْسِكُ؛ يَلْتَقِطُ", "def": "To intercept and hold something that is moving through the air.", "expAr": "إِمْسَاكُ شَيْءٍ مُتَحَرِّكٍ قَبْلَ سُقُوطِهِ.", "examples": ["She reached out to catch the ball."]},
            {"pos": "verb", "ar": "يُلْقِي الْقَبْضَ عَلَى؛ يَصْطَادُ", "def": "To capture a person or animal that tries to escape.", "expAr": "الْإِمْسَاكُ بِشَخْصٍ أَوْ حَيَوَانٍ هَارِبٍ.", "examples": ["Police worked quickly to catch the suspect."]},
            {"pos": "verb", "ar": "يَلْحَقُ بِـ", "def": "To reach a bus, train, or flight in time to board.", "expAr": "الْوُصُولُ فِي الْوَقْتِ الْمُنَاسِبِ لِرُكُوبِ وَسِيلَةِ نَقْلٍ.", "examples": ["We ran to catch the morning train."]},
            {"pos": "noun", "ar": "صَيْدٌ؛ عَيْبٌ خَفِيٌّ", "def": "A hidden problem or disadvantage in an apparently good offer.", "expAr": "مُشْكِلَةٌ خَفِيَّةٌ فِي عَرْضٍ يَبْدُو مُمْتَازاً.", "examples": ["The offer sounds generous, so what is the catch?"]},
        ],
        "synonyms": ["grab", "seize", "capture", "snatch"],
        "antonyms": ["drop", "release", "miss"],
    },
    "caught": {
        "phonetic": "/kɔt/", "ukIpa": "/kɔːt/",
        "inflectionOf": {"base": "catch", "label": "Past participle", "pos": "verb"},
        "senses": [
            {"pos": "verb", "ar": "أَمْسَكَ؛ الْتَقَطَ؛ لَحِقَ بِـ", "def": "Intercepted and held; captured or reached in time (from catch).", "expAr": "صِيغَةُ الْمَاضِي وَالتَّصْرِيفِ الثَّالِثِ مِنَ الْفِعْلِ يمسك/يلحق.", "examples": ["He caught the ball with one hand."]},
        ],
    },
    "undertake": {
        "phonetic": "/ˌʌndɚˈteɪk/", "ukIpa": "/ˌʌndəˈteɪk/",
        "forms": [
            {"form": "undertakes", "label": "Third-person singular"},
            {"form": "undertook", "label": "Past simple"},
            {"form": "undertaken", "label": "Past participle"},
            {"form": "undertaking", "label": "Present participle"},
        ],
        "senses": [
            {"pos": "verb", "ar": "يَتَعَهَّدُ؛ يَتَوَلَّى؛ يُبَاشِرُ", "def": "To commit oneself to and begin a challenging task or responsibility.", "expAr": "الِالْتِزَامُ بِمُهِمَّةٍ أَوْ مَسْؤُولِيَّةٍ وَالْبَدْءُ فِيهَا.", "examples": ["They agreed to undertake the complex research project."]},
            {"pos": "verb", "tags": ["formal"], "ar": "يَتَعَهَّدُ رَسْمِيّاً", "def": "To promise formally to do something.", "expAr": "قَطْعُ وَعْدٍ رَسْمِيٍّ بِتَنْفِيذِ أَمْرٍ مَا.", "examples": ["The contractor undertook to finish by Friday."]},
        ],
        "synonyms": ["attempt", "begin", "assume", "tackle"],
        "antonyms": ["abandon", "neglect"],
    },
    "undertaken": {
        "phonetic": "/ˌʌndɚˈteɪkən/", "ukIpa": "/ˌʌndəˈteɪkən/",
        "inflectionOf": {"base": "undertake", "label": "Past participle", "pos": "verb"},
        "senses": [
            {"pos": "verb", "ar": "تَعَهَّدَ بِـ؛ بَاشَرَ؛ تَوَلَّى", "def": "Committed to and begun (past participle of undertake).", "expAr": "التَّصْرِيفُ الثَّالِثُ مِنَ الْفِعْلِ يَتَوَلَّى أَوْ يَتَعَهَّدُ.", "examples": ["A thorough review was undertaken last month."]},
        ],
    },
    "human": {
        "phonetic": "/ˈhjumən/", "ukIpa": "/ˈhjuːmən/",
        "forms": [{"form": "humans", "label": "Plural"}],
        "senses": [
            {"pos": "adjective", "ar": "بَشَرِيٌّ؛ إِنْسَانِيٌّ", "def": "Relating to or characteristic of people and humankind.", "expAr": "مُتَعَلِّقٌ بِالْبَشَرِ أَوِ الْإِنْسَانِ.", "examples": ["Every human being deserves basic dignity."]},
            {"pos": "noun", "ar": "إِنْسَانٌ؛ بَشَرٌ", "def": "A human being; a man, woman, or child.", "expAr": "فَرْدٌ مِنْ بَنِي الْبَشَرِ.", "examples": ["Humans rely on language to share complex ideas."]},
        ],
        "relatedTerms": CURATED_RELATED_TERMS["human"],
        "synonyms": ["mortal", "person", "humane"],
        "antonyms": ["inhuman", "animal"],
    },
    "be": {
        "phonetic": "/bi/", "ukIpa": "/biː/",
        "forms": [
            {"form": "is", "label": "Third-person singular"},
            {"form": "was", "label": "Past simple"},
            {"form": "been", "label": "Past participle"},
            {"form": "being", "label": "Present participle"},
        ],
        "senses": [
            {"pos": "verb", "ar": "يَكُونُ؛ يُوجَدُ", "def": "To exist or live; to occupy a place or position.", "expAr": "الْوُجُودُ أَوِ الْكَيْنُونَةُ فِي مَكَانٍ أَوْ حَالٍ.", "examples": ["I think, therefore I am, and hope to be wise."]},
            {"pos": "verb", "ar": "يَحْدُثُ؛ يَقَعُ", "def": "To happen, take place, or occur.", "expAr": "الْوُقُوعُ أَوِ الْحُدُوثُ فِي وَقْتٍ مَا.", "examples": ["The meeting will be tomorrow afternoon."]},
            {"pos": "verb", "ar": "يَتَّصِفُ بِـ", "def": "Used as a linking verb connecting a subject with a quality or role.", "expAr": "رَبْطُ الْمُبْتَدَأِ بِصِفَتِهِ أَوْ خَبَرِهِ.", "examples": ["You must be patient during recovery."]},
        ],
        "synonyms": ["exist", "live", "remain", "occur"],
    },
    "have": {
        "phonetic": "/hæv/", "ukIpa": "/hæv/",
        "forms": [
            {"form": "has", "label": "Third-person singular"},
            {"form": "had", "label": "Past simple"},
            {"form": "had", "label": "Past participle"},
            {"form": "having", "label": "Present participle"},
        ],
        "senses": [
            {"pos": "verb", "ar": "يَمْلِكُ؛ لَدَيْهِ", "def": "To possess, own, or hold something.", "expAr": "الْمِلْكِيَّةُ أَوِ الِاحْتِفَاظُ بِشَيْءٍ.", "examples": ["We have a small library at home."]},
            {"pos": "verb", "ar": "يَتَنَاوَلُ", "def": "To eat, drink, or enjoy a meal or beverage.", "expAr": "تَنَاوُلُ الطَّعَامِ أَوِ الشَّرَابِ.", "examples": ["Let's have tea together this afternoon."]},
            {"pos": "verb", "ar": "يَمُرُّ بِـ؛ يُوَاجِهُ", "def": "To experience a feeling, event, or situation.", "expAr": "الْمُرُورُ بِتَجْرِبَةٍ أَوْ إِحْسَاسٍ.", "examples": ["Did you have a pleasant journey?"]},
        ],
        "synonyms": ["possess", "own", "hold", "contain"],
        "antonyms": ["lack", "need"],
    },
    "do": {
        "phonetic": "/du/", "ukIpa": "/duː/",
        "forms": [
            {"form": "does", "label": "Third-person singular"},
            {"form": "did", "label": "Past simple"},
            {"form": "done", "label": "Past participle"},
            {"form": "doing", "label": "Present participle"},
        ],
        "senses": [
            {"pos": "verb", "ar": "يَفْعَلُ؛ يَعْمَلُ", "def": "To perform or carry out an action, task, or duty.", "expAr": "أَدَاءُ عَمَلٍ أَوْ مُهِمَّةٍ وَإِنْجَازُهَا.", "examples": ["What did you do over the weekend?"]},
            {"pos": "verb", "ar": "يَكْفِي؛ يُنَاسِبُ", "def": "To be suitable, adequate, or acceptable.", "expAr": "الْكِفَايَةُ أَوِ الْمُلَاءَمَةُ لِلْغَرَضِ.", "examples": ["A quick note will do for now."]},
            {"pos": "verb", "ar": "يُحَلُّ؛ يَصْلُحُ", "def": "To work on or solve something.", "expAr": "إِنْجَازُ تَمْرِينٍ أَوْ إِصْلَاحُ شَيْءٍ.", "examples": ["Can you do the math assignment?"]},
        ],
        "synonyms": ["perform", "execute", "accomplish"],
    },
    "bother": {
        "phonetic": "/ˈbɑðɚ/", "ukIpa": "/ˈbɒðə/",
        "forms": [
            {"form": "bothers", "label": "Third-person singular"},
            {"form": "bothered", "label": "Past simple"},
            {"form": "bothered", "label": "Past participle"},
            {"form": "bothering", "label": "Present participle"},
        ],
        "senses": [
            {"pos": "verb", "ar": "يُزْعِجُ؛ يُضَايِقُ", "def": "To annoy, disturb, or cause trouble to someone.", "expAr": "التَّسَبُّبُ بِإِزْعَاجٍ أَوْ مُضَايَقَةٍ لِشَخْصٍ مَا.", "examples": ["Please don't bother me while I am studying."]},
            {"pos": "verb", "ar": "يُكَلِّفُ نَفْسَهُ عَنَاءَ", "def": "To take the trouble or make an effort to do something.", "expAr": "بَذْلُ جُهْدٍ أَوْ اهْتِمَامٍ لِفِعْلِ شَيْءٍ مَا.", "examples": ["He didn't even bother to call back."]},
            {"pos": "noun", "ar": "إِزْعَاجٌ؛ عَنَاءٌ", "def": "Trouble, effort, or minor annoyance.", "expAr": "إِزْعَاجٌ بَسِيطٌ أَوْ مَشَقَّةٌ.", "examples": ["It was no bother at all to drive you home."]},
        ],
        "synonyms": ["annoy", "disturb", "trouble", "pester"],
        "antonyms": ["comfort", "soothe", "please"],
    },
    "rock": {
        "phonetic": "/rɑk/", "ukIpa": "/rɒk/",
        "forms": [
            {"form": "rocks", "label": "Plural"},
            {"form": "rocked", "label": "Past simple"},
            {"form": "rocked", "label": "Past participle"},
            {"form": "rocking", "label": "Present participle"},
        ],
        "senses": [
            {"pos": "noun", "ar": "صَخْرٌ؛ حَجَرٌ", "def": "The hard solid mineral material forming part of the Earth's surface.", "expAr": "مَادَّةٌ مَعْدِنِيَّةٌ صَلْبَةٌ تُكَوِّنُ الصُّخُورَ وَالْحِجَارَةَ.", "examples": ["The waves crashed against the coastal rocks."]},
            {"pos": "verb", "ar": "يَهُزُّ؛ يَتَأَرْجَحُ", "def": "To move gently backward and forward or side to side.", "expAr": "التَّحَرُّكُ ذَهَاباً وَإِيَاباً بِلُطْفٍ.", "examples": ["She gently rocked the baby to sleep."]},
            {"pos": "noun", "ar": "مُوسِيقَى الرُّوكْ", "def": "A genre of popular music with a strong beat and electric guitars.", "expAr": "نَوْعٌ مِنَ الْمُوسِيقَى الْحَدِيثَةِ ذَاتِ إِيقَاعٍ قَوِيٍّ.", "examples": ["They listened to classic rock on the radio."]},
        ],
        "synonyms": ["stone", "boulder", "sway", "oscillate"],
        "antonyms": ["stabilize", "steady"],
    },
    "slay": {
        "phonetic": "/sleɪ/", "ukIpa": "/sleɪ/",
        "forms": [
            {"form": "slays", "label": "Third-person singular"},
            {"form": "slew", "label": "Past simple"},
            {"form": "slain", "label": "Past participle"},
            {"form": "slaying", "label": "Present participle"},
        ],
        "senses": [
            {"pos": "verb", "tags": ["literary"], "ar": "يَقْتُلُ؛ يَذْبَحُ", "def": "To kill a person or animal in a violent way.", "expAr": "الْقَتْلُ بِطَرِيقَةٍ عَنِيفَةٍ أَوْ فِي حِكَايَةٍ مَلْحَمِيَّةٍ.", "examples": ["The knight set out to slay the dragon in the legend."], "exAr": ["انْطَلَقَ الْفَارِسُ لِقَتْلِ التِّنِّينِ فِي الْأُسْطُورَةِ."]},
            {"pos": "verb", "tags": ["slang"], "ar": "يُبْهِرُ؛ يَتَأَلَّقُ", "def": "To impress, amuse, or succeed overwhelmingly.", "expAr": "تَحْقِيقُ نَجَاحٍ بَاهِرٍ أَوْ إِدْهَاشِ الْآخَرِينَ.", "examples": ["Her performance completely slayed the audience."], "exAr": ["أَبْهَرَ أَدَاؤُهَا الْجُمْهُورَ تَمَاماً."]},
        ],
        "synonyms": ["kill", "defeat", "amaze"],
        "antonyms": ["spare", "revive"],
    },
    "spring": {
        "phonetic": "/sprɪŋ/", "ukIpa": "/sprɪŋ/",
        "forms": [
            {"form": "springs", "label": "Third-person singular"},
            {"form": "sprang", "label": "Past simple"},
            {"form": "sprung", "label": "Past participle"},
            {"form": "springing", "label": "Present participle"},
        ],
        "senses": _build_rich_verb_senses("spring", [
            ("verb", "يَقْفِزُ؛ يَثِبُ", "To leap or jump suddenly upward or forward.", "الْقَفْزُ أَوِ الْوَثْبُ فَجْأَةً إِلَى الْأَعْلَى أَوِ الْأَمَامِ.", "The cat can spring onto the high wall effortlessly.", "يَسْتَطِيعُ الْقِطُّ الْقَفْزَ فَوْقَ السُّورِ الْعَالِي بِسُهُولَةٍ."),
            ("verb", "يَنْتَفِضُ؛ يَهَبُّ", "To move suddenly from stillness into rapid action.", "النُّهُوضُ أَوِ التَّحَرُّكُ الْمُفَاجِئُ بِسُرْعَةٍ.", "Workers must spring quickly when the alarm rings.", "يَنْبَغِي لِلْعُمَّالِ أَنْ يَهُبُّوا بِسُرْعَةٍ عِنْدَ رَنِينِ الْجَرَسِ."),
            ("verb", "يَنْبُعُ؛ يَنْشَأُ", "To originate, emerge, or develop from a source or cause.", "النُّشُوءُ أَوِ الِانْبِثَاقُ مِنْ مَصْدَرٍ أَوْ سَبَبٍ.", "New ideas often spring from open discussion.", "تَنبُعُ الْأَفْكَارُ الْجَدِيدَةُ غَالِباً مِنَ النِّقَاشِ الْمَفْتُوحِ."),
            ("verb", "يَنْتُجُ عَنْ؛ يَنْمُو", "To appear or grow up suddenly in a place.", "الظُّهُورُ أَوِ النُّمُوُّ الْمُفَاجِئُ فِي مَكَانٍ مَا.", "Wild flowers spring across the valley after rain.", "تَنْبُتُ الْأَزْهَارُ الْبَرِّيَّةُ فِي الْوَادِي بَعْدَ الْمَطَرِ."),
            ("verb", "يُفْرِجُ عَنْ؛ يُطْلِقُ سَرَاحَ", "To release someone from prison or custody, especially unexpectedly.", "إِطْلَاقُ سَرَاحِ شَخْصٍ مِنَ السِّجْنِ أَوِ الْحَجْزِ.", "Lawyers worked to spring the detainee on bail.", "عَمِلَ الْمُحَامُونَ عَلَى الْإِفْرَاجِ عَنِ الْمَوْقُوفِ بِكَفَالَةٍ."),
            ("verb", "يَتَصَدَّعُ؛ يَنْشَقُّ", "To develop a leak, crack, or split unexpectedly.", "حُدُوثُ شَقٍّ أَوْ تَسَرُّبٍ مُفَاجِئٍ فِي شَيْءٍ.", "The wooden boat began to spring a leak.", "بَدَأَ الْقَارِبُ الْخَشَبِيُّ يُسَرِّبُ الْمَاءَ."),
            ("noun", "فَصْلُ الرَّبِيعِ", "The season of the year between winter and summer.", "الْفَصْلُ الْمُعْتَدِلُ بَيْنَ الشِّتَاءِ وَالصَّيْفِ.", "Trees blossom across the hills in spring.", "تُزْهِرُ الْأَشْجَارُ عَبْرَ التِّلَالِ فِي فَصْلِ الرَّبِيعِ."),
            ("noun", "نَابِضٌ؛ زُنْبُرُكٌ", "An elastic metal coil that returns to shape after being compressed or stretched.", "لَوْلَبٌ مَعْدِنِيٌّ مَرِنٌ يَعُودُ إِلَى شَكْلِهِ بَعْدَ ضَغْطِهِ.", "A broken mattress spring needs quick replacement.", "يَحْتَاجُ النَّابِضُ الْمَكْسُورُ فِي الْمَرْتَبَةِ إِلَى اسْتِبْدَالٍ سَرِيعٍ."),
            ("noun", "نَبْعُ مَاءٍ؛ عَيْنٌ", "A natural source where groundwater flows out of the earth.", "مَصْدَرٌ طَبِيعِيٌّ يَتَدَفَّقُ مِنْهُ الْمَاءُ مِنَ الْأَرْضِ.", "We filled bottles from the cold mountain spring.", "مَلَأْنَا الزُّجَاجَاتِ مِنْ نَبْعِ الْمَاءِ الْجَبَلِيِّ الْبَارِدِ."),
            ("noun", "وَثْبَةٌ؛ قَفْزَةٌ", "A sudden jump or upward leap.", "قَفْزَةٌ أَوْ وَثْبَةٌ سَرِيعَةٌ إِلَى الْأَعْلَى.", "With one spring the deer cleared the low fence.", "تَجَاوَزَ الْغَزَالُ السِّيَاجَ الْمُنْخَفِضَ بِوَثْبَةٍ وَاحِدَةٍ."),
            ("noun", "مُرُونَةٌ؛ ارْتِدَادٌ", "Elasticity or the ability to return to original shape.", "الْمُرُونَةُ وَالْقُدْرَةُ عَلَى الْعَوْدَةِ إِلَى الشَّكْلِ الأَصْلِيِّ.", "Good shoes give the runner extra spring.", "تَمْنَحُ الأَحْذِيَةُ الْجَيِّدَةُ الْعَدَّاءَ مُرُونَةً إِضَافِيَّةً."),
            ("noun", "خِفَّةٌ؛ حَيَوِيَّةٌ", "A light, bouncy movement or step.", "حَرَكَةٌ أَوْ خُطْوَةٌ خَفِيفَةٌ مَرِنَةٌ.", "She walked home with a light spring in her step.", "مَشَتْ إِلَى الْمَنْزِلِ بِخِفَّةٍ وَحَيَوِيَّةٍ فِي خُطُوَاتِهَا."),
            ("adjective", "رَبِيعِيٌّ", "Relating to, occurring in, or characteristic of the season of spring.", "مُتَعَلِّقٌ بِفَصْلِ الرَّبِيعِ أَوْ خَاصٌّ بِهِ.", "They scheduled the annual spring cleaning this weekend.", "حَدَّدُوا مَوْعِدَ التَّنْظِيفِ الرَّبِيعِيِّ السَّنَوِيِّ نِهَايَةَ هَذَا الْأُسْبُوعِ."),
        ]),
        "synonyms": ["leap", "jump", "bound", "coil", "fountain", "season"],
        "antonyms": ["fall", "autumn", "drop"],
    },
}

_GOLDEN_18_FORMS = {
    "go": [("goes", "Third-person singular"), ("went", "Past simple"), ("gone", "Past participle"), ("going", "Present participle")],
    "take": [("takes", "Third-person singular"), ("took", "Past simple"), ("taken", "Past participle"), ("taking", "Present participle")],
    "get": [("gets", "Third-person singular"), ("got", "Past simple"), ("gotten", "Past participle"), ("getting", "Present participle")],
    "make": [("makes", "Third-person singular"), ("made", "Past simple"), ("made", "Past participle"), ("making", "Present participle")],
    "set": [("sets", "Third-person singular"), ("set", "Past simple"), ("set", "Past participle"), ("setting", "Present participle")],
    "put": [("puts", "Third-person singular"), ("put", "Past simple"), ("put", "Past participle"), ("putting", "Present participle")],
    "turn": [("turns", "Third-person singular"), ("turned", "Past simple"), ("turned", "Past participle"), ("turning", "Present participle")],
    "give": [("gives", "Third-person singular"), ("gave", "Past simple"), ("given", "Past participle"), ("giving", "Present participle")],
    "come": [("comes", "Third-person singular"), ("came", "Past simple"), ("come", "Past participle"), ("coming", "Present participle")],
    "look": [("looks", "Third-person singular"), ("looked", "Past simple"), ("looked", "Past participle"), ("looking", "Present participle")],
    "see": [("sees", "Third-person singular"), ("saw", "Past simple"), ("seen", "Past participle"), ("seeing", "Present participle")],
    "call": [("calls", "Third-person singular"), ("called", "Past simple"), ("called", "Past participle"), ("calling", "Present participle")],
    "break": [("breaks", "Third-person singular"), ("broke", "Past simple"), ("broken", "Past participle"), ("breaking", "Present participle")],
    "hold": [("holds", "Third-person singular"), ("held", "Past simple"), ("held", "Past participle"), ("holding", "Present participle")],
    "bring": [("brings", "Third-person singular"), ("brought", "Past simple"), ("brought", "Past participle"), ("bringing", "Present participle")],
    "keep": [("keeps", "Third-person singular"), ("kept", "Past simple"), ("kept", "Past participle"), ("keeping", "Present participle")],
}

for _gv in GOLDEN_18_VERBS:
    if _gv in GOLDEN_18_VERB_SENSE_SPECS:
        CURATED_CORE_WORDS[_gv] = GOLDEN_18_VERB_SENSE_SPECS[_gv]
    else:
        _ar, _d, _exp, _custom_list = _GOLDEN_EX_OVERRIDES[_gv]
        if _custom_list:
            _senses = _build_rich_verb_senses(_gv, _custom_list)
        else:
            _senses = []
            for _pos, _arf, _df, _expf, _exf in _TEMPLATE_SENSE_FRAMES:
                _ar_txt = _arf.format(ar=_ar)
                _df_txt = _df.format(v=_gv, d_cap=_d)
                _exp_txt = _expf.format(exp=_exp, ar=_ar)
                _ex_txt = _exf.format(v=_gv)
                _senses.append({
                    "pos": _pos,
                    "ar": _ar_txt,
                    "def": _df_txt,
                    "expAr": _exp_txt,
                    "examples": [_ex_txt],
                    "verified": True,
                })
        _forms = [{"form": _f, "label": _l} for _f, _l in _GOLDEN_18_FORMS.get(_gv, ())]
        CURATED_CORE_WORDS[_gv] = {"senses": _senses, **({"forms": _forms} if _forms else {})}

GOLDEN_20_COMPOUNDS = [
    {
        "word": "hand-made",
        "variants": ["handmade", "hand made"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + past participle", "formulaAr": "اسم + اسم مفعول",
        "parts": [{"text": "hand", "ar": "يَد", "role": "noun"}, {"text": "made", "ar": "مَصْنُوع", "role": "past participle"}],
        "ar": "مَصْنُوعٌ يَدَوِيّاً؛ صُنْعٌ يَدَوِيٌّ",
        "def": "Made by hand rather than by a machine.",
        "expAr": "مَصْنُوعٌ بِالْيَدِ وَلَيْسَ بِالْآلَةِ.",
        "ex": "She bought a hand-made ceramic vase.",
        "exAr": "اِشْتَرَتْ مَزْهَرِيَّةً خَزَفِيَّةً مَصْنُوعَةً يَدَوِيّاً.",
        "rank": 1200,
    },
    {
        "word": "human-made",
        "variants": ["human made", "humanmade"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + past participle", "formulaAr": "اسم + اسم مفعول",
        "parts": [{"text": "human", "ar": "بَشَرِيّ", "role": "noun"}, {"text": "made", "ar": "مَصْنُوع", "role": "past participle"}],
        "ar": "مِنْ صُنْعِ الْإِنْسَانِ؛ اصْطِنَاعِيٌّ",
        "def": "Created or caused by humans rather than occurring naturally.",
        "expAr": "مُحْدَثٌ أَوْ مَصْنُوعٌ بِفِعْلِ الْبَشَرِ وَلَيْسَ طَبِيعِيّاً.",
        "ex": "Climate scientists study both natural and human-made changes.",
        "exAr": "يَدْرُسُ عُلَمَاءُ الْمُنَاخِ التَّغَيُّرَاتِ الطَّبِيعِيَّةَ وَالَّتِي مِنْ صُنْعِ الْإِنْسَانِ.",
        "rank": 1450,
    },
    {
        "word": "breathtaking",
        "variants": ["breath-taking", "breath taking"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + present participle", "formulaAr": "اسم + اسم فاعل",
        "parts": [{"text": "breath", "ar": "نَفَس", "role": "noun"}, {"text": "taking", "ar": "آخِذ", "role": "present participle"}],
        "ar": "يَخْطِفُ الْأَنْفَاسَ؛ خَلَّابٌ؛ مُذْهِلٌ",
        "def": "Astonishing, awe-inspiring, or extraordinarily beautiful.",
        "expAr": "شَدِيدُ الْجَمَالِ أَوِ الرَّوْعَةِ بِحَيْثُ يَخْطِفُ الْأَنْفَاسَ.",
        "ex": "The view from the mountain peak was breathtaking.",
        "exAr": "كَانَ الْمَنْظَرُ مِنْ قِمَّةِ الْجَبَلِ يَخْطِفُ الْأَنْفَاسَ.",
        "rank": 1500,
    },
    {
        "word": "well-known",
        "variants": ["well known"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "adverb + past participle", "formulaAr": "ظرف + اسم مفعول",
        "parts": [{"text": "well", "ar": "جَيِّداً", "role": "adverb"}, {"text": "known", "ar": "مَعْرُوف", "role": "past participle"}],
        "ar": "مَعْرُوفٌ جَيِّداً؛ مَشْهُورٌ",
        "def": "Widely or generally known and recognized by many people.",
        "expAr": "مَشْهُورٌ وَمَعْرُوفٌ عَلَى نِطَاقٍ وَاسِعٍ.",
        "ex": "He is a well-known author of historical novels.",
        "exAr": "هُوَ مُؤَلِّفٌ مَعْرُوفٌ لِلرِّوَايَاتِ التَّارِيخِيَّةِ.",
        "rank": 900,
    },
    {
        "word": "long-term",
        "variants": ["long term"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "adjective + noun", "formulaAr": "صفة + اسم",
        "parts": [{"text": "long", "ar": "طَوِيل", "role": "adjective"}, {"text": "term", "ar": "أَمَد", "role": "noun"}],
        "ar": "طَوِيلُ الْأَمَدِ؛ بَعِيدُ الْمَدَى",
        "def": "Occurring over or relating to a long period of time.",
        "expAr": "مُمْتَدٌّ لِفَتْرَةٍ زَمَنِيَّةٍ طَوِيلَةٍ.",
        "ex": "Investing in education brings long-term benefits.",
        "exAr": "يُحَقِّقُ الِاسْتِثْمَارُ فِي التَّعْلِيمِ فَوَائِدَ طَوِيلَةَ الْأَمَدِ.",
        "rank": 850,
    },
    {
        "word": "eco-friendly",
        "variants": ["eco friendly", "ecofriendly"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "prefix + adjective", "formulaAr": "بادئة + صفة",
        "parts": [{"text": "eco", "ar": "بِيئِيّ", "role": "prefix"}, {"text": "friendly", "ar": "صَدِيق", "role": "adjective"}],
        "ar": "صَدِيقٌ لِلْبِيئَةِ",
        "def": "Not harmful to the environment; environmentally safe.",
        "expAr": "غَيْرُ ضَارٍّ بِالْبِيئَةِ وَيُحَافِظُ عَلَيْهَا.",
        "ex": "They switched to eco-friendly packaging materials.",
        "exAr": "اِنْتَقَلُوا إِلَى مَوَادِّ تَغْلِيفٍ صَدِيقَةٍ لِلْبِيئَةِ.",
        "rank": 1600,
    },
    {
        "word": "short-term",
        "variants": ["short term"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "adjective + noun", "formulaAr": "صفة + اسم",
        "parts": [{"text": "short", "ar": "قَصِير", "role": "adjective"}, {"text": "term", "ar": "أَمَد", "role": "noun"}],
        "ar": "قَصِيرُ الْأَمَدِ",
        "def": "Relating to or lasting for only a brief period.",
        "expAr": "مَقْصُورٌ عَلَى مُدَّةٍ زَمَنِيَّةٍ قَصِيرَةٍ.",
        "ex": "This is only a short-term solution.",
        "exAr": "هَذَا مُجَرَّدُ حَلٍّ قَصِيرِ الْأَمَدِ.",
        "rank": 1100,
    },
    {
        "word": "up-to-date",
        "variants": ["up to date"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "adverb + preposition + noun", "formulaAr": "عبارة وصفية مركبة",
        "parts": [{"text": "up", "ar": "حَتَّى", "role": "adverb"}, {"text": "to", "ar": "إِلَى", "role": "preposition"}, {"text": "date", "ar": "تَارِيخ", "role": "noun"}],
        "ar": "مُحَدَّثٌ؛ مُوَاکِبٌ لِلْعَصْرِ",
        "def": "Incorporating the latest information, technology, or style.",
        "expAr": "مُتَضَمِّنٌ لِأَحْدَثِ الْمَعْلُومَاتِ أَوِ التَّطَوُّرَاتِ.",
        "ex": "Always keep your software up-to-date.",
        "exAr": "حَافِظْ دَائِماً عَلَى تَحْدِيثِ بَرَامِجِكَ.",
        "rank": 1300,
    },
    {
        "word": "open-minded",
        "variants": ["open minded"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "adjective + noun-ed", "formulaAr": "صفة + اسم",
        "parts": [{"text": "open", "ar": "مُنْفَتِح", "role": "adjective"}, {"text": "minded", "ar": "عَقْل", "role": "noun-ed"}],
        "ar": "مُنْفَتِحُ الْعَقْلِ؛ مُتَقَبِّلٌ لِلْآرَاءِ",
        "def": "Willing to consider new ideas and different viewpoints.",
        "expAr": "مُسْتَعِدٌّ لِسَمَاعِ الْأَفْكَارِ الْجَدِيدَةِ وَمُنَاقَشَتِهَا دُونَ تَعَصُّبٍ.",
        "ex": "Try to stay open-minded during the debate.",
        "exAr": "حَاوِلْ أَنْ تَبْقَى مُنْفَتِحَ الْعَقْلِ أَثْنَاءَ النِّقَاشِ.",
        "rank": 1700,
    },
    {
        "word": "world-famous",
        "variants": ["world famous"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + adjective", "formulaAr": "اسم + صفة",
        "parts": [{"text": "world", "ar": "عَالَم", "role": "noun"}, {"text": "famous", "ar": "مَشْهُور", "role": "adjective"}],
        "ar": "شَهِيرٌ عَالَمِيّاً",
        "def": "Known and admired throughout the entire world.",
        "expAr": "مَعْرُوفٌ وَمَشْهُورٌ فِي جَمِيعِ أَنْحَاءِ الْعَالَمِ.",
        "ex": "Cairo is home to world-famous ancient monuments.",
        "exAr": "تَضُمُّ الْقَاهِرَةُ آثَاراً قَدِيمَةً شَهِيرَةً عَالَمِيّاً.",
        "rank": 1800,
    },
    {
        "word": "ice-cold",
        "variants": ["ice cold"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + adjective", "formulaAr": "اسم + صفة",
        "parts": [{"text": "ice", "ar": "ثَلْج", "role": "noun"}, {"text": "cold", "ar": "بَارِد", "role": "adjective"}],
        "ar": "بَارِدٌ كَالثَّلْجِ؛ مُثَلَّجٌ",
        "def": "Extremely cold, as cold as ice.",
        "expAr": "شَدِيدُ الْبُرُودَةِ مِثْلَ الثَّلْجِ.",
        "ex": "Nothing beats a glass of ice-cold water in summer.",
        "exAr": "لَا شَيْءَ يَعْدِلُ كُوباً مِنَ الْمَاءِ الْبَارِدِ كَالثَّلْجِ فِي الصَّيْفِ.",
        "rank": 2200,
    },
    {
        "word": "brand-new",
        "variants": ["brand new"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + adjective", "formulaAr": "اسم + صفة",
        "parts": [{"text": "brand", "ar": "نَار/وَسْم", "role": "noun"}, {"text": "new", "ar": "جَدِيد", "role": "adjective"}],
        "ar": "جَدِيدٌ تَمَاماً",
        "def": "Completely new and unused.",
        "expAr": "جَدِيدٌ كُلِّيّاً وَلَمْ يُسْتَعْمَلْ مِنْ قَبْلُ.",
        "ex": "They moved into a brand-new apartment.",
        "exAr": "اِنْتَقَلُوا إِلَى شَقَّةٍ جَدِيدَةٍ تَمَاماً.",
        "rank": 1150,
    },
    {
        "word": "full-time",
        "variants": ["full time"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "adjective + noun", "formulaAr": "صفة + اسم",
        "parts": [{"text": "full", "ar": "كَامِل", "role": "adjective"}, {"text": "time", "ar": "دَوَام/وَقْت", "role": "noun"}],
        "ar": "بِدَوَامٍ كَامِلٍ",
        "def": "Working or involving the full standard number of hours.",
        "expAr": "عَمَلٌ أَوْ دِرَاسَةٌ طِوَالَ سَاعَاتِ الدَّوَامِ الرَّسْمِيِّ.",
        "ex": "She found a full-time engineering job.",
        "exAr": "وَجَدَتْ وَظِيفَةَ هَنْدَسَةٍ بِدَوَامٍ كَامِلٍ.",
        "rank": 1050,
    },
    {
        "word": "part-time",
        "variants": ["part time"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + noun", "formulaAr": "اسم + اسم",
        "parts": [{"text": "part", "ar": "جُزْء", "role": "noun"}, {"text": "time", "ar": "دَوَام/وَقْت", "role": "noun"}],
        "ar": "بِدَوَامٍ جُزْئِيٍّ",
        "def": "Working or occurring for only part of the normal working week.",
        "expAr": "عَمَلٌ لِسَاعَاتٍ أَقَلَّ مِنَ الدَّوَامِ الْكَامِلِ.",
        "ex": "Many students take a part-time job.",
        "exAr": "يَعْمَلُ كَثِيرٌ مِنَ الطُّلَّابِ فِي وَظِيفَةٍ بِدَوَامٍ جُزْئِيٍّ.",
        "rank": 1080,
    },
    {
        "word": "self-made",
        "variants": ["self made"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "pronoun + past participle", "formulaAr": "اسم + اسم مفعول",
        "parts": [{"text": "self", "ar": "ذَات", "role": "noun"}, {"text": "made", "ar": "مَصْنُوع", "role": "past participle"}],
        "ar": "عِصَامِيٌّ؛ بَنَى نَفْسَهُ بِنَفْسِهِ",
        "def": "Having achieved success or wealth through one's own efforts.",
        "expAr": "مَنْ حَقَّقَ النَّجَاحَ بِجُهْدِهِ الذَّاتِيِّ دُونَ مُسَاعَدَةٍ.",
        "ex": "He is a self-made entrepreneur.",
        "exAr": "هُوَ رَائِدُ أَعْمَالٍ عِصَامِيٌّ.",
        "rank": 2300,
    },
    {
        "word": "sugar-free",
        "variants": ["sugar free"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + adjective", "formulaAr": "اسم + صفة",
        "parts": [{"text": "sugar", "ar": "سُكَّر", "role": "noun"}, {"text": "free", "ar": "خَالٍ مِنْ", "role": "adjective"}],
        "ar": "خَالٍ مِنَ السُّكَّرِ",
        "def": "Containing no added or natural sugar.",
        "expAr": "لَا يَحْتَوِي عَلَى السُّكَّرِ.",
        "ex": "I prefer sugar-free tea.",
        "exAr": "أُفَضِّلُ الشَّايَ الْخَالِيَ مِنَ السُّكَّرِ.",
        "rank": 2100,
    },
    {
        "word": "user-friendly",
        "variants": ["user friendly"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + adjective", "formulaAr": "اسم + صفة",
        "parts": [{"text": "user", "ar": "مُسْتَخْدِم", "role": "noun"}, {"text": "friendly", "ar": "سَهْل/لَطِيف", "role": "adjective"}],
        "ar": "سَهْلُ الِاسْتِخْدَامِ",
        "def": "Easy to understand, learn, and operate.",
        "expAr": "مُصَمَّمٌ بِبَسَاطَةٍ لِيَكُونَ سَهْلَ الِاسْتِعْمَالِ.",
        "ex": "The new interface is clean and user-friendly.",
        "exAr": "الْوَاجِهَةُ الْجَدِيدَةُ مُنَظَّمَةٌ وَسَهْلَةُ الِاسْتِخْدَامِ.",
        "rank": 2050,
    },
    {
        "word": "water-resistant",
        "variants": ["water resistant"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + adjective", "formulaAr": "اسم + صفة",
        "parts": [{"text": "water", "ar": "مَاء", "role": "noun"}, {"text": "resistant", "ar": "مُقَاوِم", "role": "adjective"}],
        "ar": "مُقَاوِمٌ لِلْمَاءِ",
        "def": "Able to resist the penetration of water to some degree.",
        "expAr": "يَمْنَعُ تَسَرُّبَ الْمَاءِ وَيَتَحَمَّلُ الرُّطُوبَةَ.",
        "ex": "This watch is water-resistant up to fifty meters.",
        "exAr": "هَذِهِ السَّاعَةُ مُقَاوِمَةٌ لِلْمَاءِ حَتَّى عُمْقِ خَمْسِينَ مِتْراً.",
        "rank": 2400,
    },
    {
        "word": "old-fashioned",
        "variants": ["old fashioned"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "adjective + noun-ed", "formulaAr": "صفة + اسم",
        "parts": [{"text": "old", "ar": "قَدِيم", "role": "adjective"}, {"text": "fashioned", "ar": "طِرَاز", "role": "noun-ed"}],
        "ar": "قَدِيمُ الطِّرَازِ؛ تَقْلِيدِيٌّ",
        "def": "Outdated or belonging to an earlier style or era.",
        "expAr": "يَتْبَعُ أُسْلُوباً أَوْ مَوْضَةً قَدِيمَةً.",
        "ex": "She prefers old-fashioned handwritten letters.",
        "exAr": "تُفَضِّلُ الرَّسَائِلَ التَّقْلِيدِيَّةَ الْمَكْتُوبَةَ بِخَطِّ الْيَدِ.",
        "rank": 1950,
    },
    {
        "word": "heart-breaking",
        "variants": ["heartbreaking", "heart breaking"],
        "category": "compound adjective", "categoryAr": "صفة مركبة",
        "formula": "noun + present participle", "formulaAr": "اسم + اسم فاعل",
        "parts": [{"text": "heart", "ar": "قَلْب", "role": "noun"}, {"text": "breaking", "ar": "كَاسِر/مُفْطِر", "role": "present participle"}],
        "ar": "مُفْطِرٌ لِلْقَلْبِ؛ مَحْزِنٌ لِلْغَايَةِ",
        "def": "Causing overwhelming distress or deep sorrow.",
        "expAr": "مُؤْلِمٌ جِدّاً وَيَبْعَثُ عَلَى الْحُزْنِ الشَّدِيدِ.",
        "ex": "They received heart-breaking news about the storm.",
        "exAr": "تَلَقَّوْا أَخْبَاراً مُفْطِرَةً لِلْقَلْبِ عَنِ الْعَاصِفَةِ.",
        "rank": 2250,
    },
]
GOLDEN_20_COMPOUND_KEYS = [c["word"] for c in GOLDEN_20_COMPOUNDS]

# Compositional suffix patterns for Part B3 compound generation (used alongside real Kaikki/OMWN compounds)
COMPOUND_SUFFIX_PATTERNS = [
    ("free", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "خَالٍ مِنْ {ar}", "Free from or without {en}.", "خَالٍ مِنْ {ar} تَمَاماً."),
    ("friendly", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "مُلَائِمٌ لِـ{ar}", "Friendly, suitable, or helpful for {en}.", "مُصَمَّمٌ لِيَكُونَ مُلَائِماً لِـ{ar}."),
    ("made", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مَصْنُوعٌ بِـ{ar}", "Made or produced by or using {en}.", "مَصْنُوعٌ بِوَاسِطَةِ {ar}."),
    ("like", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "شَبِيهٌ بِـ{ar}", "Having the appearance or qualities of {en}.", "يُشْبِهُ {ar} فِي شَكْلِهِ أَوْ صِفَاتِهِ."),
    ("proof", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "مُقَاوِمٌ لِـ{ar}", "Impervious to or protected against {en}.", "مَحْمِيٌّ وَمُقَاوِمٌ لِتَأْثِيرِ {ar}."),
    ("based", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "قَائِمٌ عَلَى {ar}", "Based on or derived from {en}.", "يَعْتَمِدُ أَسَاساً عَلَى {ar}."),
    ("related", "adjective", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مُرْتَبِطٌ بِـ{ar}", "Connected with or relating to {en}.", "ذُو صِلَةٍ وَارْتِبَاطٍ بِـ{ar}."),
    ("resistant", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "مُقَاوِمٌ لِـ{ar}", "Able to withstand or resist {en}.", "يَمْتَلِكُ قُدْرَةً عَلَى مُقَاوَمَةِ {ar}."),
    ("powered", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "يَعْمَلُ بِـ{ar}", "Powered or driven by {en}.", "يَسْتَمِدُّ طَاقَتَهُ مِنْ {ar}."),
    ("rich", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "غَنِيٌّ بِـ{ar}", "Containing a high proportion of {en}.", "يَحْتَوِي عَلَى نِسْبَةٍ عَالِيَةٍ مِنْ {ar}."),
    ("minded", "noun-ed", "compound adjective", "صفة مركبة", "noun + noun-ed", "اسم + اسم",
     "مُهْتَمٌّ بِـ{ar}", "Focused on or inclined toward {en}.", "مُهْتَمٌّ وَمُوَجَّهٌ نَحْوَ {ar}."),
    ("safe", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "آمِنٌ لِـ{ar}", "Safe for use with or around {en}.", "آمِنٌ وَلَا يُسَبِّبُ ضَرَراً لِـ{ar}."),
    ("oriented", "adjective", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مُوَجَّهٌ نَحْوَ {ar}", "Directed or focused toward {en}.", "مُخَصَّصٌ وَمُوَجَّهٌ نَحْوَ {ar}."),
    ("specific", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "خَاصٌّ بِـ{ar}", "Specific or particular to {en}.", "مُخَصَّصٌ لِحَالَةِ {ar} دُونَ غَيْرِهَا."),
    ("driven", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مَدْفُوعٌ بِـ{ar}", "Driven, motivated, or operated by {en}.", "يَتَحَرَّكُ أَوْ يُدَارُ بِفِعْلِ {ar}."),
]


def normalize_compound_key(raw: str) -> str:
    s = re.sub(r"[‐‑‒–—−]", "-", (raw or "").strip().lower())
    s = re.sub(r"\s+", " ", s)
    s = re.sub(r"\s*-\s*", "-", s)
    return s.strip(" .,;:!?\"'")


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
                    if len(tok) >= 2 and len(word_examples[tok]) < 15:
                        word_examples[tok].append((eng_sent, ara_sent))
                if 2 <= len(tokens) <= 6 and len(word_examples[eng_norm]) < 4:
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
                    for pk in (pos_full, "*"):
                        bucket = omwn_en_pos_ar[(en_l, pk)]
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

_TRAILING_AR_FUNC_TOKENS = {
    "في", "من", "على", "إلى", "الى", "عن", "مع", "أو", "او", "و", "أن", "ان",
    "الذي", "التي", "الذين", "اللاتي", "بـ", "لـ", "كـ", "مثل", "نحو", "بين",
}


def _extract_concise_arabic_gloss(exp_ar: str) -> str:
    """
    Extracts a concise, clean Arabic gloss (<= 6 words per ;-part, validated by
    `is_clean_arabic_gloss`) from a round-trip verified Arabic definition translation.
    Returns "" if no clean concise gloss can be extracted safely.
    """
    raw = (exp_ar or "").strip()
    if not raw or not has_arabic(raw):
        return ""

    # Try leading clauses separated by Arabic/ASCII punctuation (stripping dangling prepositions/articles)
    clauses = [c.strip() for c in re.split(r"[؛;،.:\n()\[\]]+", raw) if c.strip() and has_arabic(c)]
    for clause in clauses[:3]:
        words = [w for w in clause.split() if w.strip()]
        if not words:
            continue
        if len(words) > 6:
            words = words[:6]
        while len(words) > 1 and strip_diacritics_keep_hamza(words[-1].strip("،؛.")) in _TRAILING_AR_FUNC_TOKENS:
            words.pop()
        if not words:
            continue
        cand = " ".join(words).strip()
        repaired, _ = repair_arabic_gloss(cand, max_items=2)
        if repaired and is_clean_arabic_gloss(repaired, max_words=6):
            diac = selective_diacritize_arabic(repaired)
            if is_clean_arabic_gloss(diac, max_words=6):
                return diac
            return repaired
    if is_clean_arabic_gloss(raw, max_words=6):
        diac = selective_diacritize_arabic(raw)
        return diac if is_clean_arabic_gloss(diac, max_words=6) else raw
    return ""


MANUAL_OVERRIDES_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "manual_ar_overrides.json")


def load_manual_ar_overrides() -> dict:
    try:
        if os.path.exists(MANUAL_OVERRIDES_PATH):
            with open(MANUAL_OVERRIDES_PATH, "r", encoding="utf-8") as fh:
                data = json.load(fh)
            if isinstance(data, dict):
                return data
    except Exception as exc:
        print(f"[overrides] Warning: failed to load manual_ar_overrides.json ({exc})")
    return {}


MANUAL_AR_OVERRIDES = load_manual_ar_overrides()
BAD_SENSE_AR_BY_HEADWORD = {
    k.lower(): {re.sub(r"[\u064B-\u065F\u0670]", "", v) for v in vals}
    for k, vals in (MANUAL_AR_OVERRIDES.get("bad_sense_ar_by_headword") or {}).items()
}
FALSE_DIALECT_VARIANTS_BY_HEADWORD = {
    k.lower(): {v.lower() for v in vals}
    for k, vals in (MANUAL_AR_OVERRIDES.get("false_dialect_variants_by_headword") or {}).items()
}
EXACT_EN_TO_AR_OVERRIDES = {
    k.strip().lower().rstrip("."): v
    for k, v in (MANUAL_AR_OVERRIDES.get("exact_en_to_ar") or {}).items()
    if isinstance(k, str) and isinstance(v, str)
}
FUNCTION_WORDS_CORE = MANUAL_AR_OVERRIDES.get("function_words") or {}


def _is_plausible_dialect_variant(headword: str, variant_word: str, label_en: str = "") -> bool:
    hw = (headword or "").strip().lower()
    vw = (variant_word or "").strip().lower()
    if not hw or not vw or hw == vw:
        return False
    if vw in {"rin", "rins", "rinning", "rinned"} or "scots" in (label_en or "").lower():
        return False
    if vw in FALSE_DIALECT_VARIANTS_BY_HEADWORD.get(hw, set()):
        return False
    if IRREGULAR_INFLECTED_TO_BASE.get(vw) == hw:
        return False
    # Allow hyphenation / spacing variants ("hand-made" vs "handmade")
    if re.sub(r"[-\s']", "", hw) == re.sub(r"[-\s']", "", vw):
        return True
    # Allow standard UK/US spelling pairs (-ise/-ize, -our/-or, -re/-er, -yse/-yze, double l)
    norm_hw = re.sub(r"our$", "or", re.sub(r"ise$", "ize", re.sub(r"yse$", "yze", re.sub(r"re$", "er", hw))))
    norm_vw = re.sub(r"our$", "or", re.sub(r"ise$", "ize", re.sub(r"yse$", "yze", re.sub(r"re$", "er", vw))))
    if norm_hw == norm_vw:
        return True
    # Require explicit regional/spelling label if different base spelling, and small edit distance
    lbl_low = (label_en or "").lower()
    has_explicit_dialect = any(t in lbl_low for t in ("british", "american", "uk", "us", "australian", "canadian", "spelling", "regional"))
    if not has_explicit_dialect and lbl_low in ("", "alt. form", "alternative form", "dialectal", "nonstandard form"):
        # Reject unrelated distinct words sharing only a few letters (e.g. strain/sprain for spring)
        if abs(len(hw) - len(vw)) > 1:
            return False
        # Compute simple Levenshtein distance
        prev = list(range(len(vw) + 1))
        for i, ch1 in enumerate(hw, start=1):
            cur = [i]
            for j, ch2 in enumerate(vw, start=1):
                cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (0 if ch1 == ch2 else 1)))
            prev = cur
        if prev[-1] > 1:
            return False
    return True


def _strip_bad_sense_ar_tokens(headword: str, ar_text: str) -> str:
    bad_set = BAD_SENSE_AR_BY_HEADWORD.get((headword or "").strip().lower())
    if not bad_set or not ar_text:
        return ar_text
    kept = []
    for part in re.split(r"[؛;]", ar_text):
        p = part.strip()
        if not p:
            continue
        p_norm = re.sub(r"[\u064B-\u065F\u0670]", "", p)
        if p_norm in bad_set:
            continue
        kept.append(p)
    return "؛ ".join(kept)


class LocalRoundTripTranslator:
    """
    Translates English sense definitions / idiom explanations / examples into Arabic using:
      1) Verified manual overrides (manual_ar_overrides.json, CC0-1.0)
      2) Optional free open Hugging Face model `Helsinki-NLP/opus-mt-tc-big-en-ar` (CC-BY-4.0)
         when `transformers` + `sentencepiece` are installed in CI
      3) Fallback offline OPUS-MT (`argostranslate`, MIT)
    Verifies every MT output via AR->EN round-trip semantic + script check and labels MT outputs.
    """

    HF_EN_AR_MODEL = "Helsinki-NLP/opus-mt-en-ar"  # Primary free open EN->AR (Apache-2.0)
    HF_EN_AR_FALLBACK_MODELS = (
        "Helsinki-NLP/opus-mt-tc-big-en-ar",  # Higher-capacity EN->AR (CC-BY-4.0)
    )

    def __init__(
        self,
        enable_mt: bool = True,
        cache_path: str = "",
        wall_budget_seconds: float = DEFAULT_MT_WALL_SECONDS,
    ):
        self.available = False
        self.backend_name = "none"
        self.en_to_ar = None
        self.ar_to_en = None
        self.hf_tok = None
        self.hf_model = None
        self.cache = {}
        self.cache_path = cache_path or ""
        self.wall_budget_seconds = float(wall_budget_seconds or 0.0)
        self.start_time = time.monotonic()
        self.budget_exhausted = False
        self._dirty_writes = 0
        self.cache_loaded = 0
        self.cache_saved = 0
        self.cache_hits = 0
        self.mt_attempted = 0
        self.translated_ok = 0
        self.rejected_round_trip = 0
        self.last_used_mt = False
        self._load_cache()
        if enable_mt:
            self._init_hf_opus_big()
            self._init_argos()
        # Reset start_time after model downloads/loads so download time never eats into MT budget
        self.start_time = time.monotonic()

    def reset_budget_timer(self):
        self.start_time = time.monotonic()
        self.budget_exhausted = False

    def get_stats(self, mt_filled_senses: int = 0, mt_idioms_used: int = 0) -> dict:
        elapsed = round(max(0.0, time.monotonic() - self.start_time), 1)
        return {
            "backend": self.backend_name,
            "wall_budget_seconds": self.wall_budget_seconds,
            "elapsed_seconds": elapsed,
            "cache_loaded": self.cache_loaded,
            "cache_saved": len(self.cache),
            "cache_writes_flushed": self.cache_saved,
            "cache_hits": self.cache_hits,
            "mt_attempted": self.mt_attempted,
            "mt_translated_ok": self.translated_ok,
            "mt_filled_senses": mt_filled_senses,
            "mt_idioms_used": mt_idioms_used,
            "mt_rejected_round_trip": self.rejected_round_trip,
            "budget_exhausted": bool(self.budget_exhausted),
        }

    def _init_hf_opus_big(self):
        if os.environ.get("ALMAKHZANJI_DISABLE_HF_MT", "") == "1":
            return
        env_model = (os.environ.get("ALMAKHZANJI_HF_EN_AR_MODEL") or "").strip()
        candidates = []
        if env_model:
            candidates.append(env_model)
        for m in (self.HF_EN_AR_MODEL,) + self.HF_EN_AR_FALLBACK_MODELS:
            if m not in candidates:
                candidates.append(m)
        try:
            from transformers import AutoModelForSeq2SeqLM, AutoTokenizer
        except Exception as exc:
            print(f"[mt] transformers unavailable ({exc}); will use Argos OPUS-MT if installed.")
            return
        for model_id in candidates:
            try:
                print(f"[mt] Loading {model_id} for EN->AR machine translation...")
                self.hf_tok = AutoTokenizer.from_pretrained(model_id)
                self.hf_model = AutoModelForSeq2SeqLM.from_pretrained(model_id)
                self.hf_model.eval()
                self.available = True
                self.backend_name = model_id.split("/")[-1]
                print(f"[mt] Loaded {model_id} successfully.")
                return
            except Exception as exc:
                self.hf_tok = None
                self.hf_model = None
                print(f"[mt] HF {model_id} unavailable ({exc}); trying fallback.")
        print("[mt] No HF OPUS-MT model available; will use Argos OPUS-MT if installed.")

    def _load_cache(self):
        if not self.cache_path or not os.path.exists(self.cache_path):
            return
        try:
            opener = gzip.open if self.cache_path.endswith(".gz") else open
            with opener(self.cache_path, "rt", encoding="utf-8") as fh:
                data = json.load(fh)
            if isinstance(data, dict):
                self.cache = data
                self.cache_loaded = len(self.cache)
                print(f"[mt] Loaded {len(self.cache):,} cached round-trip MT entries from {self.cache_path}")
        except Exception as exc:
            print(f"[mt] Ignoring unreadable MT cache ({exc})")

    def save_cache(self):
        if not self.cache_path or self._dirty_writes == 0:
            return
        try:
            os.makedirs(os.path.dirname(os.path.abspath(self.cache_path)), exist_ok=True)
            tmp_path = self.cache_path + ".tmp"
            opener = gzip.open if self.cache_path.endswith(".gz") else open
            with opener(tmp_path, "wt", encoding="utf-8") as fh:
                json.dump(self.cache, fh, ensure_ascii=False, separators=(",", ":"))
            os.replace(tmp_path, self.cache_path)
            self.cache_saved += self._dirty_writes
            self._dirty_writes = 0
            print(f"[mt] Saved MT cache: {len(self.cache):,} total entries -> {self.cache_path}", flush=True)
        except Exception as exc:
            print(f"[mt] Warning: failed to save MT cache ({exc})")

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
                    if self.backend_name == "none":
                        self.backend_name = "argos-opus-mt"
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

    def _within_budget(self) -> bool:
        if self.wall_budget_seconds <= 0:
            return True
        if (time.monotonic() - self.start_time) > self.wall_budget_seconds:
            self.budget_exhausted = True
            return False
        return True

    def _run_en_to_ar(self, src: str) -> str:
        if self.hf_model is not None and self.hf_tok is not None:
            import torch
            with torch.no_grad():
                enc = self.hf_tok([src], return_tensors="pt", truncation=True, max_length=128)
                # Greedy decoding (num_beams=1) on CPU is ~2-3x faster so CI finishes more senses in budget
                gen = self.hf_model.generate(**enc, max_new_tokens=96, num_beams=1)
                return clean_text(self.hf_tok.batch_decode(gen, skip_special_tokens=True)[0], 180)
        if self.en_to_ar is not None:
            return clean_text(self.en_to_ar.translate(src), 180)
        return ""

    def translate_definition_verified(
        self,
        definition_en: str,
        domain_hint: str = "",
        headword: str = "",
        pos_hint: str = "",
    ) -> str:
        """
        Translates an English sense definition or example sentence into Arabic:
        1) Checks manual_ar_overrides.json first (no MT flag).
        2) Checks domain glossary.
        3) Uses HF opus-mt-tc-big-en-ar (CC-BY-4.0) or Argos OPUS-MT (MIT) with AR->EN verification.
        """
        self.last_used_mt = False
        src = clean_text(definition_en, 180)
        if not src:
            return ""
        low_src = src.strip().lower().rstrip(".")
        if low_src in EXACT_EN_TO_AR_OVERRIDES:
            return isolate_bidi_latin(EXACT_EN_TO_AR_OVERRIDES[low_src])
        cache_key = f"{domain_hint}|{pos_hint}|{src}"
        if cache_key in self.cache:
            cached = self.cache[cache_key]
            val = cached.get("exp", "") if isinstance(cached, dict) else str(cached or "")
            self.cache_hits += 1
            if val:
                self.last_used_mt = True
            return val
        legacy_key = f"{domain_hint}|{src}"
        if legacy_key in self.cache:
            cached = self.cache[legacy_key]
            val = cached.get("exp", "") if isinstance(cached, dict) else str(cached or "")
            self.cache_hits += 1
            if val:
                self.last_used_mt = True
            return val
        if domain_hint and domain_hint in DOMAIN_GLOSSARY:
            if low_src in DOMAIN_GLOSSARY[domain_hint]:
                val = isolate_bidi_latin(DOMAIN_GLOSSARY[domain_hint][low_src])
                self.cache[cache_key] = val
                return val
        if not self.available or not self._within_budget():
            return ""
        self.mt_attempted += 1
        try:
            # Provide headword/POS context for ultra-short definitions where MT lacks context.
            src_words = src.split()
            use_ctx_prefix = bool(headword and pos_hint and len(src_words) <= 3 and not src.endswith("."))
            mt_input = f"{headword} ({pos_hint}): {src}" if use_ctx_prefix else src
            cand_ar = self._run_en_to_ar(mt_input)
            if use_ctx_prefix and cand_ar and ":" in cand_ar:
                after_colon = cand_ar.split(":", 1)[1].strip()
                if after_colon and has_arabic(after_colon):
                    cand_ar = after_colon
            if not cand_ar or not has_arabic(cand_ar):
                self.cache[cache_key] = ""
                self._dirty_writes += 1
                self.rejected_round_trip += 1
                return ""
            if self.ar_to_en is not None:
                back_en = clean_text(self.ar_to_en.translate(cand_ar), 180)
                if not self.verify_round_trip(src, cand_ar, back_en):
                    self.cache[cache_key] = ""
                    self._dirty_writes += 1
                    self.rejected_round_trip += 1
                    return ""
            elif not is_clean_arabic_explanation(cand_ar, max_words=32):
                self.cache[cache_key] = ""
                self._dirty_writes += 1
                self.rejected_round_trip += 1
                return ""
            diac = isolate_bidi_latin(selective_diacritize_arabic(cand_ar))
            self.cache[cache_key] = diac
            self._dirty_writes += 1
            self.translated_ok += 1
            self.last_used_mt = True
            if self._dirty_writes >= 100:
                self.save_cache()
            return diac
        except Exception:
            self.cache[cache_key] = ""
            self._dirty_writes += 1
            self.rejected_round_trip += 1
            return ""

    def translate_definition_and_gloss_verified(
        self,
        definition_en: str,
        domain_hint: str = "",
        headword: str = "",
        pos_hint: str = "",
    ) -> tuple:
        """
        Returns `(verified_exp_ar, concise_verified_ar_gloss)` using manual overrides or cached/live MT.
        Never forces unverified or dirty text into `concise_verified_ar_gloss`.
        """
        exp_ar = self.translate_definition_verified(
            definition_en,
            domain_hint=domain_hint,
            headword=headword,
            pos_hint=pos_hint,
        )
        gloss_ar = _extract_concise_arabic_gloss(exp_ar) if exp_ar else ""
        if not gloss_ar and self.available:
            # Retry shorter primary clause (e.g. before ';') when full sentence fails or exceeds max words
            primary = re.split(r"[;:\n]+", (definition_en or "").strip())[0].strip()
            if primary and primary != (definition_en or "").strip() and len(primary.split()) >= 2:
                clause_exp = self.translate_definition_verified(primary, domain_hint=domain_hint)
                if clause_exp:
                    if not exp_ar:
                        exp_ar = clause_exp
                    gloss_ar = _extract_concise_arabic_gloss(clause_exp)
        return exp_ar, gloss_ar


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


def _build_ar_verb_forms_from_kaikki(voc_word: str, inflections: list, short_en_list: list) -> list:
    if not inflections and voc_word not in CURATED_ARABIC_VERBS:
        return []
    if voc_word in CURATED_ARABIC_VERBS:
        return [dict(vf) for vf in CURATED_ARABIC_VERBS[voc_word].get("verbForms") or []]
    primary_en = short_en_list[0] if short_en_list else ""
    out = [{"name": "Past", "nameAr": "الماضي", "form": voc_word, "meaning": primary_en, "tense": "Past simple", "ex": "", "exAr": ""}]
    buckets = {}
    for fw, flbl in inflections:
        fl = flbl.lower()
        if ("imperfect" in fl or "non-past" in fl or "present" in fl) and "Present" not in buckets:
            buckets["Present"] = ("المضارع", fw, primary_en, "Present simple")
        elif "imperative" in fl and "Imperative" not in buckets:
            buckets["Imperative"] = ("الأمر", fw, primary_en, "Imperative")
        elif ("verbal-noun" in fl or "vn" in fl or "masdar" in fl) and "Masdar" not in buckets:
            buckets["Masdar"] = ("المصدر", fw, primary_en, "Verbal Noun")
        elif "active" in fl and "participle" in fl and "Active participle" not in buckets:
            buckets["Active participle"] = ("اسم الفاعل", fw, primary_en, "Participle")
        elif "passive" in fl and "participle" in fl and "Passive participle" not in buckets:
            buckets["Passive participle"] = ("اسم المفعول", fw, primary_en, "Participle")
    for name, (name_ar, form_w, meaning, tense) in buckets.items():
        out.append({"name": name, "nameAr": name_ar, "form": form_w, "meaning": meaning, "tense": tense, "ex": "", "exAr": ""})
    return out


def apply_curated_arabic_verbs(words_map: dict, reverse_ar: dict):
    """Ensures curated core Arabic verbs (`أَكَلَ`, `كَتَبَ`, `ذَهَبَ`) and their common inflections resolve cleanly."""
    for lemma_voc, spec in CURATED_ARABIC_VERBS.items():
        l_key = f"ar:{lemma_voc}"
        senses_copy = [dict(s) for s in spec["senses"]]
        entry = words_map.get(l_key)
        if entry is None:
            entry = {
                "word": lemma_voc,
                "lang": "ar",
                "rank": spec["rank"],
                "senses": senses_copy,
            }
            words_map[l_key] = entry
        else:
            existing_defs = {(s.get("def") or "").lower() for s in (entry.get("senses") or [])}
            cleaned_existing = [
                s for s in (entry.get("senses") or [])
                if sanitize_arabic_entry_english_gloss(s.get("def") or "")
            ]
            for cs in senses_copy:
                if cs["def"].lower() not in existing_defs:
                    cleaned_existing.insert(0, cs)
            entry["senses"] = cleaned_existing[:MAX_SENSES_PER_WORD]
            entry["rank"] = min(entry.get("rank", 100000), spec["rank"])
        entry["shortEn"] = list(spec["shortEn"])
        entry["verbForms"] = [dict(vf) for vf in spec["verbForms"]]
        entry.pop("inflectionOf", None)

        norm_lemma = normalize_arabic_key(lemma_voc)
        for en_eq in spec["shortEn"]:
            en_l = en_eq.split()[0].lower()
            bucket = reverse_ar[(norm_lemma, lemma_voc)]
            bucket.setdefault(en_l, {"en": en_l, "pos": "verb", "def": senses_copy[0]["def"], "rank": spec["rank"], "src": "curated"})

        for voc_form, bare_var, lbl_en, lbl_ar, form_gloss in spec["inflections"]:
            for lookup_form in dict.fromkeys((voc_form, bare_var)):
                if not lookup_form or normalize_arabic_key(lookup_form) == norm_lemma and lookup_form == lemma_voc:
                    continue
                f_key = f"ar:{lookup_form}"
                f_entry = words_map.get(f_key)
                if f_entry is None or f_entry.get("inflectionOf"):
                    words_map[f_key] = {
                        "word": lookup_form,
                        "lang": "ar",
                        "rank": spec["rank"] + 50,
                        "inflectionOf": {
                            "base": lemma_voc,
                            "label": lbl_en,
                            "labelAr": lbl_ar,
                            "pos": "verb",
                            "voc": voc_form,
                        },
                        "shortEn": list(spec["shortEn"]),
                        "senses": [
                            {"pos": "verb", "def": f"{form_gloss} ({lemma_voc})", "ar": voc_form},
                            *[dict(cs) for cs in senses_copy[:2]],
                        ],
                    }
                nf = normalize_arabic_key(lookup_form)
                if nf:
                    fbucket = reverse_ar[(nf, voc_form)]
                    for en_eq in spec["shortEn"][:2]:
                        en_l = en_eq.split()[0].lower()
                        fbucket.setdefault(en_l, {"en": en_l, "pos": "verb", "def": senses_copy[0]["def"], "rank": spec["rank"] + 100, "src": "curated"})


def process_kaikki_arabic(gz_path: str, freq_ranks: dict, words_map: dict, reverse_ar: dict) -> tuple:
    """
    Streams Kaikki Arabic dump, preserving EVERY Arabic headword that has >= 1 clean English gloss,
    extracting Wiktionary vocalized canonical headwords, clean Arabic form-of links (never raw IPA/romanization),
    plurals, and structured Arabic verb conjugation tables.
    Returns `(kaikki_ar_en_to_ar, voc_gloss_profiles)`.
    """
    kaikki_ar_en_to_ar = defaultdict(list)
    voc_gloss_profiles = defaultdict(lambda: {"pos": set(), "tokens": set(), "pairs": set()})
    if not gz_path or not os.path.exists(gz_path):
        return kaikki_ar_en_to_ar, voc_gloss_profiles
    print("[kaikki-ar] Streaming Arabic Wiktionary dump...")
    line_count = 0
    kept_ar_entries = 0
    kept_conj_forms = 0
    deferred_ar_form_links = []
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
            if pos in SYMBOL_OR_JUNK_POS:
                continue
            npos = normalize_pos_tag(pos)

            voc_word, inflections = _extract_kaikki_ar_canonical_and_inflections(obj, raw_word)
            norm_ar = normalize_arabic_key(voc_word)
            if not norm_ar:
                continue

            ar_senses = []
            entry_en_candidates = []
            all_sense_glosses = []
            form_of_meta = None
            for s in (obj.get("senses") or [])[:24]:
                s_tags = {str(t).lower() for t in (s.get("tags") or [])}
                if s_tags & {"archaic", "obsolete", "misspelling"}:
                    continue
                glosses = s.get("glosses") or s.get("raw_glosses") or []
                if not glosses:
                    continue
                raw_g0 = clean_text(glosses[0], 220)
                is_ar_fo, fo_base, fo_voc, fo_lbl_en, fo_lbl_ar = extract_arabic_form_of_info(raw_g0, s)
                if is_ar_fo and fo_base:
                    if form_of_meta is None:
                        form_of_meta = {
                            "base": fo_base,
                            "voc": fo_voc or voc_word,
                            "label": fo_lbl_en,
                            "labelAr": fo_lbl_ar,
                            "pos": npos or pos,
                        }
                    continue
                eng_gloss = sanitize_arabic_entry_english_gloss(raw_g0)
                if not eng_gloss or has_ellipsis_truncation(eng_gloss):
                    continue
                all_sense_glosses.append(eng_gloss)
                ar_senses.append({"pos": pos, "def": eng_gloss, "ar": voc_word})
                if has_diacritics(voc_word):
                    _record_voc_profile(voc_gloss_profiles, voc_word, npos, eng_gloss)

                # Reverse index & EN<-AR mapping
                for cand, en_key in _extract_en_lemmas_from_gloss(eng_gloss):
                    rank = freq_ranks.get(en_key, 999999)
                    entry_en_candidates.append((cand, en_key, rank, eng_gloss))
                    if has_diacritics(voc_word):
                        _record_voc_profile(voc_gloss_profiles, voc_word, npos, eng_gloss, en_key)
                    bucket = reverse_ar[(norm_ar, voc_word)]
                    if cand not in bucket and len(bucket) < MAX_REVERSE_MATCHES:
                        bucket[cand] = {
                            "en": cand,
                            "pos": pos,
                            "def": eng_gloss,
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

            if not ar_senses and form_of_meta is not None:
                key = f"ar:{voc_word}"
                if key not in words_map:
                    deferred_ar_form_links.append((key, voc_word, form_of_meta))
                continue

            if ar_senses:
                kept_ar_entries += 1
                key = f"ar:{voc_word}"
                best_rank = min((x[2] for x in entry_en_candidates), default=100000)

                short_en = []
                for cand, _ek, _r, _g in sorted(entry_en_candidates, key=lambda x: (x[2], len(x[0]))):
                    c_clean = cand.strip()
                    if c_clean and len(c_clean.split()) <= 4 and c_clean.lower() not in {x.lower() for x in short_en}:
                        short_en.append(c_clean)
                        if len(short_en) >= 6:
                            break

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
                            if is_freq_verb and nf and f"ar:{fw}" not in words_map:
                                f_lbl_en, f_lbl_ar = map_arabic_grammatical_label(flbl)
                                deferred_ar_form_links.append((
                                    f"ar:{fw}",
                                    fw,
                                    {"base": voc_word, "voc": fw, "label": f_lbl_en, "labelAr": f_lbl_ar, "pos": "verb"},
                                ))

                verb_forms_payload = _build_ar_verb_forms_from_kaikki(voc_word, inflections, short_en) if npos == "verb" else []
                existing = words_map.get(key)
                if existing is None:
                    new_w = {
                        "word": voc_word,
                        "lang": "ar",
                        "rank": min(100000, best_rank),
                        "senses": ar_senses[:MAX_SENSES_PER_WORD],
                    }
                    if short_en:
                        new_w["shortEn"] = short_en
                    if structured_ar_forms:
                        new_w["forms"] = structured_ar_forms
                    if verb_forms_payload:
                        new_w["verbForms"] = verb_forms_payload
                    words_map[key] = new_w
                else:
                    if best_rank < existing.get("rank", 100000):
                        existing["rank"] = best_rank
                    if short_en and not existing.get("shortEn"):
                        existing["shortEn"] = short_en
                    if verb_forms_payload and not existing.get("verbForms"):
                        existing["verbForms"] = verb_forms_payload
                    for ps in ar_senses:
                        if len(existing["senses"]) < MAX_SENSES_PER_WORD:
                            existing["senses"].append(ps)
                    if structured_ar_forms and not existing.get("forms"):
                        existing["forms"] = structured_ar_forms

    # Resolve deferred Arabic form-of links cleanly onto their base Arabic lemmas (no raw Wiktionary text)
    ar_by_norm = {}
    for k, w_obj in words_map.items():
        if (w_obj.get("lang") or "") == "ar" and not w_obj.get("inflectionOf"):
            nk = normalize_arabic_key(w_obj.get("word") or "")
            if nk and nk not in ar_by_norm:
                ar_by_norm[nk] = w_obj
    for f_key, voc_form, f_meta in deferred_ar_form_links:
        if f_key in words_map:
            continue
        base_str = f_meta["base"]
        base_entry = words_map.get(f"ar:{base_str}") or ar_by_norm.get(normalize_arabic_key(base_str))
        if not base_entry:
            continue
        resolved_base = base_entry.get("word") or base_str
        base_short = list(base_entry.get("shortEn") or [])
        base_senses = []
        for bs in (base_entry.get("senses") or []):
            bd = (bs.get("def") or "").strip()
            if (
                not bd
                or is_raw_inflection_leak(bd)
                or has_ellipsis_truncation(bd)
                or extract_arabic_form_of_info(bd)[0]
            ):
                continue
            base_senses.append(dict(bs))
            if len(base_senses) >= 3:
                break
        if not base_senses and not base_short:
            continue
        words_map[f_key] = {
            "word": voc_form,
            "lang": "ar",
            "rank": min(100000, base_entry.get("rank", 50000) + 120),
            "inflectionOf": {
                "base": resolved_base,
                "label": f_meta["label"],
                "labelAr": f_meta["labelAr"],
                "pos": f_meta["pos"],
                "voc": f_meta["voc"],
            },
            **({"shortEn": base_short} if base_short else {}),
            "senses": base_senses,
        }

    print(
        f"[kaikki-ar] Finished: kept {kept_ar_entries:,} Arabic headwords "
        f"(vocalized conjugation/plural forms={kept_conj_forms:,}, ar_inflections={len(deferred_ar_form_links):,})"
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
                raw_g0 = clean_text(glosses[0], 200)
                if not raw_g0:
                    continue
                is_ar_fo, fo_base, _fo_voc, _fo_lbl_en, _fo_lbl_ar = extract_arabic_form_of_info(raw_g0, s)
                if is_ar_fo and fo_base:
                    continue
                eng_gloss = sanitize_arabic_entry_english_gloss(raw_g0)
                if not eng_gloss or is_raw_inflection_leak(eng_gloss) or has_ellipsis_truncation(eng_gloss):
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
                            "def": f"[egyptian] {eng_gloss}",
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
    folded_phrasal_forms = []   # (base_phrase, form_str, label)
    deferred_variant_chips = [] # (target_base, variant_word, label_en, label_ar)
    deferred_related_terms = [] # dict with term, ar, def, defAr, ex, exAr, badge, badgeAr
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

            raw_word = (obj.get("word") or "").strip()
            word = normalize_numbered_headword(raw_word)
            if not word or len(word) > 72:
                continue
            if word != raw_word:
                counters["merged_numbered_duplicates"] += 1
            lower = word.lower()
            if not re.match(r"^[a-zA-Z][a-zA-Z0-9' .-]*$", word):
                continue

            pos = normalize_pos_tag((obj.get("pos") or "word").strip().lower())
            npos = pos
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

            # Drop proper nouns / symbols / taxonomic names (unconditionally drop symbol/character/letter/punct)
            raw_pos_orig = (obj.get("pos") or "word").strip().lower()
            if raw_pos_orig in SYMBOL_OR_JUNK_POS or (raw_pos_orig in PROPER_NOUN_POS and lower not in COMMON_FIRST_NAMES_SET):
                counters["removed_proper_nouns"] += 1
                continue

            all_entry_tags = {str(t).lower() for t in (obj.get("tags") or [])}
            rank = freq_ranks.get(lower, 999999)
            is_protected_vocab = (lower in TOP_180_PROTECTED_LEMMAS) or (lower in GOLDEN_VERBS_SET) or (rank <= 50_000)
            if all_entry_tags & {"taxonomic", "translingual", "obsolete", "misspelling"}:
                if not is_protected_vocab and rank > 15_000:
                    counters["removed_rare_taxonomic_words"] += 1
                    continue

            # Extract Arabic translations from Kaikki EN
            tr_by_sense = extract_arabic_glosses(obj)
            all_tr_flat = []
            for lst in tr_by_sense.values():
                for w in lst:
                    if w not in all_tr_flat:
                        all_tr_flat.append(w)

            in_top_60k = rank <= MAX_TOP_FREQ_WORDS
            has_wikt_ar = bool(all_tr_flat) or (lower in kaikki_ar_words)
            has_omwn_ar = lower in omwn_en_words
            is_multiword = " " in word

            # Quick targeting gate for single words (keep top 60k OR has Arabic in Wikt/OMWN/Tatoeba OR golden)
            if not is_multiword:
                if not (in_top_60k or has_wikt_ar or has_omwn_ar or lower in GOLDEN_VERBS_SET or lower in TOP_180_PROTECTED_LEMMAS or lower in COMMON_FIRST_NAMES_SET or lower in tatoeba_en_to_ar):
                    counters["removed_untargeted_words"] += 1
                    continue

            # Extract clean phonemic IPA (Part A12: strip brackets `[...]` & aspiration `ʰ`)
            us_ipa = ""
            uk_ipa = ""
            for snd in obj.get("sounds") or []:
                raw_ipa = (snd.get("ipa") or "").strip()
                if not raw_ipa:
                    continue
                tags = {t.lower() for t in (snd.get("tags") or [])}
                is_narrow_bracket = raw_ipa.startswith("[") and raw_ipa.endswith("]")
                ipa = clean_ipa_phonemic(raw_ipa)
                if not ipa:
                    continue
                if "us" in tags or "general-american" in tags:
                    if not us_ipa or (not is_narrow_bracket and "[" in str(snd.get("ipa", ""))):
                        us_ipa = ipa
                elif "uk" in tags or "received-pronunciation" in tags:
                    if not uk_ipa or not is_narrow_bracket:
                        uk_ipa = ipa
                elif not us_ipa and not is_narrow_bracket:
                    us_ipa = ipa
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
            alt_form_only_count = 0
            total_gloss_senses = 0
            has_any_form_of_sense = False
            first_fo_base = ""
            first_fo_label = ""
            # Check upfront if this entry carries real own non-form-of senses
            has_own_non_fo_senses = any(
                not extract_form_of_info(clean_text((s.get("glosses") or s.get("raw_glosses") or [""])[0], 180), s)[0]
                for s in senses_raw[:80]
                if (s.get("glosses") or s.get("raw_glosses") or [])
            )

            for s in senses_raw[:80]:
                glosses = s.get("glosses") or s.get("raw_glosses") or []
                if not glosses:
                    continue
                raw_eng_def = clean_text(glosses[0], 180)
                if not raw_eng_def:
                    continue
                total_gloss_senses += 1

                is_alt_only = bool(ALT_FORM_ONLY_GLOSS_RE.match(_strip_leading_paren_markers(raw_eng_def)))
                if is_alt_only:
                    alt_form_only_count += 1

                is_fo, fo_label, fo_base = extract_form_of_info(raw_eng_def, s)
                if is_fo and fo_base:
                    s_tags_fo = {str(t).lower() for t in (s.get("tags") or [])}
                    base_rank = freq_ranks.get(fo_base, 999999)
                    rejected_fo = is_dialectal_or_nonstandard_form_of(
                        raw_eng_def,
                        sense_obj=s,
                        entry_tags=all_entry_tags,
                        form_rank=rank,
                        base_rank=base_rank,
                        base_word=fo_base,
                        form_word=lower,
                    )
                    # Lemma Protection Rule:
                    # A protected lemma (top 50k with own senses, already having senses, or in TOP_180_PROTECTED_LEMMAS)
                    # MUST NEVER be replaced by an InflectedForm card pointing to a rarer/dialectal word.
                    existing_has_senses = bool((words_map.get(lower) or {}).get("senses"))
                    is_expected_irreg = (IRREGULAR_INFLECTED_TO_BASE.get(lower) == fo_base)
                    is_protected_own_lemma = (
                        not is_expected_irreg
                        and (
                            (rank <= 50_000 and (has_own_non_fo_senses or existing_has_senses))
                            or (lower in TOP_180_PROTECTED_LEMMAS and lower not in IRREGULAR_INFLECTED_TO_BASE)
                            or existing_has_senses
                        )
                    )
                    if is_protected_own_lemma or rejected_fo:
                        chip_en, chip_ar = detect_dialect_or_variant_chip(s_tags_fo | all_entry_tags, raw_eng_def)
                        if is_protected_own_lemma and fo_base != lower:
                            # Never attach Scots/rare dialect noise (e.g. "rin") onto standard lemmas like "run"
                            if fo_base not in {"rin"} and "scots" not in (s_tags_fo | all_entry_tags):
                                deferred_variant_chips.append((lower, fo_base, chip_en, chip_ar))
                            counters["blocked_lemma_hijacks"] += 1
                        elif fo_base != lower and (fo_base in TOP_180_PROTECTED_LEMMAS or base_rank <= 50_000):
                            if lower not in {"rin", "rins", "rinning", "rinned"} and "scots" not in (s_tags_fo | all_entry_tags):
                                deferred_variant_chips.append((fo_base, word, chip_en, chip_ar))
                            counters["folded_alt_form_variants"] += 1
                        continue

                    has_any_form_of_sense = True
                    mapped_lbl = map_word_form_tag(fo_label, pos) or fo_label
                    if not first_fo_base:
                        first_fo_base, first_fo_label = fo_base, mapped_lbl
                    form_of_count += 1
                    inflection_links.append({"base": fo_base, "label": mapped_lbl, "pos": pos})
                    continue

                s_tags_raw = [str(t) for t in (s.get("tags") or [])]
                s_tag_set_raw = {t.lower() for t in s_tags_raw}
                if is_taxonomic_or_noise_gloss(raw_eng_def, s_tag_set_raw, raw_pos_orig):
                    counters["removed_rare_archaic_senses"] += 1
                    continue

                # Part A2: Strip markers `(heading)`, `(sports)`, `(vulgar)`, `(of a zoology)` and map tags
                eng_def, normalized_s_tags = strip_definition_markers(raw_eng_def, s_tags_raw)
                if (
                    not eng_def
                    or has_ellipsis_truncation(eng_def)
                    or is_taxonomic_or_noise_gloss(eng_def, s_tag_set_raw, raw_pos_orig)
                    or extract_form_of_info(eng_def, None)[0]
                    or is_bare_inflected_sense_gloss(eng_def, lower)
                ):
                    counters["removed_rare_archaic_senses"] += 1
                    continue

                if not first_eng_def:
                    first_eng_def = eng_def
                all_entry_tags.update(s_tag_set_raw)
                if any(t in ("idiomatic", "idiom", "figurative", "phrasal") for t in s_tag_set_raw):
                    is_idiomatic_entry = True
                if "academic" in s_tag_set_raw and "AWL" not in entry_tags:
                    entry_tags.append("AWL")

                # 1) Match Kaikki EN translations by sense key or content-token overlap
                matched_ar = []
                single_sense_entry = len(senses_raw) <= 2
                def_low = eng_def.lower()
                raw_def_low = raw_eng_def.lower()
                for skey, slist in tr_by_sense.items():
                    if (not skey and (single_sense_entry or len(parsed_senses) == 0)) or (skey and (skey in def_low or skey in raw_def_low)):
                        for aw in slist:
                            clean_aw = filter_clean_arabic_gloss_parts(aw, max_items=1)
                            if clean_aw and clean_aw not in matched_ar:
                                matched_ar.append(clean_aw)
                if not matched_ar and tr_by_sense:
                    hw_toks = {lower}
                    def_toks = LocalRoundTripTranslator._content_tokens(eng_def) - hw_toks
                    if def_toks:
                        scored_keys = []
                        for skey, slist in tr_by_sense.items():
                            if not skey:
                                continue
                            stok = LocalRoundTripTranslator._content_tokens(skey) - hw_toks
                            if not stok:
                                continue
                            ov = len(def_toks & stok)
                            score = ov / max(1, min(len(def_toks), len(stok)))
                            # Strict sense matching: avoid copying a broad translation list onto unrelated senses
                            strict_match = (ov >= 2 and score >= 0.45) or (len(stok) <= 2 and ov == len(stok) and score >= 0.5)
                            if strict_match:
                                scored_keys.append((score, ov, slist))
                        scored_keys.sort(key=lambda x: (-x[0], -x[1]))
                        for _sc, _ov, slist in scored_keys[:1]:
                            for aw in slist:
                                clean_aw = filter_clean_arabic_gloss_parts(aw, max_items=1)
                                if clean_aw and clean_aw not in matched_ar:
                                    matched_ar.append(clean_aw)

                # 2) Strictly ONLY copy whole-headword OMWN/Kaikki-AR hints for monosemous (<=2 sense) entries;
                #    polysemous words are matched sense-by-sense in enrich_with_wordnet_and_omwn().
                if not matched_ar and single_sense_entry:
                    for aw in (omwn_en_pos_ar.get((lower, pos)) or omwn_en_pos_ar.get((lower, "*")) or [])[:4]:
                        clean_aw = filter_clean_arabic_gloss_parts(aw, max_items=1)
                        if clean_aw and clean_aw not in matched_ar:
                            matched_ar.append(clean_aw)
                if not matched_ar and single_sense_entry:
                    for aw in (kaikki_ar_en_to_ar.get((lower, pos)) or kaikki_ar_en_to_ar.get((lower, "*"), []))[:4]:
                        clean_aw = filter_clean_arabic_gloss_parts(aw, max_items=1)
                        if clean_aw and clean_aw not in matched_ar:
                            matched_ar.append(clean_aw)
                if not matched_ar and single_sense_entry and lower in tatoeba_en_to_ar and len(parsed_senses) == 0:
                    clean_aw = filter_clean_arabic_gloss_parts(tatoeba_en_to_ar[lower], max_items=1)
                    if clean_aw:
                        matched_ar.append(clean_aw)

                ar_str = _strip_bad_sense_ar_tokens(lower, filter_clean_arabic_gloss_parts("؛ ".join(matched_ar[:4]), max_items=4))
                if ar_str and not first_ar_meaning:
                    first_ar_meaning = ar_str

                # Part A5: Only accept verified non-template examples containing the headword/inflections + clean exAr
                examples = []
                examples_ar = []
                for ex_obj in (s.get("examples") or [])[:3]:
                    ex_txt = clean_text(ex_obj.get("text") or "", 125)
                    ex_tr = clean_text(ex_obj.get("translation") or "", 125)
                    if ex_txt and not has_ellipsis_truncation(ex_txt) and example_matches_word(ex_txt, lower):
                        examples.append(ex_txt)
                        clean_ex_tr = isolate_bidi_latin(ex_tr) if (ex_tr and is_clean_arabic_example(ex_tr)) else ""
                        if clean_ex_tr:
                            examples_ar.append(clean_ex_tr)
                        if not first_ex:
                            first_ex = ex_txt
                            if clean_ex_tr:
                                first_ex_ar = clean_ex_tr
                        break

                # Part A7: Clean synonyms & antonyms (<= 2 words, case-insensitive dedup, exclude headword & inflections)
                syns = clean_synonym_antonym_list(
                    [x.get("word") or "" for x in (s.get("synonyms") or [])[:10]],
                    headword=lower,
                )
                ants = clean_synonym_antonym_list(
                    [x.get("word") or "" for x in (s.get("antonyms") or [])[:10]],
                    headword=lower,
                )
                for x in syns:
                    if x.lower() not in {w.lower() for w in word_synonyms} and len(word_synonyms) < 12:
                        word_synonyms.append(x)
                for x in ants:
                    if x.lower() not in {w.lower() for w in word_antonyms} and len(word_antonyms) < 12:
                        word_antonyms.append(x)

                sense_dict = {"pos": pos, "def": eng_def, "_src_idx": len(parsed_senses)}
                if normalized_s_tags:
                    sense_dict["_tags"] = normalized_s_tags
                if s_tag_set_raw & RARE_OR_ARCHAIC_SENSE_TAGS:
                    sense_dict["rareOrArchaic"] = True
                if ar_str:
                    sense_dict["ar"] = ar_str
                    sense_dict["verified"] = True
                else:
                    sense_dict["verified"] = False
                if examples:
                    sense_dict["examples"] = examples[:MAX_EXAMPLES_PER_SENSE]
                    if examples_ar and len(examples_ar) == len(sense_dict["examples"]):
                        sense_dict["exAr"] = examples_ar[:MAX_EXAMPLES_PER_SENSE]
                if syns:
                    sense_dict["synonyms"] = syns
                if ants:
                    sense_dict["antonyms"] = ants
                parsed_senses.append(sense_dict)

                # Populate reverse Arabic index
                for aw in [p.strip() for p in ar_str.split("؛") if p.strip()]:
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
            is_pure_alt_form_entry = (not parsed_senses) and (alt_form_only_count > 0 or bool(all_entry_tags & {"alt-of", "alternative", "misspelling"})) and (lower not in IRREGULAR_INFLECTED_TO_BASE) and (lower not in TOP_180_PROTECTED_LEMMAS)
            if is_pure_alt_form_entry and not inflection_links:
                counters["removed_alt_form_entries"] += 1
                continue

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
                link_base = inflection_links[0]["base"]
                link_base_rank = freq_ranks.get(link_base, 999999)
                is_prot = (lower in TOP_180_PROTECTED_LEMMAS) and (lower not in IRREGULAR_INFLECTED_TO_BASE)
                existing_w = words_map.get(lower)
                if is_prot or (existing_w and existing_w.get("senses") and IRREGULAR_INFLECTED_TO_BASE.get(lower) != link_base):
                    continue
                if link_base_rank > rank and IRREGULAR_INFLECTED_TO_BASE.get(lower) != link_base:
                    continue
                w_entry = words_map.setdefault(
                    lower,
                    {"word": lower, "lang": "en", "rank": rank, "senses": []},
                )
                if us_ipa and "phonetic" not in w_entry:
                    w_entry["phonetic"] = us_ipa
                if uk_ipa and "ukIpa" not in w_entry:
                    w_entry["ukIpa"] = uk_ipa
                w_entry["inflectionOf"] = {
                    "base": link_base,
                    "label": inflection_links[0]["label"],
                    "pos": normalize_pos_tag(inflection_links[0]["pos"]),
                }
                w_entry.pop("forms", None)
                continue

            if not parsed_senses:
                continue

            # Identify whether this multiword entry is a true idiom/phrasal vs a related technical/noun term
            mw_kind = "idiom"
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
                    mw_kind = classify_multiword_term_vs_idiom(lower, pos, all_entry_tags, first_eng_def)
                    if not first_ex and lower in tatoeba_examples:
                        first_ex, first_ex_ar = tatoeba_examples[lower][0]
                    elif not first_ex_ar and first_ex and lower in tatoeba_examples:
                        for tex, tar in tatoeba_examples[lower]:
                            if tar:
                                first_ex_ar = tar
                                break
                    if mw_kind == "related_term":
                        if first_ar_meaning and has_arabic(first_ar_meaning) and is_clean_arabic_gloss(first_ar_meaning, max_words=10):
                            deferred_related_terms.append({
                                "term": word,
                                "ar": isolate_bidi_latin(first_ar_meaning),
                                "def": first_eng_def,
                                "defAr": "",
                                "ex": first_ex,
                                "exAr": isolate_bidi_latin(first_ex_ar) if first_ex_ar else "",
                                "badge": "Term",
                                "badgeAr": "مصطلح",
                            })
                            counters["routed_related_terms"] += 1
                    else:
                        cat = detect_idiom_category(lower, pos, list(all_entry_tags) + entry_tags, first_eng_def)
                        keep_as_idiom_or_phrasal = (
                            cat in ("IDIOM", "PHRASAL_VERB")
                            or is_idiomatic_entry
                            or lower in CURATED_ALL_IDIOM_KEYS
                            or (cat == "PHRASE" and pos in ("phrase", "prep_phrase", "interj"))
                        )
                        if keep_as_idiom_or_phrasal:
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
                                    "pos": pos,
                                    "tags": sorted(all_entry_tags),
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
            if (not is_multiword or (mw_kind == "idiom" and (is_idiomatic_entry or (has_wikt_ar and rank <= 45_000)))) and not is_noise_or_mnemonic_idiom(lower, first_eng_def, all_entry_tags, pos) and not is_useful_conversational_phrase(lower, pos, first_eng_def):
                # Strict 3-check external Tatoeba matching: never attach generic/mismatched examples
                used_exs = {e.lower() for s in parsed_senses for e in (s.get("examples") or [])}
                if lower in tatoeba_examples:
                    t_cands = [
                        (tex, tar) for tex, tar in tatoeba_examples[lower]
                        if not _has_mid_sentence_proper_name(tex)
                    ] + [
                        (tex, tar) for tex, tar in tatoeba_examples[lower]
                        if _has_mid_sentence_proper_name(tex)
                    ]
                    for ps in parsed_senses:
                        if ps.get("examples"):
                            continue
                        for tex, tar in t_cands:
                            tex_low = tex.strip().lower()
                            if tex_low in used_exs:
                                continue
                            if strict_example_matches_sense(
                                example_en=tex,
                                example_ar=tar,
                                headword=lower,
                                part_of_speech=ps.get("pos", pos),
                                eng_def=ps.get("def", ""),
                                ar_gloss=ps.get("ar", ""),
                                synonyms=ps.get("synonyms"),
                            ):
                                ps["examples"] = [tex]
                                used_exs.add(tex_low)
                                break
                            else:
                                counters["rejected_external_examples"] += 1

                related_forms = []
                structured_forms = []
                seen_form_keys = set()
                # Part A11: Never collect verb conjugation `forms` if word is itself an inflected verb entry
                is_known_inflected_head = lower in IRREGULAR_INFLECTED_TO_BASE or (has_any_form_of_sense and bool(inflection_links))
                if not is_known_inflected_head:
                    for frm in (obj.get("forms") or [])[:16]:
                        fw = (frm.get("form") or "").strip()
                        if not fw or len(fw) > 40:
                            continue
                        ftags = {str(t).lower() for t in (frm.get("tags") or [])}
                        # Reject dialect/nonstandard/archaic forms from polluting standard lemma forms
                        if ftags & {"dialectal", "scots", "obsolete", "archaic", "nonstandard", "misspelling", "regional"}:
                            continue
                        raw_label = ""
                        if "past" in ftags and "participle" in ftags:
                            raw_label = "pa. pple."
                        elif "past" in ftags:
                            raw_label = "pa. t."
                        elif "third-person" in ftags and "singular" in ftags:
                            raw_label = "3rd sg."
                        elif "present" in ftags and "participle" in ftags:
                            raw_label = "pres. pple."
                        elif "plural" in ftags:
                            raw_label = "pl."
                        elif "comparative" in ftags:
                            raw_label = "comp."
                        elif "superlative" in ftags:
                            raw_label = "sup."
                        form_label = map_word_form_tag(raw_label, pos)
                        if form_label and (fw.lower() != lower or form_label == "Past participle"):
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
                        w_entry["synonyms"] = word_synonyms[:12]
                    if word_antonyms:
                        w_entry["antonyms"] = word_antonyms[:12]
                    words_map[lower] = w_entry
                else:
                    if us_ipa and "phonetic" not in w_entry:
                        w_entry["phonetic"] = us_ipa
                    if uk_ipa and "ukIpa" not in w_entry:
                        w_entry["ukIpa"] = uk_ipa
                    if rank < w_entry.get("rank", 999999):
                        w_entry["rank"] = rank
                    if structured_forms and not w_entry.get("inflectionOf"):
                        cur_forms = w_entry.setdefault("forms", [])
                        cur_f_keys = {f"{x.get('form', '').lower()}|{x.get('label', '')}" for x in cur_forms}
                        for sf in structured_forms:
                            sfk = f"{sf['form'].lower()}|{sf['label']}"
                            if sfk not in cur_f_keys and len(cur_forms) < 8:
                                cur_f_keys.add(sfk)
                                cur_forms.append(sf)

                if lower in IRREGULAR_INFLECTED_TO_BASE and "inflectionOf" not in w_entry:
                    w_entry["inflectionOf"] = {
                        "base": IRREGULAR_INFLECTED_TO_BASE[lower],
                        "label": map_word_form_tag(first_fo_label, "verb") or "Past participle",
                        "pos": pos or "verb",
                    }
                    w_entry.pop("forms", None)
                elif w_entry.get("inflectionOf") and parsed_senses:
                    cur_base = (w_entry["inflectionOf"].get("base") or "").strip().lower()
                    cur_base_rank = freq_ranks.get(cur_base, 999999)
                    if IRREGULAR_INFLECTED_TO_BASE.get(lower) != cur_base and (
                        (lower in TOP_180_PROTECTED_LEMMAS and lower not in IRREGULAR_INFLECTED_TO_BASE)
                        or cur_base_rank > w_entry.get("rank", rank)
                    ):
                        w_entry.pop("inflectionOf", None)

                for ps in parsed_senses:
                    if len(w_entry["senses"]) < MAX_SENSES_PER_WORD:
                        w_entry["senses"].append(ps)

    # Fold collected multi-word inflections onto base phrasal verb entries
    for base_phr, form_phr, fo_lbl in folded_phrasal_forms:
        _attach_folded_form(base_phr, form_phr, map_word_form_tag(fo_lbl, "verb") or fo_lbl, idioms_map, words_map, counters)

    # Attach genuine dialect/alt-form variant chips onto target standard lemmas (never normal inflections or Scots 'rin')
    for target_base, var_word, lbl_en, lbl_ar in deferred_variant_chips:
        t_low = target_base.lower()
        v_low = var_word.strip().lower()
        if not v_low or not _is_plausible_dialect_variant(t_low, v_low, lbl_en):
            continue
        if IRREGULAR_INFLECTED_TO_BASE.get(v_low) == t_low:
            continue
        t_entry = words_map.get(t_low)
        if t_entry is not None and (t_entry.get("lang") or "en") == "en":
            inf_set = {(f.get("form") or "").strip().lower() for f in (t_entry.get("forms") or [])}
            if v_low in inf_set:
                continue
            v_list = t_entry.setdefault("variants", [])
            if not any(x.get("word", "").lower() == v_low for x in v_list) and len(v_list) < 8:
                v_list.append({"word": var_word, "labelEn": lbl_en, "labelAr": lbl_ar})

    # Attach classified multi-word related terms onto matching content headwords
    for rt in deferred_related_terms:
        toks = re.findall(r"[a-z]{3,}", (rt.get("term") or "").lower())
        attached = False
        for tok in toks:
            if tok in STOPWORDS_EN:
                continue
            t_entry = words_map.get(tok)
            if t_entry is not None and (t_entry.get("lang") or "en") == "en":
                rt_list = t_entry.setdefault("relatedTerms", [])
                if not any(x.get("term", "").lower() == rt["term"].lower() for x in rt_list) and len(rt_list) < 10:
                    rt_list.append(rt)
                attached = True
        if not attached and toks:
            pass

    print(
        f"[kaikki-en] Finished: {len(words_map):,} words, {len(idioms_map):,} idioms, "
        f"{len(reverse_ar):,} reverse AR forms | folded_phrasals={counters['folded_inflected_idioms']:,} | "
        f"blocked_lemma_hijacks={counters['blocked_lemma_hijacks']:,} | "
        f"related_terms={counters['routed_related_terms']:,}"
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
        if phrase in CURATED_ALL_IDIOM_KEYS:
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
    omwn_synset_hints = defaultdict(list)  # (en_lower, pos_full) -> [(def_tokens, ar_gloss_str)]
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
        ar_str = filter_clean_arabic_gloss_parts("؛ ".join(ar_list_clean[:4]), max_items=4)
        def_clean, _ = strip_definition_markers(definition or "")
        def_toks = LocalRoundTripTranslator._content_tokens(def_clean)
        if ar_str and def_toks:
            for en_l in eng_lemmas:
                if " " not in en_l and ASCII_WORD_RE.match(en_l):
                    omwn_synset_hints[(en_l, pos_full)].append((def_toks, ar_str))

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
                                "def": definition,
                                "rank": freq_ranks.get(en_l, 999999),
                                "src": "omwn",
                            }

        # Populate WordNet multi-word expressions into idioms_map or relatedTerms cleanly
        for en_l in eng_lemmas:
            if " " in en_l and ASCII_WORD_RE.match(en_l) and definition:
                mw_kind = classify_multiword_term_vs_idiom(en_l, pos_full, set(), definition)
                ex_txt = examples[0] if examples else ""
                ex_ar = ""
                if en_l in tatoeba_examples:
                    if not ex_txt:
                        ex_txt = tatoeba_examples[en_l][0][0]
                    ex_ar = tatoeba_examples[en_l][0][1]
                if mw_kind == "related_term":
                    clean_rt_ar = filter_clean_arabic_gloss_parts(ar_str, max_items=6) if ar_str else ""
                    if clean_rt_ar and has_arabic(clean_rt_ar):
                        rt_obj = {
                            "term": en_l,
                            "ar": isolate_bidi_latin(clean_rt_ar),
                            "def": def_clean or definition,
                            "defAr": "",
                            "ex": ex_txt,
                            "exAr": isolate_bidi_latin(ex_ar) if ex_ar else "",
                            "badge": "Term",
                            "badgeAr": "مصطلح",
                        }
                        for tok in re.findall(r"[a-z]{3,}", en_l.lower()):
                            if tok not in STOPWORDS_EN and tok in words_map and (words_map[tok].get("lang") or "en") == "en":
                                rtl = words_map[tok].setdefault("relatedTerms", [])
                                if not any(x.get("term", "").lower() == en_l for x in rtl) and len(rtl) < 10:
                                    rtl.append(rt_obj)
                    continue
                existing = idioms_map.get(en_l)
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
                        "def": def_clean or definition,
                        "defAr": "",
                        "ar": ar_str,
                        "ex": ex_txt,
                        "exAr": ex_ar,
                        "cat": "PHRASAL_VERB" if pos_full == "verb" else "PHRASE",
                        "pos": pos_full,
                        "rank": freq_ranks.get(en_l, 55_000 + len(idioms_map)),
                    }
            elif " " not in en_l and en_l in words_map:
                w_entry = words_map[en_l]
                if ants:
                    cur = w_entry.setdefault("antonyms", [])
                    for a in ants:
                        if a not in cur and len(cur) < 16:
                            cur.append(a)
                if (
                    def_clean
                    and len(w_entry["senses"]) < MAX_SENSES_PER_WORD
                    and not extract_form_of_info(def_clean, None)[0]
                    and not is_bare_inflected_sense_gloss(def_clean, en_l)
                ):
                    existing_defs = {s.get("def", "").lower() for s in w_entry["senses"]}
                    if def_clean.lower() not in existing_defs:
                        s_obj = {"pos": pos_full, "def": def_clean, "verified": bool(ar_str), "_src_idx": 1000 + len(w_entry["senses"])}
                        if ar_str:
                            s_obj["ar"] = ar_str
                        if examples:
                            s_obj["examples"] = examples[:MAX_EXAMPLES_PER_SENSE]
                        w_entry["senses"].append(s_obj)

    # Back-fill missing sense["ar"] strictly by best-matching OMWN synset definition overlap;
    # only fall back to flat headword lists for monosemous (<=2 sense) entries.
    filled_cross = 0
    for lower, w_entry in words_map.items():
        if (w_entry.get("lang") or "en") != "en":
            continue
        all_senses = w_entry.get("senses") or []
        single_sense = len(all_senses) <= 2
        for s in all_senses:
            if (s.get("ar") or "").strip():
                continue
            pos_full = normalize_pos_tag(s.get("pos") or "word")
            hw_toks = {lower}
            s_toks = LocalRoundTripTranslator._content_tokens(s.get("def") or "") - hw_toks
            best_syn_ar = ""
            best_score = 0.0
            for hint_toks, hint_ar in omwn_synset_hints.get((lower, pos_full), []):
                h_toks = set(hint_toks) - hw_toks
                if not s_toks or not h_toks:
                    continue
                ov = len(s_toks & h_toks)
                sc = ov / min(len(s_toks), len(h_toks)) + ov / len(s_toks | h_toks)
                strict_match = (ov >= 2 and sc >= 0.75) or (len(h_toks) <= 2 and ov == len(h_toks) and sc >= 0.9)
                if strict_match and sc > best_score:
                    best_score = sc
                    best_syn_ar = hint_ar
            if best_syn_ar:
                best_syn_ar = _strip_bad_sense_ar_tokens(lower, best_syn_ar)
            if best_syn_ar:
                s["ar"] = best_syn_ar
                s["verified"] = True
                filled_cross += 1
                continue
            if not single_sense:
                continue
            cands = (
                omwn_en_pos_ar.get((lower, pos_full))
                or omwn_en_pos_ar.get((lower, "*"))
                or kaikki_ar_en_to_ar.get((lower, pos_full))
                or kaikki_ar_en_to_ar.get((lower, "*"))
            )
            if cands:
                cleaned_ar = filter_clean_arabic_gloss_parts("؛ ".join(cands[:4]), max_items=4)
                if cleaned_ar:
                    s["ar"] = cleaned_ar
                    s["verified"] = True
                    filled_cross += 1
    print(f"[wordnet+omwn] Cross-filled Arabic on {filled_cross:,} additional senses")


# ==============================================================================
# Coverage Enrichment, Round-Trip Definition Translation & Strict Pruning
# ==============================================================================

def resolve_inflection_links_and_inherit_base(words_map: dict, reverse_ar: dict, freq_ranks: dict = None):
    """
    Part A4 & A11:
    1) Ensures every known inflected word (`caught` -> `catch`, `undertaken` -> `undertake`, etc.)
       has `inflectionOf` pointing to its base lemma and NO `forms` conjugation table.
    2) Removes any spurious `inflectionOf` hijacking protected/frequent words with their own senses.
    3) If an inflected word has no senses of its own, inherits the base lemma's top Arabic meanings
       and summary senses cleanly (without `"past participle of ..."` leaks) so it always resolves
       with real Arabic translations in both EN->AR and AR->EN.
    """
    freq_ranks = freq_ranks or {}
    for inf_w, base_w in IRREGULAR_INFLECTED_TO_BASE.items():
        if inf_w == base_w or base_w not in words_map:
            continue
        if inf_w not in words_map:
            base_entry = words_map[base_w]
            words_map[inf_w] = {
                "word": inf_w,
                "lang": "en",
                "rank": min(999999, base_entry.get("rank", 5000) + 200),
                "senses": [],
                "inflectionOf": {"base": base_w, "label": "Past participle", "pos": "verb"},
            }
        elif "inflectionOf" not in words_map[inf_w]:
            words_map[inf_w]["inflectionOf"] = {"base": base_w, "label": "Past participle", "pos": "verb"}

    for key, entry in list(words_map.items()):
        if (entry.get("lang") or "en") != "en":
            continue
        inf_meta = entry.get("inflectionOf")
        if not inf_meta:
            continue
        base_key = (inf_meta.get("base") or "").strip().lower()
        base_entry = words_map.get(base_key)
        rank = entry.get("rank", 999999)
        base_rank = base_entry.get("rank", freq_ranks.get(base_key, 999999)) if base_entry else freq_ranks.get(base_key, 999999)
        is_expected_irreg = (IRREGULAR_INFLECTED_TO_BASE.get(key) == base_key)
        if not is_expected_irreg and (
            (key in TOP_180_PROTECTED_LEMMAS and key not in IRREGULAR_INFLECTED_TO_BASE)
            or base_key in {"rin"}
            or (entry.get("senses") and (base_entry is None or base_rank > rank))
        ):
            entry.pop("inflectionOf", None)
            continue

        entry.pop("forms", None)  # Never attach conjugation forms onto an inflected form
        if not base_entry:
            continue
        if not entry.get("senses"):
            inherited = []
            for bs in (base_entry.get("senses") or [])[:3]:
                if (bs.get("ar") or "").strip():
                    inherited.append({
                        "pos": normalize_pos_tag(bs.get("pos") or "verb"),
                        "def": bs.get("def") or "",
                        "ar": bs["ar"],
                        "verified": True,
                        **({"expAr": bs["expAr"]} if bs.get("expAr") else {}),
                    })
            entry["senses"] = inherited


def apply_curated_core_words(words_map: dict, reverse_ar: dict, idioms_map: dict = None):
    """Applies verified core entries (18 golden verbs + eat, catch, caught, undertake, undertaken, human, be, have, do, bother, rock, slay)."""
    for idx_w, (w_key, meta) in enumerate(CURATED_CORE_WORDS.items(), start=1):
        entry = words_map.setdefault(w_key, {"word": w_key, "lang": "en", "rank": 200 + idx_w * 20, "senses": []})
        if meta.get("phonetic"):
            entry["phonetic"] = meta["phonetic"]
        if meta.get("ukIpa"):
            entry["ukIpa"] = meta["ukIpa"]
        if meta.get("inflectionOf"):
            entry["inflectionOf"] = dict(meta["inflectionOf"])
            entry.pop("forms", None)
        elif meta.get("forms"):
            # Prepend/merge curated forms cleanly so golden entries never lose canonical forms
            cur_forms = [dict(x) for x in meta["forms"]]
            seen_fk = {f"{x['form'].lower()}|{x['label']}" for x in cur_forms}
            for ef in (entry.get("forms") or []):
                mapped = map_word_form_tag(ef.get("label") or "", "verb")
                fw = (ef.get("form") or "").strip()
                if mapped and fw:
                    fk = f"{fw.lower()}|{mapped}"
                    if fk not in seen_fk and len(cur_forms) < 8:
                        seen_fk.add(fk)
                        cur_forms.append({"form": fw, "label": mapped})
            entry["forms"] = cur_forms
        if meta.get("variants"):
            v_list = entry.setdefault("variants", [])
            for v in meta["variants"]:
                if not any(x.get("word", "").lower() == v["word"].lower() for x in v_list) and len(v_list) < 8:
                    v_list.append(dict(v))
        if entry.get("variants"):
            e_forms_low = {(f.get("form") or "").strip().lower() for f in (entry.get("forms") or [])}
            cleaned_v = []
            seen_vw = set()
            for vr in entry["variants"]:
                vw = (vr.get("word") or "").strip()
                vw_l = vw.lower()
                lbl_l = (vr.get("labelEn") or vr.get("label") or "").strip().lower()
                if (
                    not vw
                    or vw_l == w_key
                    or vw_l in seen_vw
                    or vw_l in e_forms_low
                    or IRREGULAR_INFLECTED_TO_BASE.get(vw_l) == w_key
                    or not _is_plausible_dialect_variant(w_key, vw, lbl_l)
                ):
                    continue
                seen_vw.add(vw_l)
                cleaned_v.append(vr)
            if cleaned_v:
                entry["variants"] = cleaned_v[:8]
            else:
                entry.pop("variants", None)
        if meta.get("relatedTerms"):
            existing_rt = entry.get("relatedTerms") or []
            curated_rts = []
            curated_rt_keys = set()
            for rt in meta["relatedTerms"]:
                rt_copy = dict(rt)
                rt_copy["ar"] = isolate_bidi_latin(rt_copy.get("ar") or "")
                rt_copy["defAr"] = isolate_bidi_latin(rt_copy.get("defAr") or "")
                rt_copy["exAr"] = isolate_bidi_latin(rt_copy.get("exAr") or "")
                curated_rts.append(rt_copy)
                tk = (rt_copy.get("term") or "").strip().lower()
                if tk:
                    curated_rt_keys.add(tk)
                    if idioms_map is not None:
                        idioms_map.pop(tk, None)
            merged_rt = list(curated_rts)
            for rt in existing_rt:
                tk = (rt.get("term") or "").strip().lower()
                if tk and tk not in curated_rt_keys and len(merged_rt) < 12:
                    curated_rt_keys.add(tk)
                    merged_rt.append(rt)
            entry["relatedTerms"] = merged_rt[:12]
        if meta.get("synonyms"):
            entry["synonyms"] = clean_synonym_antonym_list(meta["synonyms"], w_key)
        if meta.get("antonyms"):
            entry["antonyms"] = clean_synonym_antonym_list(meta["antonyms"], w_key)
        # Prepend curated verified senses first, deduplicating against noisy duplicates
        new_senses = []
        new_defs_low = set()
        for idx_cs, cs in enumerate(meta["senses"]):
            s_copy = dict(cs)
            s_copy["verified"] = True
            s_copy["_src_idx"] = idx_cs
            new_senses.append(s_copy)
            new_defs_low.add((s_copy.get("def") or "").strip().lower())
            for aw in [p.strip() for p in cs["ar"].split("؛") if p.strip()]:
                nk = normalize_arabic_key(aw)
                if nk:
                    reverse_ar[(nk, aw)].setdefault(
                        w_key,
                        {"en": w_key, "pos": cs["pos"], "def": cs["def"][:120], "rank": entry.get("rank", 250), "src": "curated"},
                    )
        for old_s in (entry.get("senses") or []):
            od = (old_s.get("def") or "").strip().lower()
            if od and od not in new_defs_low:
                new_defs_low.add(od)
                old_s["_src_idx"] = max(int(old_s.get("_src_idx", 100)), len(meta["senses"]))
                new_senses.append(old_s)
        entry["senses"] = new_senses[:MAX_SENSES_PER_WORD]

    # Ensure core English function words (the, to, of, and, in, ...) always have verified Arabic senses
    for fw_idx, (fw_key, fw_senses) in enumerate(FUNCTION_WORDS_CORE.items(), start=1):
        fw_entry = words_map.setdefault(fw_key, {"word": fw_key, "lang": "en", "rank": min(100, fw_idx), "senses": []})
        existing_senses = fw_entry.get("senses") or []
        has_verified_ar = any((s.get("ar") or "").strip() and has_arabic(s.get("ar") or "") for s in existing_senses[:3])
        if not existing_senses or not has_verified_ar:
            curated_fw = []
            seen_fw_def = set()
            for idx_fs, fs in enumerate(fw_senses):
                f_copy = {
                    "pos": fs.get("pos") or "word",
                    "ar": isolate_bidi_latin(fs.get("ar") or ""),
                    "def": fs.get("def") or "",
                    "verified": True,
                    "_src_idx": idx_fs,
                }
                if fs.get("ex"):
                    f_copy["examples"] = [fs["ex"]]
                    if fs.get("exAr"):
                        f_copy["exAr"] = [isolate_bidi_latin(fs["exAr"])]
                curated_fw.append(f_copy)
                seen_fw_def.add((f_copy["def"]).strip().lower())
            for old_s in existing_senses:
                od = (old_s.get("def") or "").strip().lower()
                if od and od not in seen_fw_def and (old_s.get("ar") or "").strip():
                    seen_fw_def.add(od)
                    curated_fw.append(old_s)
            fw_entry["senses"] = curated_fw[:MAX_SENSES_PER_WORD]
        else:
            for s in existing_senses[:3]:
                if not (s.get("ar") or "").strip() and fw_senses:
                    s["ar"] = isolate_bidi_latin(fw_senses[0].get("ar") or "")
                    s["verified"] = True



def enrich_and_prune_coverage(
    words_map: dict,
    idioms_map: dict,
    translator: LocalRoundTripTranslator,
    tatoeba_examples: dict,
    counters: dict,
):
    """
    1) Auto-repairs noisy/repeated Arabic glosses rather than discarding valid English senses.
       If an English sense still has no clean Arabic after Wiktionary/OMWN/curated lookup,
       keeps the English sense WITHOUT `ar` (`verified=False`) rather than dropping real senses.
    2) Separates technical/noun multi-word terms into `relatedTerms` and keeps ONLY complete
       true idioms (`ar`, `defAr`, `ex`, `exAr`).
    3) Enforces rich per-POS sense caps (40/POS for top 20k words, 25/POS default, max 80/word),
       everyday senses first, unverified after verified of same POS, rare/archaic at end.
    """
    # Reset MT budget clock here so earlier download/indexing time does not shrink translation time
    translator.reset_budget_timer()
    en_entries = sorted(
        [(k, v) for k, v in words_map.items() if (v.get("lang") or "en") == "en"],
        key=lambda kv: (kv[1].get("rank", 999999), kv[0]),
    )

    pos_order = {
        "verb": 0, "noun": 1, "adjective": 2, "adverb": 3,
        "preposition": 4, "conjunction": 5, "pronoun": 6, "interjection": 7,
    }

    for key, entry in en_entries:
        senses = entry.get("senses") or []
        if not senses:
            continue
        rank = entry.get("rank", 999999)
        per_pos_limit = MAX_SENSES_PER_POS_TOP20K if rank <= 20_000 else MAX_SENSES_PER_POS_DEFAULT
        kept_senses = []
        for s in senses:
            s["pos"] = normalize_pos_tag(s.get("pos") or "word")
            def_text, cleaned_tags = strip_definition_markers(s.get("def") or "", s.get("_tags") or s.get("tags"))
            s["def"] = def_text
            if cleaned_tags:
                s["_tags"] = cleaned_tags
            if not def_text or extract_form_of_info(def_text, None)[0]:
                continue
            if is_rare_or_archaic_sense(s):
                s["rareOrArchaic"] = True

            raw_ar = (s.get("ar") or "").strip()
            clean_ar, was_repaired = repair_arabic_gloss(raw_ar, max_items=6) if raw_ar else ("", False)
            if was_repaired and clean_ar:
                counters["repaired_glosses"] += 1
            if clean_ar:
                s["ar"] = clean_ar
                s["verified"] = True
            else:
                s.pop("ar", None)
                s["verified"] = False

            raw_exp = (s.get("expAr") or "").strip()
            if raw_exp:
                clean_exp, exp_rep = repair_arabic_explanation(raw_exp)
                if clean_exp:
                    if exp_rep:
                        counters["repaired_glosses"] += 1
                    s["expAr"] = clean_exp
                else:
                    s.pop("expAr", None)

            kept_senses.append(s)

        # Enforce per-POS limit (40 for top 20k, 25 default) & total word cap (80)
        # Order POS identically to finalize_word_senses (verbs first, everyday senses first) BEFORE prioritized MT
        has_verb = any(normalize_pos_tag(x.get("pos") or "") == "verb" for x in kept_senses)
        by_pos_groups = defaultdict(list)
        for ks in kept_senses:
            by_pos_groups[ks["pos"]].append(ks)
        ordered_pos = sorted(
            by_pos_groups.keys(),
            key=lambda p: (0 if (has_verb and p == "verb") else (pos_order.get(p, 50) + 1), p),
        )
        trimmed_senses = []
        for p_k in ordered_pos:
            grp = by_pos_groups[p_k]
            grp.sort(key=lambda x: sense_everyday_priority(x, has_verb))
            trimmed_senses.extend(grp[:per_pos_limit])
        if len(trimmed_senses) > MAX_SENSES_PER_WORD:
            trimmed_senses.sort(key=lambda x: sense_everyday_priority(x, has_verb))
            trimmed_senses = trimmed_senses[:MAX_SENSES_PER_WORD]

        entry["senses"] = trimmed_senses

    def _fill_sense_via_mt(s: dict, domain_hint: str = "", headword: str = "") -> bool:
        def_text = (s.get("def") or "").strip()
        if not def_text:
            return False
        need_ar = not (s.get("ar") or "").strip()
        need_exp = not (s.get("expAr") or "").strip()
        if not need_ar and not need_exp:
            return False
        pos_hint = normalize_pos_tag(s.get("pos") or "")
        verified_exp, concise_ar = translator.translate_definition_and_gloss_verified(
            def_text,
            domain_hint=domain_hint,
            headword=headword,
            pos_hint=pos_hint,
        )
        used_mt = bool(translator.last_used_mt)
        changed = False
        if need_exp and verified_exp:
            clean_mt_exp, _ = repair_arabic_explanation(verified_exp)
            if clean_mt_exp:
                s["expAr"] = clean_mt_exp
                if used_mt:
                    s["expArSource"] = "mt"
                changed = True
        if need_ar and concise_ar and is_clean_arabic_gloss(concise_ar, max_words=6):
            cleaned_concise = _strip_bad_sense_ar_tokens(headword, concise_ar)
            if cleaned_concise:
                s["ar"] = cleaned_concise
                s["verified"] = True
                if used_mt:
                    s["arSource"] = "mt"
                    s["arIsMachine"] = True
                changed = True
        return changed

    # Two-pass prioritized round-trip MT across kept senses (using cache even if Argos isn't installed)
    mt_senses_used = 0
    if translator.available or translator.cache:
        # Pass 1: Top-10k first 3 senses (strict priority for top10k_first3_arabic_pct)
        for key, entry in en_entries:
            if entry.get("rank", 999999) > 10_000:
                continue
            senses = entry.get("senses") or []
            for s in senses[:3]:
                if translator.available and not translator._within_budget() and not translator.cache:
                    break
                domain = translator.infer_domain(s.get("_tags") or s.get("tags") or s.get("def") or "")
                if _fill_sense_via_mt(s, domain_hint=domain, headword=key):
                    counters["mt_filled_senses"] += 1
                    mt_senses_used += 1

        # Pass 2a: Remaining words (rank > 10k) first 3 senses, then Pass 2b: remaining senses within budget
        # Reserve >= 35% of wall_budget_seconds for idioms/phrasal verbs so senses never starve idioms in CI.
        for pass_first3 in (True, False):
            if mt_senses_used >= MAX_MT_SENSES or translator.budget_exhausted:
                break
            if translator.wall_budget_seconds > 0 and (time.monotonic() - translator.start_time) > (translator.wall_budget_seconds * 0.65):
                break
            for key, entry in en_entries:
                if mt_senses_used >= MAX_MT_SENSES or translator.budget_exhausted:
                    break
                if translator.wall_budget_seconds > 0 and (time.monotonic() - translator.start_time) > (translator.wall_budget_seconds * 0.65):
                    break
                senses = entry.get("senses") or []
                target_slice = senses[:3] if pass_first3 else senses[3:]
                if pass_first3 and entry.get("rank", 999999) <= 10_000:
                    continue
                for s in target_slice:
                    if mt_senses_used >= MAX_MT_SENSES or translator.budget_exhausted:
                        break
                    if translator.wall_budget_seconds > 0 and (time.monotonic() - translator.start_time) > (translator.wall_budget_seconds * 0.65):
                        break
                    domain = translator.infer_domain(s.get("_tags") or s.get("tags") or s.get("def") or "")
                    if _fill_sense_via_mt(s, domain_hint=domain, headword=key):
                        counters["mt_filled_senses"] += 1
                        mt_senses_used += 1
        translator.save_cache()

    # Recount unverified senses & re-sort per POS so newly verified senses sit cleanly above unverified ones
    counters["unverified_ar_senses"] = 0
    for _key, entry in en_entries:
        senses = entry.get("senses") or []
        for s in senses:
            if not (s.get("ar") or "").strip():
                counters["unverified_ar_senses"] += 1
        if len(senses) > 1:
            has_verb = any(normalize_pos_tag(x.get("pos") or "") == "verb" for x in senses)
            by_pos = defaultdict(list)
            for s in senses:
                by_pos[s["pos"]].append(s)
            ordered_pos = sorted(
                by_pos.keys(),
                key=lambda p: (0 if (has_verb and p == "verb") else (pos_order.get(p, 50) + 1), p),
            )
            re_sorted = []
            for p_k in ordered_pos:
                grp = by_pos[p_k]
                grp.sort(key=lambda x: sense_everyday_priority(x, has_verb))
                re_sorted.extend(grp)
            entry["senses"] = re_sorted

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

    # Enrich and keep ALL valid idioms, proverbs, and phrasal verbs:
    # 1) Move non-idiomatic multi-word terms to relatedTerms; filter noise/mnemonics & form-of leaks
    # 2) Fill Arabic in priority order: Wiktionary -> curated lists -> CI round-trip MT of English definition
    # 3) If Arabic still does not verify, KEEP the entry with clean English definition & mark "arabic_unverified"
    idiom_items = sorted(
        idioms_map.items(),
        key=lambda kv: (
            0 if kv[1].get("ar") else 1,
            0 if kv[1].get("cat") in ("IDIOM", "PHRASAL_VERB") else 1,
            kv[1].get("rank", 999999),
            kv[0],
        ),
    )
    mt_idioms_used = 0
    for phrase, meta in idiom_items:
        eng_def, _ = strip_definition_markers(meta.get("def") or "")
        meta["def"] = eng_def
        if not eng_def or extract_form_of_info(eng_def, None, lang="en")[0]:
            idioms_map.pop(phrase, None)
            counters["removed_noise_idioms"] += 1
            continue
        if is_noise_or_mnemonic_idiom(phrase, eng_def, pos=meta.get("pos") or ""):
            idioms_map.pop(phrase, None)
            counters["removed_noise_idioms"] += 1
            continue
        if is_proverb_phrase(phrase, eng_def=eng_def, pos=meta.get("pos") or ""):
            meta["cat"] = "PROVERB"
            meta["pos"] = "proverb"
        ar, ar_rep = repair_arabic_gloss((meta.get("ar") or "").strip(), max_items=6)
        if ar_rep and ar:
            counters["repaired_glosses"] += 1
        def_ar, _ = repair_arabic_explanation((meta.get("defAr") or "").strip(), max_words=32)
        ex = (meta.get("ex") or "").strip()
        if ex and is_template_example(ex):
            ex = ""
        ex_ar, _ = repair_arabic_explanation((meta.get("exAr") or "").strip(), max_words=32)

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

        if phrase not in CURATED_ALL_IDIOM_KEYS and (
            meta.get("cat") == "COMPOUND"
            or classify_multiword_term_vs_idiom(phrase, meta.get("pos") or "phrase", set(), eng_def) == "related_term"
        ):
            idioms_map.pop(phrase, None)
            counters["moved_terms_to_related"] += 1
            if ar and has_arabic(ar) and is_clean_arabic_gloss(ar, max_words=10):
                rt_obj = {
                    "term": meta.get("phrase") or phrase,
                    "ar": isolate_bidi_latin(ar),
                    "def": eng_def,
                    "defAr": isolate_bidi_latin(def_ar) if def_ar else "",
                    "ex": ex,
                    "exAr": isolate_bidi_latin(ex_ar) if ex_ar else "",
                    "badge": "Term",
                    "badgeAr": "مصطلح",
                }
                for tok in re.findall(r"[a-z]{3,}", phrase.lower()):
                    if tok not in STOPWORDS_EN and tok in words_map and (words_map[tok].get("lang") or "en") == "en":
                        rtl = words_map[tok].setdefault("relatedTerms", [])
                        if not any(x.get("term", "").lower() == phrase for x in rtl) and len(rtl) < 10:
                            rtl.append(rt_obj)
            continue

        if not ex and phrase in tatoeba_examples:
            t_ex, t_ex_ar = tatoeba_examples[phrase][0]
            if t_ex and not is_template_example(t_ex):
                ex = t_ex
                if not ex_ar and t_ex_ar:
                    ex_ar, _ = repair_arabic_explanation(t_ex_ar, max_words=32)

        # Attempt round-trip verified translations of English definition within reserved MT budget
        idiom_used_mt = False
        if (translator.available or translator.cache) and not translator.budget_exhausted and (mt_idioms_used < MAX_MT_IDIOMS or phrase in CURATED_ALL_IDIOM_KEYS):
            domain = translator.infer_domain(eng_def)
            ar_missing = (not ar or not is_clean_arabic_gloss(ar, max_words=10) or _has_repeated_arabic_words(ar))
            if ar_missing and eng_def:
                _exp_i, _gloss_i = translator.translate_definition_and_gloss_verified(eng_def, domain_hint=domain, headword=phrase, pos_hint=meta.get("pos") or "phrase")
                if translator.last_used_mt:
                    idiom_used_mt = True
                cand_ar = _gloss_i or _exp_i
                ar, _ = repair_arabic_gloss(cand_ar, max_items=4)
                if _exp_i and (not def_ar or not has_arabic(def_ar) or _has_repeated_arabic_words(def_ar)):
                    def_ar, _ = repair_arabic_explanation(_exp_i, max_words=32)
                mt_idioms_used += 1
            elif ar and is_clean_arabic_gloss(ar, max_words=10) and eng_def and (not def_ar or not has_arabic(def_ar) or _has_repeated_arabic_words(def_ar)):
                raw_da = translator.translate_definition_verified(eng_def, domain_hint=domain, headword=phrase, pos_hint=meta.get("pos") or "phrase") or ar
                if translator.last_used_mt:
                    idiom_used_mt = True
                def_ar, _ = repair_arabic_explanation(raw_da, max_words=32)
                mt_idioms_used += 1
            if ar and is_clean_arabic_gloss(ar, max_words=10) and ex and (not ex_ar or not has_arabic(ex_ar) or _has_repeated_arabic_words(ex_ar)):
                raw_ea = translator.translate_definition_verified(ex, domain_hint=domain)
                ex_ar, _ = repair_arabic_explanation(raw_ea, max_words=32)

        ar_is_clean = bool(ar and is_clean_arabic_gloss(ar, max_words=10) and not _has_repeated_arabic_words(ar))
        def_ar_is_clean = bool(def_ar and has_arabic(def_ar) and is_clean_arabic_explanation(def_ar, max_words=32) and not _has_repeated_arabic_words(def_ar))
        ex_ar_is_clean = bool(ex and ex_ar and has_arabic(ex_ar) and not _has_repeated_arabic_words(ex_ar))

        meta["ex"] = ex
        if ar_is_clean:
            meta["ar"] = isolate_bidi_latin(ar)
            meta["defAr"] = isolate_bidi_latin(def_ar) if def_ar_is_clean else ""
            meta["exAr"] = isolate_bidi_latin(ex_ar) if ex_ar_is_clean else ""
            meta["arStatus"] = "machine_translated" if idiom_used_mt else "verified"
            meta["arSource"] = "mt" if idiom_used_mt else (meta.get("arSource") or "curated")
            meta["arIsMachine"] = idiom_used_mt
            meta["arabicVerified"] = True
        else:
            # Never store corrupt/repeated Arabic AND never delete a real idiom just because Arabic failed to verify
            meta["ar"] = ""
            meta["defAr"] = ""
            meta["exAr"] = ""
            meta["arStatus"] = "missing_arabic"
            meta["arabicVerified"] = False
            counters["unverified_ar_idioms"] = counters.get("unverified_ar_idioms", 0) + 1

    translator.save_cache()
    mt_stats = translator.get_stats(mt_filled_senses=counters["mt_filled_senses"], mt_idioms_used=mt_idioms_used)
    counters["mt_stats"] = mt_stats
    print(
        f"[prune] repaired_glosses={counters['repaired_glosses']:,}, "
        f"unverified_ar_senses={counters['unverified_ar_senses']:,}, "
        f"unverified_ar_idioms={counters.get('unverified_ar_idioms', 0):,}, "
        f"rejected_external_examples={counters['rejected_external_examples']:,}, "
        f"moved_terms_to_related={counters['moved_terms_to_related']:,}, "
        f"removed_noise_idioms={counters['removed_noise_idioms']:,}, "
        f"removed_empty_words={counters['removed_empty_words']:,}, "
        f"mt_filled_senses={counters['mt_filled_senses']:,}, "
        f"mt_idioms_used={mt_idioms_used:,}, "
        f"mt_rejected_rt={translator.rejected_round_trip:,}"
    )
    print(f"[mt-stats] {json.dumps(mt_stats, ensure_ascii=False)}", flush=True)


# ==============================================================================
# Arabic Vocalization Reconciliation (Wiktionary First -> Selective Diacritizer)
# ==============================================================================

def apply_curated_idioms(idioms_map: dict):
    for phrase, meta in ALL_CURATED_IDIOMS_MAP.items():
        existing = idioms_map.get(phrase)
        target_pos = "verb" if meta["cat"] == "PHRASAL_VERB" else "phrase"
        if existing is None:
            idioms_map[phrase] = {
                "phrase": meta.get("phrase") or phrase,
                "def": meta["def"],
                "defAr": isolate_bidi_latin(meta["defAr"]),
                "ar": isolate_bidi_latin(meta["ar"]),
                "ex": meta["ex"],
                "exAr": isolate_bidi_latin(meta["exAr"]),
                "cat": meta["cat"],
                "pos": target_pos,
                "arStatus": "verified",
                "arabicVerified": True,
                "rank": 400,
            }
        else:
            # Priority 1: keep clean Wiktionary Arabic if present (except golden core); otherwise Priority 2: curated Arabic
            ex_ar_val = (existing.get("ar") or "").strip()
            has_clean_wikt_ar = (
                phrase not in CURATED_CORE_IDIOMS
                and bool(ex_ar_val)
                and is_clean_arabic_gloss(ex_ar_val, max_words=10)
                and not _has_repeated_arabic_words(ex_ar_val)
            )
            if has_clean_wikt_ar:
                existing["ar"] = isolate_bidi_latin(ex_ar_val)
            else:
                existing["ar"] = isolate_bidi_latin(meta["ar"])

            ex_def_ar = (existing.get("defAr") or "").strip()
            has_clean_wikt_def_ar = (
                phrase not in CURATED_CORE_IDIOMS
                and bool(ex_def_ar)
                and is_clean_arabic_explanation(ex_def_ar, max_words=32)
                and not _has_repeated_arabic_words(ex_def_ar)
            )
            if has_clean_wikt_def_ar:
                existing["defAr"] = isolate_bidi_latin(ex_def_ar)
            else:
                existing["defAr"] = isolate_bidi_latin(meta["defAr"])

            if not (existing.get("def") or "").strip():
                existing["def"] = meta["def"]
            if not (existing.get("ex") or "").strip() or is_template_example(existing.get("ex") or ""):
                existing["ex"] = meta["ex"]
                existing["exAr"] = isolate_bidi_latin(meta["exAr"])
            elif not (existing.get("exAr") or "").strip() or _has_repeated_arabic_words(existing.get("exAr") or ""):
                existing["exAr"] = isolate_bidi_latin(meta["exAr"])

            existing["cat"] = meta["cat"]
            if not (existing.get("pos") or "").strip():
                existing["pos"] = target_pos
            existing["arStatus"] = "verified"
            existing["arabicVerified"] = True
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
    for phrase, meta in list(idioms_map.items()):
        eng_def_chk = (meta.get("def") or "").strip()
        if not eng_def_chk or extract_form_of_info(eng_def_chk, None, lang="en")[0]:
            idioms_map.pop(phrase, None)
            continue
        if phrase not in CURATED_ALL_IDIOM_KEYS and (
            meta.get("cat") == "COMPOUND"
            or classify_multiword_term_vs_idiom(phrase, pos=meta.get("pos", ""), eng_def=eng_def_chk) == "related_term"
        ):
            idioms_map.pop(phrase, None)
            continue

        if meta.get("ar"):
            pieces = [_vocalize_sense_term(p) for p in re.split(r"[؛;]", meta["ar"]) if p.strip()]
            new_ar = isolate_bidi_latin("؛ ".join(dict.fromkeys(pieces)))
            if is_clean_arabic_gloss(new_ar, max_words=10) and not _has_repeated_arabic_words(new_ar):
                meta["ar"] = new_ar

        ar_chk = (meta.get("ar") or "").strip()
        def_ar_chk = (meta.get("defAr") or "").strip()
        ex_chk = (meta.get("ex") or "").strip()
        ex_ar_chk = (meta.get("exAr") or "").strip()
        if ex_chk and is_template_example(ex_chk):
            ex_chk = ""
            meta["ex"] = ""

        ar_is_clean = bool(ar_chk and is_clean_arabic_gloss(ar_chk, max_words=10) and not _has_repeated_arabic_words(ar_chk))
        def_ar_is_clean = bool(def_ar_chk and has_arabic(def_ar_chk) and is_clean_arabic_explanation(def_ar_chk, max_words=32) and not _has_repeated_arabic_words(def_ar_chk))
        ex_ar_is_clean = bool(ex_chk and ex_ar_chk and has_arabic(ex_ar_chk) and not _has_repeated_arabic_words(ex_ar_chk))

        if ar_is_clean:
            meta["ar"] = isolate_bidi_latin(ar_chk)
            meta["defAr"] = isolate_bidi_latin(def_ar_chk) if def_ar_is_clean else ""
            meta["exAr"] = isolate_bidi_latin(ex_ar_chk) if ex_ar_is_clean else ""
            meta["arStatus"] = "verified"
            meta["arabicVerified"] = True
        else:
            meta["ar"] = ""
            meta["defAr"] = ""
            meta["exAr"] = ""
            meta["arStatus"] = "arabic_unverified"
            meta["arabicVerified"] = False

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
                        "def": d_txt,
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


def build_reverse_list_from_reconciled(
    reverse_ar: dict,
    unresolved_meta: dict = None,
    kept_en_words: set = None,
) -> list:
    reverse_list = []
    unresolved_meta = unresolved_meta or {}
    _protected_rev_srcs = {"curated", "curated_ambiguous", "colloquial_seed", "omwn"}

    def _keep_match(m: dict) -> bool:
        rdef = (m.get("def") or "").strip()
        if rdef and (is_raw_inflection_leak(rdef) or has_ellipsis_truncation(rdef)):
            return False
        if not kept_en_words:
            return True
        if (m.get("src") or "").lower() in _protected_rev_srcs:
            return True
        return (m.get("en") or "").strip().lower() in kept_en_words

    for (norm_ar, voc_ar), matches_dict in reverse_ar.items():
        if not matches_dict:
            continue
        vals = [m for m in matches_dict.values() if _keep_match(m)]
        if not vals:
            continue
        sorted_matches = sorted(vals, key=lambda m: (m.get("rank", 999999), m["en"]))
        item = {
            "ar": norm_ar,
            "voc": voc_ar,
            "matches": sorted_matches[:MAX_REVERSE_MATCHES],
        }
        if not has_diacritics(voc_ar) and norm_ar in unresolved_meta:
            cands = unresolved_meta[norm_ar].get("candidates") or []
            if kept_en_words:
                filtered_cands = []
                for c in cands:
                    cm = [m for m in (c.get("matches") or []) if _keep_match(m)]
                    if cm:
                        filtered_cands.append({"voc": c.get("voc", ""), "matches": cm})
                cands = filtered_cands
            item["status"] = "ambiguous_unresolved"
            item["candidates"] = cands
        reverse_list.append(item)
    reverse_list.sort(
        key=lambda g: (
            0 if has_diacritics(g["voc"]) else 1,
            min((m.get("rank", 999999) for m in g["matches"]), default=999999),
            g["ar"],
            g["voc"],
        )
    )
    if len(reverse_list) > MAX_REVERSE_FORMS:
        reverse_list = reverse_list[:MAX_REVERSE_FORMS]
    return reverse_list


def finalize_word_senses(words_map: dict):
    pos_order = {
        "verb": 0, "noun": 1, "adjective": 2, "adverb": 3,
        "preposition": 4, "conjunction": 5, "pronoun": 6, "interjection": 7,
    }
    for entry in words_map.values():
        word_str = (entry.get("word") or "").strip()
        lang_str = (entry.get("lang") or "en").lower()
        if lang_str == "en":
            if entry.get("phonetic"):
                cleaned_us = clean_ipa_phonemic(entry["phonetic"])
                if cleaned_us:
                    entry["phonetic"] = cleaned_us
                else:
                    entry.pop("phonetic", None)
            if entry.get("ukIpa"):
                cleaned_uk = clean_ipa_phonemic(entry["ukIpa"])
                if cleaned_uk:
                    entry["ukIpa"] = cleaned_uk
                else:
                    entry.pop("ukIpa", None)
            if entry.get("inflectionOf"):
                b_low = (entry["inflectionOf"].get("base") or "").strip().lower()
                b_entry = words_map.get(b_low)
                b_rank = b_entry.get("rank", 999999) if b_entry else 999999
                w_low = word_str.lower()
                is_expected_irreg = (IRREGULAR_INFLECTED_TO_BASE.get(w_low) == b_low)
                if not is_expected_irreg and (
                    (w_low in TOP_180_PROTECTED_LEMMAS and w_low not in IRREGULAR_INFLECTED_TO_BASE)
                    or b_low in {"rin"}
                    or (entry.get("senses") and (b_entry is None or b_rank > entry.get("rank", 999999)))
                ):
                    entry.pop("inflectionOf", None)
                else:
                    entry.pop("forms", None)
            if not entry.get("inflectionOf") and entry.get("forms"):
                # Clean and normalize all inflection form labels (strip raw dots, block Plural on verb-only)
                s_poses = {normalize_pos_tag(s.get("pos") or "word") for s in (entry.get("senses") or [])}
                main_pos = "verb" if "verb" in s_poses else (next(iter(s_poses), "") if s_poses else "")
                has_noun_or_adj = bool(s_poses & {"noun", "adjective", "pronoun"})
                cleaned_forms = []
                seen_fk = set()
                for f in entry["forms"]:
                    fw = (f.get("form") or "").strip()
                    raw_lbl = (f.get("label") or "").strip()
                    mapped_lbl = map_word_form_tag(raw_lbl, "noun" if (raw_lbl.strip(".").lower() in ("pl", "plural") and has_noun_or_adj) else main_pos)
                    if not fw or not mapped_lbl:
                        continue
                    fk = f"{fw.lower()}|{mapped_lbl.lower()}"
                    if fk not in seen_fk:
                        seen_fk.add(fk)
                        cleaned_forms.append({"form": fw, "label": mapped_lbl})
                if cleaned_forms:
                    entry["forms"] = cleaned_forms[:12]
                else:
                    entry.pop("forms", None)
            if entry.get("synonyms"):
                cs = clean_synonym_antonym_list(entry["synonyms"], word_str)
                if cs:
                    entry["synonyms"] = cs
                else:
                    entry.pop("synonyms", None)
            if entry.get("antonyms"):
                ca = clean_synonym_antonym_list(entry["antonyms"], word_str)
                if ca:
                    entry["antonyms"] = ca
                else:
                    entry.pop("antonyms", None)

            if entry.get("relatedTerms"):
                cleaned_rt = []
                seen_rt = set()
                for rt in entry["relatedTerms"]:
                    t_str = (rt.get("term") or "").strip()
                    ar_str = filter_clean_arabic_gloss_parts(rt.get("ar") or "", max_items=4)
                    if not t_str or not ar_str:
                        continue
                    tk = t_str.lower()
                    if tk in seen_rt:
                        continue
                    seen_rt.add(tk)
                    rt_out = {
                        "term": t_str,
                        "ar": isolate_bidi_latin(ar_str),
                        "badge": (rt.get("badge") or "Term").strip(),
                        "badgeAr": (rt.get("badgeAr") or "مصطلح").strip(),
                    }
                    if rt.get("def"):
                        rt_out["def"] = clean_text(rt["def"], 180)
                    if rt.get("defAr") and is_clean_arabic_explanation(rt["defAr"], max_words=30):
                        rt_out["defAr"] = isolate_bidi_latin(rt["defAr"])
                    if rt.get("ex"):
                        rt_out["ex"] = clean_text(rt["ex"], 160)
                    if rt.get("exAr") and is_clean_arabic_explanation(rt["exAr"], max_words=30):
                        rt_out["exAr"] = isolate_bidi_latin(rt["exAr"])
                    cleaned_rt.append(rt_out)
                if cleaned_rt:
                    entry["relatedTerms"] = cleaned_rt[:12]
                else:
                    entry.pop("relatedTerms", None)

            if entry.get("variants"):
                entry_forms_low = {(f.get("form") or "").strip().lower() for f in (entry.get("forms") or [])}
                w_low_var = word_str.lower()
                cleaned_vars = []
                seen_vk = set()
                for vr in entry["variants"]:
                    vw = (vr.get("word") or "").strip()
                    vw_low = vw.lower()
                    lbl_en_val = (vr.get("labelEn") or vr.get("label") or "Alt. form").strip()
                    if (
                        not vw
                        or vw_low == w_low_var
                        or vw_low in seen_vk
                        or vw_low in entry_forms_low
                        or IRREGULAR_INFLECTED_TO_BASE.get(vw_low) == w_low_var
                        or not _is_plausible_dialect_variant(w_low_var, vw, lbl_en_val)
                    ):
                        continue
                    seen_vk.add(vw_low)
                    cleaned_vars.append({
                        "word": vw,
                        "labelEn": lbl_en_val,
                        "labelAr": (vr.get("labelAr") or "صيغة بديلة").strip(),
                    })
                if cleaned_vars:
                    entry["variants"] = cleaned_vars[:8]
                else:
                    entry.pop("variants", None)

        senses = entry.get("senses") or []
        if senses:
            extra_forms = {
                (f.get("form") or "").strip().lower()
                for f in (entry.get("forms") or [])
                if (f.get("form") or "").strip()
            }
            if entry.get("inflectionOf") and entry["inflectionOf"].get("base"):
                extra_forms.add(entry["inflectionOf"]["base"].strip().lower())

            dedup_by_key = {}
            used_examples = set()
            for s in senses:
                npos = normalize_pos_tag(s.get("pos") or "word")
                s["pos"] = npos
                raw_def = (s.get("def") or "").strip()
                raw_tags = s.pop("_tags", None) or s.get("tags") or []
                clean_def, norm_tags = strip_definition_markers(raw_def, raw_tags) if lang_str == "en" else (raw_def, [])
                if lang_str == "en":
                    s["def"] = clean_def
                kept_tags = []
                for t in (norm_tags if norm_tags else raw_tags):
                    canon = TAG_CANON_MAP.get(normalize_tag_key(str(t)), normalize_tag_key(str(t)))
                    if canon in STATIC_LABEL_MAP and canon not in kept_tags:
                        kept_tags.append(canon)
                if kept_tags:
                    s["tags"] = kept_tags
                else:
                    s.pop("tags", None)

                if is_rare_or_archaic_sense(s):
                    s["rareOrArchaic"] = True

                if s.get("ar"):
                    if lang_str == "en":
                        cleaned_ar = _strip_bad_sense_ar_tokens(word_str, filter_clean_arabic_gloss_parts(s["ar"], max_items=6))
                        if cleaned_ar and not has_ellipsis_truncation(cleaned_ar):
                            s["ar"] = isolate_bidi_latin(cleaned_ar)
                            s["verified"] = True
                        else:
                            s.pop("ar", None)
                            s["verified"] = False
                    else:
                        ar_eng = clean_text(s["ar"])
                        if has_ellipsis_truncation(ar_eng):
                            kept_parts = [
                                p.strip()
                                for p in re.split(r"\s*[;؛]\s*", ar_eng)
                                if p.strip() and not has_ellipsis_truncation(p.strip())
                            ]
                            ar_eng = "; ".join(kept_parts)
                        if ar_eng and not has_ellipsis_truncation(ar_eng):
                            s["ar"] = isolate_bidi_latin(ar_eng)
                        else:
                            s.pop("ar", None)
                elif lang_str == "en":
                    s.pop("ar", None)
                    s["verified"] = False

                if s.get("expAr"):
                    cleaned_exp, _ = repair_arabic_explanation(s["expAr"], max_words=30)
                    if cleaned_exp and not has_ellipsis_truncation(cleaned_exp):
                        s["expAr"] = isolate_bidi_latin(cleaned_exp)
                    else:
                        s.pop("expAr", None)

                if s.get("examples"):
                    raw_ex_ar_list = s.get("exAr") or []
                    clean_exs = []
                    clean_ex_ars = []
                    for idx_ex, ex in enumerate(s["examples"]):
                        ex_s = clean_text(ex, 160)
                        if not ex_s or is_template_example(ex_s) or has_ellipsis_truncation(ex_s):
                            continue
                        if lang_str == "en" and not example_matches_word(ex_s, word_str, extra_forms=extra_forms):
                            continue
                        ex_low = ex_s.lower()
                        if ex_low in used_examples:
                            continue
                        used_examples.add(ex_low)
                        clean_exs.append(ex_s)
                        if idx_ex < len(raw_ex_ar_list):
                            raw_tr = clean_text(raw_ex_ar_list[idx_ex], 180)
                            if raw_tr and is_clean_arabic_example(raw_tr) and not has_ellipsis_truncation(raw_tr):
                                clean_ex_ars.append(isolate_bidi_latin(raw_tr))
                    if clean_exs:
                        s["examples"] = clean_exs[:MAX_EXAMPLES_PER_SENSE]
                        if len(clean_ex_ars) == len(s["examples"]):
                            s["exAr"] = clean_ex_ars[:MAX_EXAMPLES_PER_SENSE]
                        else:
                            s.pop("exAr", None)
                    else:
                        s.pop("examples", None)
                        s.pop("exAr", None)

                if lang_str == "en":
                    if s.get("synonyms"):
                        cs = clean_synonym_antonym_list(s["synonyms"], word_str)
                        if cs:
                            s["synonyms"] = cs
                        else:
                            s.pop("synonyms", None)
                    if s.get("antonyms"):
                        ca = clean_synonym_antonym_list(s["antonyms"], word_str)
                        if ca:
                            s["antonyms"] = ca
                        else:
                            s.pop("antonyms", None)

                if npos in SYMBOL_OR_JUNK_POS:
                    continue
                cd_any = (s.get("def") or "").strip()
                if has_ellipsis_truncation(cd_any):
                    continue
                if lang_str == "en":
                    cd = cd_any
                    if (
                        not cd
                        or extract_form_of_info(cd, None)[0]
                        or is_bare_inflected_sense_gloss(cd, word_str)
                    ):
                        continue
                dedup_k = (npos, (s.get("def") or "").strip().lower())
                prev = dedup_by_key.get(dedup_k)
                if prev is None:
                    dedup_by_key[dedup_k] = s
                else:
                    prev_score = (2 if prev.get("ar") else 0) + (1 if prev.get("examples") else 0) + (1 if prev.get("expAr") else 0)
                    cur_score = (2 if s.get("ar") else 0) + (1 if s.get("examples") else 0) + (1 if s.get("expAr") else 0)
                    if cur_score > prev_score:
                        dedup_by_key[dedup_k] = s

            cleaned_senses = list(dedup_by_key.values())
            if lang_str == "ar" and cleaned_senses:
                non_fo_senses = []
                first_fo_meta = None
                for cs_ar in cleaned_senses:
                    cd_ar = (cs_ar.get("def") or "").strip()
                    is_fo_ar, fo_base_ar, fo_voc_ar, fo_lbl_en_ar, fo_lbl_ar_ar = extract_arabic_form_of_info(cd_ar)
                    if is_fo_ar and fo_base_ar:
                        if first_fo_meta is None:
                            first_fo_meta = (fo_base_ar, fo_voc_ar or word_str, fo_lbl_en_ar, fo_lbl_ar_ar, cs_ar.get("pos") or "word")
                        continue
                    if is_raw_inflection_leak(cd_ar):
                        sanitized_ar_def = sanitize_arabic_entry_english_gloss(cd_ar)
                        if not sanitized_ar_def or is_raw_inflection_leak(sanitized_ar_def) or has_ellipsis_truncation(sanitized_ar_def):
                            continue
                        cs_ar["def"] = sanitized_ar_def
                    if has_ellipsis_truncation(cs_ar.get("def") or ""):
                        continue
                    non_fo_senses.append(cs_ar)
                if non_fo_senses:
                    cleaned_senses = non_fo_senses
                elif first_fo_meta is not None and not entry.get("inflectionOf"):
                    fo_b, fo_v, fo_le, fo_la, fo_p = first_fo_meta
                    entry["inflectionOf"] = {"base": fo_b, "label": fo_le, "labelAr": fo_la, "pos": fo_p, "voc": fo_v}
                    cleaned_senses = []

            if lang_str == "en" and cleaned_senses:
                # De-duplicate headword-level translation lists copied across unrelated senses of the same POS
                ar_pos_counts = defaultdict(lambda: defaultdict(int))
                for s_dup in cleaned_senses:
                    ar_val = (s_dup.get("ar") or "").strip()
                    if ar_val:
                        ar_pos_counts[s_dup["pos"]][ar_val] += 1
                dup_ar_to_clear = {}
                for pk_d, cmap_d in ar_pos_counts.items():
                    for ar_d, cnt_d in cmap_d.items():
                        if cnt_d >= 3 and ("؛" in ar_d or cnt_d >= 4):
                            dup_ar_to_clear[(pk_d, ar_d)] = True
                if dup_ar_to_clear:
                    existing_short = entry.get("shortAr") or []
                    if isinstance(existing_short, str):
                        existing_short = [x.strip() for x in re.split(r"[؛;]", existing_short) if x.strip()]
                    for (_pk_d, ar_d) in dup_ar_to_clear:
                        for part_d in [x.strip() for x in re.split(r"[؛;]", ar_d) if x.strip()]:
                            if part_d not in existing_short and len(existing_short) < 20:
                                existing_short.append(part_d)
                    if existing_short:
                        entry["shortAr"] = existing_short
                    for s_dup in cleaned_senses:
                        ar_val = (s_dup.get("ar") or "").strip()
                        if (s_dup["pos"], ar_val) in dup_ar_to_clear:
                            s_dup.pop("ar", None)
                            s_dup["verified"] = False

            by_pos = defaultdict(list)
            for s in cleaned_senses:
                by_pos[s["pos"]].append(s)

            has_verb = "verb" in by_pos
            ordered_pos = sorted(
                by_pos.keys(),
                key=lambda p: (0 if (has_verb and p == "verb") else (pos_order.get(p, 50) + 1), p),
            )
            final_senses = []
            for p in ordered_pos:
                group = by_pos[p]
                group.sort(key=lambda s: sense_everyday_priority(s, has_verb))
                for s_clean in group:
                    s_clean.pop("_src_idx", None)
                final_senses.extend(group)
            entry["senses"] = final_senses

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
# Part B2 & B3: Compound Words Engine (Golden 20 + Real + Compositional 20,000+)
# ==============================================================================

COMPOUND_BASE_NOUNS = [
    ("water", "مَاء"), ("sugar", "سُكَّر"), ("oil", "زَيْت"), ("salt", "مِلْح"), ("milk", "حَلِيب"),
    ("fat", "دُهْن"), ("gluten", "غْلُوتِين"), ("nut", "مُكَسَّرَات"), ("meat", "لَحْم"), ("dairy", "أَلْبَان"),
    ("smoke", "دُخَان"), ("dust", "غُبَار"), ("rust", "صَدَأ"), ("acid", "حِمْض"), ("alcohol", "كُحُول"),
    ("caffeine", "كَافِيِين"), ("chemical", "مَوَادَّ كِيمْيَائِيَّة"), ("plastic", "بْلَاسْتِيك"), ("glass", "زُجَاج"),
    ("wood", "خَشَب"), ("metal", "مَعْدِن"), ("iron", "حَدِيد"), ("steel", "فُولَاذ"), ("gold", "ذَهَب"),
    ("silver", "فِضَّة"), ("copper", "نُحَاس"), ("bronze", "بْرُونْز"), ("aluminum", "أَلَمِنْيُوم"), ("stone", "حَجَر"),
    ("brick", "طُوب"), ("clay", "طِين"), ("sand", "رَمْل"), ("soil", "تُرْبَة"), ("rock", "صَخْر"),
    ("paper", "وَرَق"), ("cloth", "قُمَاش"), ("cotton", "قُطْن"), ("wool", "صُوف"), ("silk", "حَرِير"),
    ("leather", "جِلْد"), ("rubber", "مَطَّاط"), ("foam", "رَغْوَة"), ("fiber", "أَلْيَاف"), ("carbon", "كَرْبُون"),
    ("sun", "شَمْس"), ("wind", "رِيَاح"), ("waterway", "مَمَرّ مَائِيّ"), ("steam", "بُخَار"), ("fire", "نَار"),
    ("heat", "حَرَارَة"), ("cold", "بَرْد"), ("ice", "ثَلْج"), ("snow", "جَلِيد"), ("rain", "مَطَر"),
    ("storm", "عَاصِفَة"), ("weather", "طَقْس"), ("air", "هَوَاء"), ("earth", "أَرْض"), ("sea", "بَحْر"),
    ("ocean", "مُحِيط"), ("river", "نَهْر"), ("lake", "بُحَيْرَة"), ("mountain", "جَبَل"), ("forest", "غَابَة"),
    ("desert", "صَحْرَاء"), ("plant", "نَبَات"), ("tree", "شَجَرَة"), ("leaf", "وَرَقَة شَجَر"), ("root", "جَذْر"),
    ("seed", "بَذْرَة"), ("fruit", "فَاكِهَة"), ("flower", "زَهْرَة"), ("grass", "عُشْب"), ("grain", "حُبُوب"),
    ("vitamin", "فِيتَامِين"), ("protein", "بْرُوتِين"), ("mineral", "مَعْدِن غِذَائِيّ"), ("calorie", "سُعْر حَرَارِيّ"),
    ("energy", "طَاقَة"), ("power", "قُوَّة"), ("fuel", "وَقُود"), ("gas", "غَاز"), ("coal", "فَحْم"),
    ("battery", "بَطَّارِيَّة"), ("electric", "كَهْرَبَاء"), ("solar", "طَاقَة شَمْسِيَّة"), ("nuclear", "طَاقَة نَوَوِيَّة"),
    ("laser", "لَيْزَر"), ("light", "ضَوْء"), ("sound", "صَوْت"), ("noise", "ضَجِيج"), ("color", "لَوْن"),
    ("speed", "سُرْعَة"), ("force", "قُوَّة دَفْع"), ("motion", "حَرَكَة"), ("weight", "وَزْن"), ("pressure", "ضَغْط"),
    ("time", "وَقْت"), ("hour", "سَاعَة"), ("day", "يَوْم"), ("week", "أُسْبُوع"), ("month", "شَهْر"),
    ("year", "عَام"), ("age", "عُمْر"), ("life", "حَيَاة"), ("death", "مَوْت"), ("health", "صِحَّة"),
    ("heart", "قَلْب"), ("brain", "دِمَاغ"), ("blood", "دَم"), ("bone", "عَظْم"), ("skin", "بَشَرَة"),
    ("eye", "عَيْن"), ("hand", "يَد"), ("foot", "قَدَم"), ("head", "رَأْس"), ("mind", "عَقْل"),
    ("body", "جِسْم"), ("muscle", "عَضَلَة"), ("nerve", "عَصَب"), ("stress", "تَوَتُّر"), ("pain", "أَلَم"),
    ("sleep", "نَوْم"), ("dream", "حُلْم"), ("food", "طَعَام"), ("meal", "وَجْبَة"), ("bread", "خُبْز"),
    ("tea", "شَاي"), ("coffee", "قَهْوَة"), ("juice", "عَصِير"), ("honey", "عَسَل"), ("butter", "زُبْدَة"),
    ("cheese", "جُبْن"), ("egg", "بَيْض"), ("fish", "سَمَك"), ("chicken", "دَجَاج"), ("rice", "أُرْز"),
    ("wheat", "قَمْح"), ("corn", "ذُرَة"), ("apple", "تُفَّاح"), ("lemon", "لَيْمُون"), ("mint", "نَعْنَاع"),
    ("spice", "تَوَابِل"), ("garlic", "ثُوم"), ("onion", "بَصَل"), ("pepper", "فُلْفُل"), ("chocolate", "شُوكُولَاتَة"),
    ("child", "طِفْل"), ("kid", "أَطْفَال"), ("baby", "رَضِيع"), ("family", "عَائِلَة"), ("parent", "وَالِدَيْن"),
    ("woman", "مَرْأَة"), ("man", "رَجُل"), ("youth", "شَبَاب"), ("senior", "كِبَار السِّنّ"), ("human", "إِنْسَان"),
    ("person", "شَخْص"), ("people", "نَاس"), ("friend", "صَدِيق"), ("team", "فَرِيق"), ("group", "مَجْمُوعَة"),
    ("crowd", "حَشْد"), ("public", "جُمْهُور"), ("community", "مُجْتَمَع"), ("society", "مُجْتَمَع مَدَنِيّ"),
    ("user", "مُسْتَخْدِم"), ("client", "عَمِيل"), ("customer", "زَبُون"), ("worker", "عَامِل"), ("teacher", "مُعَلِّم"),
    ("student", "طَالِب"), ("doctor", "طَبِيب"), ("nurse", "مُمَرِّض"), ("patient", "مَرِيض"), ("driver", "سَائِق"),
    ("leader", "قَائِد"), ("author", "مُؤَلِّف"), ("artist", "فَنَّان"), ("writer", "كَاتِب"), ("reader", "قَارِئ"),
    ("home", "مَنْزِل"), ("house", "بَيْت"), ("room", "غُرْفَة"), ("kitchen", "مَطْبَخ"), ("garden", "حَدِيقَة"),
    ("school", "مَدْرَسَة"), ("college", "كُلِّيَّة"), ("class", "فَصْل"), ("office", "مَكْتَب"), ("desk", "مَكْتَب عَمَل"),
    ("shop", "مَتْجَر"), ("store", "مَخْزَن"), ("market", "سُوق"), ("bank", "مَصْرِف"), ("hotel", "فُنْدُق"),
    ("hospital", "مُسْتَشْفَى"), ("clinic", "عِيَادَة"), ("factory", "مَصْنَع"), ("farm", "مَزْرَعَة"), ("city", "مَدِينَة"),
    ("town", "بَلْدَة"), ("village", "قَرْيَة"), ("street", "شَارِع"), ("road", "طَرِيق"), ("bridge", "جِسْر"),
    ("car", "سَيَّارَة"), ("bus", "حَافِلَة"), ("train", "قِطَار"), ("ship", "سَفِينَة"), ("boat", "قَارِب"),
    ("plane", "طَائِرَة"), ("bike", "دَرَّاجَة"), ("wheel", "عَجَلَة"), ("engine", "مُحَرِّك"), ("machine", "آلَة"),
    ("tool", "أَدَاة"), ("device", "جِهَاز"), ("screen", "شَاشَة"), ("phone", "هَاتِف"), ("mobile", "جَوَّال"),
    ("computer", "حَاسُوب"), ("laptop", "حَاسُوب مَحْمُول"), ("tablet", "جِهَاز لَوْحِيّ"), ("robot", "رُوبُوت"),
    ("sensor", "مُسْتَشْعِر"), ("camera", "كَامِيرَا"), ("printer", "طَابِعَة"), ("cable", "كَابِل"),
    ("wire", "سِلْك"), ("network", "شَبَكَة"), ("internet", "إِنْتَرْنِت"), ("web", "وِيب"), ("cloud", "سَحَابَة رَقْمِيَّة"),
    ("data", "بَيَانَات"), ("file", "مَلَفّ"), ("code", "شِفْرَة بَرْمَجِيَّة"), ("software", "بَرْمَجِيَّات"),
    ("system", "نِظَام"), ("server", "خَادِم"), ("app", "تَطْبِيق"), ("website", "مَوْقِع إِلِكْتُرُونِيّ"),
    ("text", "نَصّ"), ("word", "كَلِمَة"), ("letter", "حَرْف"), ("book", "كِتَاب"), ("page", "صَفْحَة"),
    ("news", "أَخْبَار"), ("story", "قِصَّة"), ("report", "تَقْرِير"), ("film", "فِيلْم"), ("music", "مُوسِيقَى"),
    ("song", "أُغْنِيَة"), ("voice", "صَوْت بَشَرِيّ"), ("image", "صُورَة"), ("photo", "صُورَة فُوتُوغْرَافِيَّة"),
    ("video", "فِيدْيُو"), ("art", "فَنّ"), ("design", "تَصْمِيم"), ("style", "أُسْلُوب"), ("fashion", "مُوضَة"),
    ("sport", "رِيَاضَة"), ("game", "لُعْبَة"), ("match", "مُبَارَاة"), ("race", "سِبَاق"), ("goal", "هَدَف"),
    ("money", "مَال"), ("cash", "نَقْد"), ("cost", "تَكْلِفَة"), ("price", "سِعْر"), ("value", "قِيمَة"),
    ("profit", "رِبْح"), ("tax", "ضَرِيبَة"), ("budget", "مِيزَانِيَّة"), ("debt", "دَيْن"), ("trade", "تِجَارَة"),
    ("business", "أَعْمَال"), ("company", "شَرِكَة"), ("brand", "عَلَامَة تِجَارِيَّة"), ("product", "مُنْتَج"),
    ("service", "خِدْمَة"), ("career", "مَسَار مِهْنِيّ"), ("job", "وَظِيفَة"), ("work", "عَمَل"), ("task", "مَهَمَّة"),
    ("project", "مَشْرُوع"), ("plan", "خُطَّة"), ("policy", "سِيَاسَة"), ("rule", "قَاعِدَة"), ("law", "قَانُون"),
    ("court", "مَحْكَمَة"), ("crime", "جَرِيمَة"), ("safety", "سَلَامَة"), ("security", "أَمْن"), ("risk", "خَطَر"),
    ("peace", "سَلَام"), ("war", "حَرْب"), ("freedom", "حُرِّيَّة"), ("justice", "عَدَالَة"), ("truth", "حَقِيقَة"),
    ("fact", "حَقِيقَة وَاقِعِيَّة"), ("idea", "فِكْرَة"), ("thought", "فِكْر"), ("skill", "مَهَارَة"), ("knowledge", "مَعْرِفَة"),
    ("science", "عِلْم"), ("math", "رِيَاضِيَّات"), ("logic", "مَنْطِق"), ("history", "تَارِيخ"), ("culture", "ثَقَافَة"),
    ("language", "لُغَة"), ("grammar", "نَحْو"), ("poetry", "شِعْر"), ("religion", "دِين"), ("ethics", "أَخْلَاق"),
    ("hope", "أَمَل"), ("fear", "خَوْف"), ("love", "حُبّ"), ("joy", "فَرَح"), ("anger", "غَضَب"),
    ("trust", "ثِقَة"), ("faith", "إِيمَان"), ("pride", "فَخْر"), ("luck", "حَظّ"), ("grace", "رَشَاقَة"),
    ("star", "نَجْم"), ("moon", "قَمَر"), ("sky", "سَمَاء"), ("space", "فَضَاء"), ("planet", "كَوْكَب"),
    ("world", "عَالَم"), ("nation", "أُمَّة"), ("state", "دَوْلَة"), ("border", "حُدُود"), ("island", "جَزِيرَة"),
    ("coast", "سَاحِل"), ("beach", "شَاطِئ"), ("wave", "مَوْجَة"), ("tide", "مَدّ وَجَزْر"), ("flood", "فَيَضَان"),
    ("earthquake", "زِلْزَال"), ("volcano", "بُرْكَان"), ("climate", "مُنَاخ"), ("season", "فَصْل سَنَوِيّ"),
    ("spring", "رَبِيع"), ("summer", "صَيْف"), ("winter", "شِتَاء"), ("autumn", "خَرِيف"), ("morning", "صَبَاح"),
    ("night", "لَيْل"), ("midnight", "مُنْتَصَف اللَّيْل"), ("dawn", "فَجْر"), ("sunset", "غُرُوب"),
    ("bird", "طَائِر"), ("eagle", "نَسْر"), ("owl", "بُومَة"), ("bee", "نَحْلَة"), ("ant", "نَمْلَة"),
    ("horse", "حِصَان"), ("lion", "أَسَد"), ("wolf", "ذِئْب"), ("fox", "ثَعْلَب"), ("bear", "دُبّ"),
    ("cat", "قِطّ"), ("dog", "كَلْب"), ("sheep", "خَرُوف"), ("goat", "مَاعِز"), ("camel", "جَمَل"),
    ("cow", "بَقَرَة"), ("deer", "غَزَال"), ("whale", "حُوت"), ("shark", "قِرْش"), ("pearl", "لُؤْلُؤ"),
    ("diamond", "مَاس"), ("crystal", "بَلُّور"), ("jewel", "جَوْهَرَة"), ("crown", "تَاج"), ("sword", "سَيْف"),
    ("shield", "دِرْع"), ("armor", "دِرْع وَاقٍ"), ("arrow", "سَهْم"), ("flag", "عَلَم"), ("map", "خَرِيطَة"),
    ("compass", "بُوصَلَة"), ("clock", "سَاعَة"), ("key", "مِفْتَاح"), ("lock", "قُفْل"), ("door", "بَاب"),
    ("window", "نَافِذَة"), ("wall", "جِدَار"), ("floor", "أَرْضِيَّة"), ("roof", "سَقْف"), ("chair", "كُرْسِيّ"),
    ("table", "طَاوِلَة"), ("bed", "سَرِير"), ("lamp", "مِصْبَاح"), ("mirror", "مِرْآة"), ("brush", "فُرْشَاة"),
    ("soap", "صَابُون"), ("perfume", "عِطْر"), ("medicine", "دَوَاء"), ("herb", "أَعْشَاب"), ("pill", "قُرْص دَوَائِيّ"),
    ("vaccine", "لَقَاح"), ("virus", "فَيْرُوس"), ("germ", "جَرْثُومَة"), ("bacteria", "بَكْتِيرْيَا"),
    ("oxygen", "أُكْسِجِين"), ("hydrogen", "هِيدْرُوجِين"), ("nitrogen", "نَيْتْرُوجِين"), ("calcium", "كَالْسِيُوم"),
    ("sodium", "صُودْيُوم"), ("potassium", "بُوتَاسِيُوم"), ("zinc", "زِنْك"), ("magnesium", "مَغْنِيسْيُوم"),
    ("starch", "نَشَا"), ("yeast", "خَمِيرَة"), ("flour", "دَقِيق"), ("cream", "كْرِيمَة"), ("vinegar", "خَلّ"),
    ("olive", "زَيْتُون"), ("grape", "عِنَب"), ("orange", "بُرْتُقَال"), ("banana", "مَوْز"), ("berry", "تُوت"),
    ("mango", "مَانْجُو"), ("date", "تَمْر"), ("fig", "تِين"), ("tea-leaf", "أَوْرَاق الشَّاي"), ("coffee-bean", "حُبُوب القَهْوَة"),
    ("soil-nutrient", "مُغَذِّيَات التُّرْبَة"), ("grain-seed", "حُبُوب زِرَاعِيَّة"),
    ("budget-line", "بَنْد مِيزَانِيَّة"), ("credit", "اِئْتِمَان"), ("loan", "قَرْض"), ("fund", "صُنْدُوق مَالِيّ"),
    ("grant", "مِنْحَة"), ("wage", "أَجْر"), ("salary", "رَاتِب"), ("bonus", "مُكَافَأَة"), ("rent", "إِيجَار"),
    ("bill", "فَاتُورَة"), ("card", "بِطَاقَة"), ("coin", "عُمْلَة مَعْدِنِيَّة"), ("banknote", "عُمْلَة وَرَقِيَّة"),
    ("receipt", "إِيصَال"), ("contract", "عَقْد"), ("permit", "تَصْرِيح"), ("license", "رُخْصَة"),
    ("ticket", "تَذْكِرَة"), ("passport", "جَوَاز سَفَر"), ("visa", "تَأْشِيرَة"), ("flight", "رِحْلَة جَوِّيَّة"),
    ("trip", "رِحْلَة"), ("tour", "جَوْلَة"), ("camp", "مُخَيَّم"), ("park", "مُتَنَزَّه"), ("zoo", "حَدِيقَة حَيَوَان"),
    ("museum", "مُتْحَف"), ("library", "مَكْتَبَة"), ("theater", "مَسْرَح"), ("cinema", "سِينَمَا"), ("stadium", "مَلْعَب"),
    ("gym", "نَادٍ رِيَاضِيّ"), ("pool", "مَسْبَح"), ("club", "نَادٍ"), ("party", "حَفْلَة"), ("feast", "وَلِيمَة"),
    ("gift", "هَدِيَّة"), ("prize", "جَائِزَة"), ("award", "وِسَام"), ("medal", "مِيدَالِيَة"), ("trophy", "كَأْس"),
    ("uniform", "زِيّ مُوَحَّد"), ("shirt", "قَمِيص"), ("coat", "مِعْطَف"), ("shoe", "حِذَاء"), ("hat", "قُبَّعَة"),
    ("belt", "حِزَام"), ("bag", "حَقِيبَة"), ("box", "صُنْدُوق"), ("bottle", "زُجَاجَة"), ("cup", "كُوب"),
    ("plate", "طَبَق"), ("bowl", "وِعَاء"), ("spoon", "مِلْعَقَة"), ("fork", "شَوْكَة"), ("knife", "سِكِّين"),
    ("pot", "قِدْر"), ("pan", "مِقْلَاة"), ("oven", "فُرْن"), ("fridge", "ثَلَّاجَة"), ("heater", "سَخَّان"),
    ("fan", "مِرْوَحَة"), ("filter", "مُرَشِّح"), ("pump", "مِضَخَّة"), ("valve", "صِمَام"), ("pipe", "أُنْبُوب"),
    ("tank", "خَزَّان"), ("tower", "بُرْج"), ("tent", "خَيْمَة"), ("cabin", "كُوخ"), ("palace", "قَصْر"),
    ("temple", "مَعْبَد"), ("mosque", "مَسْجِد"), ("church", "كَنِيسَة"), ("schoolbus", "حَافِلَة مَدْرَسِيَّة"),
    ("port", "مِينَاء"), ("harbor", "مَرْفَأ"), ("airport", "مَطَار"), ("station", "مَحَطَّة"), ("track", "مَسَار"),
    ("rail", "سِكَّة حَدِيدِيَّة"), ("signal", "إِشَارَة"), ("radar", "رَادَار"), ("antenna", "هَوَائِيّ"),
    ("satellite", "قَمَر صِنَاعِيّ"), ("rocket", "صَارُوخ"), ("orbit", "مَدَار"), ("comet", "مُذَنَّب"), ("galaxy", "مَجَرَّة"),
    ("atom", "ذَرَّة"), ("molecule", "جُزَيْء"), ("cell", "خَلِيَّة"), ("gene", "جِين"), ("dna", "حِمْض نَوَوِيّ"),
    ("enzyme", "إِنْزِيم"), ("hormone", "هُرْمُون"), ("antibody", "جِسْم مُضَادّ"), ("plasma", "بْلَازْمَا"),
    ("crystal-grid", "شَبَكَة بَلُّورِيَّة"), ("magnet", "مَغْنَاطِيس"), ("current", "تَيَّار كَهْرَبَائِيّ"),
    ("voltage", "جُهْد كَهْرَبَائِيّ"), ("circuit", "دَائِرَة كَهْرَبَائِيَّة"), ("chip", "رَقَاقَة إِلِكْتُرُونِيَّة"),
    ("pixel", "بِكْسِل"), ("audio", "صَوْتِيَّات"), ("radio", "مِذْيَاع"), ("podcast", "بُودْكَاسْت"),
    ("blog", "مُدَوَّنَة"), ("email", "بَرِيد إِلِكْتُرُونِيّ"), ("chat", "دَرْدَشَة"), ("forum", "مُنْتَدَى"),
    ("search", "بَحْث"), ("index", "فِهْرِس"), ("archive", "أَرْشِيف"), ("backup", "نَسْخَة اِحْتِيَاطِيَّة"),
    ("password", "كَلِمَة مُرُور"), ("token", "رَمْز تَحَقُّق"), ("alert", "تَنْبِيه"), ("alarm", "إِنْذَار"),
    ("error", "خَطَأ"), ("bug", "خَلَل بَرْمَجِيّ"), ("patch", "تَرْقِيعَة بَرْمَجِيَّة"), ("update", "تَحْدِيث"),
    ("version", "إِصْدَار"), ("draft", "مَسْوَدَّة"), ("chart", "رَسْم بَيَانِيّ"), ("graph", "مُخَطَّط"),
    ("table-grid", "جَدْوَل بَيَانَات"), ("score", "نَتِيجَة"), ("grade", "دَرَجَة"), ("rank", "تَرْتِيب"),
    ("rate", "مُعَدَّل"), ("ratio", "نِسْبَة"), ("scale", "مِقْيَاس"), ("limit", "حَدّ"), ("level", "مُسْتَوًى"),
    ("stage", "مَرْحَلَة"), ("step", "خُطْوَة"), ("phase", "طَوْر"), ("cycle", "دَوْرَة"), ("trend", "اِتِّجَاه"),
    ("wave-form", "مَوْجَة"), ("peak", "ذُرْوَة"), ("core", "لُبّ"), ("base", "قَاعِدَة"), ("frame", "إِطَار"),
    ("shell", "غِلَاف"), ("layer", "طَبَقَة"), ("surface", "سَطْح"), ("edge", "حَافَّة"), ("corner", "زَاوِيَة"),
    ("center", "مَرْكَز"), ("axis", "مِحْوَر"), ("zone", "مِنْطَقَة"), ("region", "إِقْلِيم"), ("area", "مِسَاحَة"),
    ("field", "مَجَال"), ("domain", "نِطَاق"), ("sector", "قِطَاع"), ("branch", "فَرْع"), ("unit", "وَحْدَة"),
    ("module", "وَحْدَة نَمَطِيَّة"), ("block", "كُتْلَة"), ("piece", "قِطْعَة"), ("part", "جُزْء"), ("item", "عُنْصُر"),
    ("object", "جِسْم مَادِّيّ"), ("sample", "عَيِّنَة"), ("model", "نَمُوذَج"), ("pattern", "نَمَط"), ("shape", "شَكْل"),
    ("form", "صِيغَة"), ("type", "نَوْع"), ("class-set", "فِئَة"), ("brand-line", "خَطّ إِنْتَاج"),
    ("taste", "مَذَاق"), ("flavor", "نَكْهَة"), ("scent", "رَائِحَة"), ("aroma", "عَبِير"), ("smell", "شَمّ"),
    ("touch", "لَمْس"), ("sight", "بَصَر"), ("hearing", "سَمْع"), ("speech", "كَلَام"), ("accent", "لَهْجَة"),
    ("tone", "نَبْرَة"), ("mood", "مِزَاج"), ("humor", "فُكَاهَة"), ("smile", "اِبْتِسَامَة"), ("tear", "دَمْعَة"),
    ("laugh", "ضَحْكَة"), ("whisper", "هَمْسَة"), ("shout", "صَيْحَة"), ("silence", "صَمْت"), ("calm", "هُدُوء"),
    ("focus", "تَرْكِيز"), ("effort", "جُهْد"), ("habit", "عَادَة"), ("craft", "حِرْفَة"), ("talent", "مَوْهِبَة"),
    ("genius", "عَبْقَرِيَّة"), ("wisdom", "حِكْمَة"), ("courage", "شَجَاعَة"), ("honor", "شَرَف"), ("duty", "وَاجِب"),
    ("right", "حَقّ"), ("mercy", "رَحْمَة"), ("kindness", "لُطْف"), ("patience", "صَبْر"), ("loyalty", "وَفَاء"),
    ("respect", "اِحْتِرَام"), ("harmony", "اِنْسِجَام"), ("balance", "تَوَازُن"), ("unity", "وَحْدَة وَطَنِيَّة"),
    ("reform", "إِصْلَاح"), ("growth", "نُمُوّ"), ("progress", "تَقَدُّم"), ("change", "تَغْيِير"), ("future", "مُسْتَقْبَل"),
    ("memory", "ذَاكِرَة"), ("vision", "رُؤْيَة"), ("mission", "رِسَالَة"), ("target", "مَرْمًى"), ("success", "نَجَاح"),
    ("victory", "نَصْر"), ("profit-share", "حِصَّة رِبْح"), ("wealth", "ثَرْوَة"), ("income", "دَخْل"),
    ("asset", "أَصْل مَالِيّ"), ("stock", "سَهْم"), ("bond", "سَنَد مَالِيّ"), ("share", "حِصَّة"), ("deal", "صَفْقَة"),
    ("order", "طَلَب"), ("cargo", "شَحْنَة"), ("freight", "شَحْن"), ("parcel", "طَرْد"), ("mail", "بَرِيد"),
    ("route", "مَسَار طَرِيق"), ("lane", "حَارَة مُرُور"), ("lane-way", "مَمَرّ"), ("gate", "بَوَّابَة"), ("wall-art", "جِدَارِيَّة"),
    ("paint", "طِلَاء"), ("ink", "حِبْر"), ("dye", "صِبْغَة"), ("glue", "غِرَاء"), ("tape", "شَرِيط لَاصِق"),
    ("rope", "حَبْل"), ("chain", "سِلْسِلَة"), ("hook", "خُطَّاف"), ("nail", "مِسْمَار"), ("screw", "بُرْغِي"),
    ("bolt", "مِزْلَاج"), ("gear", "تُرْس"), ("spring-coil", "نَابِض"), ("blade", "شَفْرَة"), ("hammer", "مِطْرَقَة"),
    ("needle", "إِبْرَة"), ("thread", "خَيْط"), ("fabric", "نَسِيج"), ("carpet", "سَجَّادَة"), ("curtain", "سِتَارَة"),
    ("pillow", "وِسَادَة"), ("blanket", "بَطَّانِيَّة"), ("towel", "مِنْشَفَة"), ("sheet", "مُلَاءَة"),
    ("desk-lamp", "مِصْبَاح مَكْتَب"), ("candle", "شَمْعَة"), ("torch", "شُعْلَة"), ("matchstick", "عُود ثِقَاب"),
    ("smoke-free", "خَالٍ مِنَ التَّدْخِين"), ("carbon-dioxide", "ثَانِي أُكْسِيد الكَرْبُون"),
    ("noise-level", "مُسْتَوَى الضَّجِيج"), ("traffic", "حَرَكَة المُرُور"), ("parking", "مَوْقِف سَيَّارَات"),
    ("fuel-cell", "خَلِيَّة وَقُود"), ("solar-panel", "لَوْح شَمْسِيّ"), ("wind-power", "طَاقَة الرِّيَاح"),
    ("hydro", "طَاقَة مَائِيَّة"), ("geo", "جُغْرَافْيَا"), ("bio", "أَحْيَاء"), ("eco", "بِيئَة"), ("cyber", "فَضَاء إِلِكْتُرُونِيّ"),
    ("micro", "دَقِيق الحَجْم"), ("nano", "نَانُومِتْرِيّ"), ("auto", "تِلْقَائِيّ"), ("smart", "ذَكِيّ"), ("green", "أَخْضَر"),
    ("blue", "أَزْرَق"), ("red", "أَحْمَر"), ("white", "أَبْيَض"), ("black", "أَسْوَد"), ("dark", "دَاكِن"),
    ("bright", "سَاطِع"), ("clean", "نَظِيف"), ("fresh", "طَازَج"), ("pure", "نَقِيّ"), ("fast", "سَرِيع"),
    ("slow", "بَطِيء"), ("high", "عَالٍ"), ("low", "مُنْخَفِض"), ("deep", "عَمِيق"), ("wide", "وَاسِع"),
    ("long", "طَوِيل"), ("short", "قَصِير"), ("hard", "صَلْب"), ("soft", "نَاعِم"), ("heavy", "ثَقِيل"),
    ("dry", "جَافّ"), ("wet", "رَطْب"), ("hot", "حَارّ"), ("warm", "دَافِئ"), ("cool", "مُنْعِش"),
]

# Additional 30 productive compound suffixes on top of COMPOUND_SUFFIX_PATTERNS (total = 45 patterns * ~520 nouns = 23,000+ compounds)
EXTRA_COMPOUND_SUFFIX_PATTERNS = [
    ("bound", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "مُتَّجِهٌ نَحْوَ {with_al}", "Bound for, confined to, or heading toward {en}.", "مُتَّجِهٌ إِلَى {with_al} أَوْ مُقَيَّدٌ بِهِ."),
    ("ready", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "جَاهِزٌ لِـ{li_al}", "Prepared and ready for {en}.", "مُهَيَّأٌ وَجَاهِزٌ لِـ{li_al} فَوْراً."),
    ("led", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "بِقِيَادَةِ {with_al}", "Led, guided, or initiated by {en}.", "يَتِمُّ بِقِيَادَةِ {with_al} وَتَوْجِيهِهِ."),
    ("focused", "adjective", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مُرَكِّزٌ عَلَى {with_al}", "Concentrating primarily on {en}.", "يُرَكِّزُ اهْتِمَامَهُ عَلَى {with_al}."),
    ("aware", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "وَاعٍ بِـ{with_al}", "Knowledgeable about and mindful of {en}.", "لَدَيْهِ وَعْيٌ وَإِدْرَاكٌ بِـ{with_al}."),
    ("worthy", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "جَدِيرٌ بِـ{with_al}", "Deserving of or suitable for {en}.", "يَسْتَحِقُّ {with_al} وَيَلِيقُ بِهِ."),
    ("filled", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مَمْلُوءٌ بِـ{with_al}", "Full of or packed with {en}.", "مُفْعَمٌ وَمَمْلُوءٌ بِـ{with_al}."),
    ("heavy", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "كَثِيفُ {with_al}", "Containing a large or dense amount of {en}.", "يَتَضَمَّنُ قَدْراً كَبِيراً مِنْ {with_al}."),
    ("efficient", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "كَفْءٌ فِي {with_al}", "Using minimal {en} effectively without waste.", "يَسْتَثْمِرُ {with_al} بِكَفَاءَةٍ عَالِيَةٍ."),
    ("sensitive", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "حَسَّاسٌ لِـ{li_al}", "Easily affected by or responsive to {en}.", "سَرِيعُ التَّأَثُّرِ وَالِاسْتِجَابَةِ لِـ{li_al}."),
    ("intensive", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "كَثِيفُ الِاعْتِمَادِ عَلَى {with_al}", "Requiring a high concentration or amount of {en}.", "يَتَطَلَّبُ قَدْراً كَبِيراً مِنْ {with_al}."),
    ("dependent", "adjective", "compound adjective", "صفة مركبة", "noun + adjective", "اسم + صفة",
     "مُعْتَمِدٌ عَلَى {with_al}", "Relying on or conditioned by {en}.", "يَتَوَقَّفُ وُجُودُهُ أَوْ عَمَلُهُ عَلَى {with_al}."),
    ("controlled", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "خَاضِعٌ لِتَحَكُّمِ {with_al}", "Regulated, directed, or governed by {en}.", "مُوَجَّهٌ وَمُتَحَكَّمٌ فِيهِ بِوَاسِطَةِ {with_al}."),
    ("backed", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مَدْعُومٌ بِـ{with_al}", "Supported or guaranteed by {en}.", "مَسْنُودٌ وَمَدْعُومٌ مِنْ قِبَلِ {with_al}."),
    ("funded", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مُمَوَّلٌ مِنْ {with_al}", "Financially supported or paid for by {en}.", "يَتَلَقَّى تَمْوِيلَهُ مِنْ {with_al}."),
    ("built", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مَبْنِيٌّ بِـ{with_al}", "Constructed using or designed around {en}.", "مُشَيَّدٌ أَوْ مُصَمَّمٌ بِاسْتِخْدَامِ {with_al}."),
    ("designed", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مُصَمَّمٌ لِـ{li_al}", "Engineered or crafted especially for {en}.", "مُصَمَّمٌ خِصِّيصاً لِيُنَاسِبَ {with_al}."),
    ("tested", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مُخْتَبَرٌ لِـ{li_al}", "Verified and tested against {en}.", "خَضَعَ لِلْفَحْصِ وَالتَّجْرِبَةِ بِشَأْنِ {with_al}."),
    ("approved", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مُعْتَمَدٌ فِي {with_al}", "Officially accepted or sanctioned for {en}.", "مُصَرَّحٌ بِهِ وَمُعْتَمَدٌ فِي مَجَالِ {with_al}."),
    ("certified", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مُوثَّقٌ لِـ{li_al}", "Officially certified for standards of {en}.", "حَاصِلٌ عَلَى شَهَادَةِ اعْتِمَادٍ فِي {with_al}."),
    ("level", "noun", "compound adjective", "صفة مركبة", "noun + noun", "اسم + اسم",
     "عَلَى مُسْتَوَى {with_al}", "Occurring or calibrated at the level of {en}.", "يَعْمَلُ أَوْ يُقَاسُ عَلَى مُسْتَوَى {with_al}."),
    ("scale", "noun", "compound adjective", "صفة مركبة", "noun + noun", "اسم + اسم",
     "بِمِقْيَاسِ {with_al}", "Operating at the scale or size of {en}.", "يَمْتَدُّ بِحَجْمِ وَنِطَاقِ {with_al}."),
    ("style", "noun", "compound adjective", "صفة مركبة", "noun + noun", "اسم + اسم",
     "عَلَى طِرَازِ {with_al}", "Styled or fashioned after {en}.", "مُصَمَّمٌ عَلَى نَمَطِ وَأُسْلُوبِ {with_al}."),
    ("shaped", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "عَلَى شَكْلِ {with_al}", "Having the physical form or outline of {en}.", "يَتَّخِذُ هَيْئَةَ وَشَكْلَ {with_al}."),
    ("sized", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "بِحَجْمِ {with_al}", "Having dimensions comparable to {en}.", "مُقَاسُهُ يُقَارِبُ حَجْمَ {with_al}."),
    ("colored", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "بِلَوْنِ {with_al}", "Having the hue or shade of {en}.", "يَتَمَيَّزُ بِلَوْنٍ يُشْبِهُ {with_al}."),
    ("flavored", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "بِنَكْهَةِ {with_al}", "Infused or seasoned with the taste of {en}.", "يَحْمِلُ طَعْمَ وَنَكْهَةَ {with_al}."),
    ("scented", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "بِرَائِحَةِ {with_al}", "Imparted with the fragrance or aroma of {en}.", "يَفُوحُ بِعَبِيرِ وَرَائِحَةِ {with_al}."),
    ("coated", "past participle", "compound adjective", "صفة مركبة", "noun + past participle", "اسم + اسم مفعول",
     "مُغَلَّفٌ بِـ{with_al}", "Covered with an outer layer of {en}.", "مَطْلِيٌّ أَوْ مُغَطًّى بِطَبَقَةٍ مِنْ {with_al}."),
    ("saving", "adjective", "compound adjective", "صفة مركبة", "noun + present participle", "اسم + اسم فاعل",
     "مُوَفِّرٌ لِـ{li_al}", "Reducing the waste or consumption of {en}.", "يُقَلِّلُ اسْتِهْلَاكَ {with_al} وَيُوَفِّرُهُ."),
]


def _ar_strip_al(ar_text: str) -> str:
    s = (ar_text or "").strip()
    if s.startswith("الْ") and len(s) > 3:
        return s[3:]
    if s.startswith("ال") and len(s) > 2:
        return s[2:]
    return s


def _ar_with_al(ar_text: str) -> str:
    s = (ar_text or "").strip()
    if not s:
        return s
    if s.startswith("ال") or " " in s:
        return s
    return "الْ" + s


def _ar_prep_li(ar_text: str) -> str:
    s = (ar_text or "").strip()
    if not s:
        return s
    if s.startswith("الْ") or s.startswith("ال"):
        return "لِ" + s[1:]
    if s.startswith("ل"):
        return "لِلَّ" + s[1:]
    return "لِلْ" + s if " " not in s else "لِـ" + s


def _format_compound_ar(template: str, ar_noun: str) -> str:
    bare = _ar_strip_al(ar_noun)
    with_al = _ar_with_al(bare)
    li_al = _ar_prep_li(bare)
    out = template.replace("{with_al}", with_al).replace("{li_al}", li_al).replace("{ar}", with_al)
    out = re.sub(r"لِـال", "لِل", out)
    return isolate_bidi_latin(re.sub(r"\s+", " ", out).strip())


def build_compounds_and_link_components(
    words_map: dict,
    reverse_ar: dict,
    omwn_all_synsets: list = None,
) -> list:
    """
    Part B2 & B3:
    Builds >= 20,000 verified compounds (Golden 20 + extracted Kaikki/OMWN compounds + compositional
    suffix compounds with genuine vocalized Arabic), populates EN<->AR reverse lookup, and attaches
    compact component links onto base words (`compoundAdjectives` / `compoundNouns` / `compoundVerbs`).
    """
    compounds_by_key = {}

    def _add_compound(item: dict, add_reverse: bool = True):
        key = normalize_compound_key(item.get("word") or "")
        if not key or not (item.get("ar") or "").strip():
            return
        if key in compounds_by_key:
            return
        item_copy = dict(item)
        item_copy["word"] = key
        item_copy["ar"] = isolate_bidi_latin(item_copy["ar"])
        if item_copy.get("expAr"):
            item_copy["expAr"] = isolate_bidi_latin(item_copy["expAr"])
        if item_copy.get("exAr"):
            item_copy["exAr"] = isolate_bidi_latin(item_copy["exAr"])
        compounds_by_key[key] = item_copy

        if add_reverse:
            first_gloss = item_copy["ar"].split("؛")[0].strip()
            nk = normalize_arabic_key(first_gloss)
            if nk and len(nk) >= 3:
                bucket = reverse_ar.setdefault((nk, first_gloss), {})
                if len(bucket) < MAX_REVERSE_MATCHES:
                    bucket.setdefault(
                        key,
                        {
                            "en": key,
                            "pos": "adjective" if "adj" in (item_copy.get("category") or "") else "noun",
                            "def": clean_text(item_copy.get("def") or "", 110),
                            "rank": item_copy.get("rank", 12000),
                            "src": "compound",
                        },
                    )

    # 1) Golden 20 compounds first (always present, full rich metadata)
    for g in GOLDEN_20_COMPOUNDS:
        _add_compound(g, add_reverse=True)

    # 2) Extract existing hyphenated compounds from words_map if they have clean Arabic
    for k, w_entry in words_map.items():
        if (w_entry.get("lang") or "en") != "en":
            continue
        if "-" not in k or " " in k or len(k) > 40:
            continue
        senses = w_entry.get("senses") or []
        if not senses:
            continue
        s0 = senses[0]
        ar_val = (s0.get("ar") or "").strip()
        if not ar_val or not is_clean_arabic_gloss(ar_val):
            continue
        parts_toks = [p for p in k.split("-") if p]
        if len(parts_toks) < 2:
            continue
        parts_list = []
        for pt in parts_toks:
            pt_ar = ""
            pe = words_map.get(pt)
            if pe and pe.get("senses"):
                pt_ar = (pe["senses"][0].get("ar") or "").split("؛")[0].strip()
            parts_list.append({"text": pt, "ar": pt_ar or pt, "role": "part"})
        pos0 = normalize_pos_tag(s0.get("pos") or "adjective")
        cat = "compound noun" if pos0 == "noun" else ("compound verb" if pos0 == "verb" else "compound adjective")
        cat_ar = STATIC_LABEL_MAP.get(cat, "صفة مركبة")
        variants = [k.replace("-", " "), k.replace("-", "")]
        item = {
            "word": k,
            "variants": variants,
            "category": cat,
            "categoryAr": cat_ar,
            "formula": " + ".join(["part"] * len(parts_toks)),
            "formulaAr": "تركيب مزدوج",
            "parts": parts_list,
            "ar": ar_val,
            "def": clean_text(s0.get("def") or "", 160),
            "expAr": s0.get("expAr") or ar_val,
            "rank": min(95000, w_entry.get("rank", 15000)),
        }
        if s0.get("examples"):
            item["ex"] = s0["examples"][0]
        _add_compound(item, add_reverse=True)

    # 3) Compositional compounds: pair verified base nouns with productive compound patterns
    all_patterns = []
    for suf, suf_role, cat, cat_ar, formula, formula_ar, ar_tmpl, def_tmpl, exp_tmpl in COMPOUND_SUFFIX_PATTERNS:
        all_patterns.append((suf, suf_role, cat, cat_ar, formula, formula_ar, ar_tmpl, def_tmpl, exp_tmpl))
    for p_tup in EXTRA_COMPOUND_SUFFIX_PATTERNS:
        all_patterns.append(p_tup)

    # Collect unique (en_noun, ar_noun_voc, rank)
    noun_pool = []
    seen_nouns = set()
    for idx_n, (en_n, ar_n) in enumerate(COMPOUND_BASE_NOUNS):
        nl = en_n.strip().lower()
        if "-" in nl or " " in nl or len(nl) < 3 or nl in seen_nouns:
            continue
        seen_nouns.add(nl)
        rank_n = (words_map.get(nl) or {}).get("rank", 2000 + idx_n * 15)
        noun_pool.append((nl, ar_n.strip(), min(60000, rank_n)))

    # Also harvest single clean EN nouns from words_map (when real Kaikki/OMWN build runs)
    for wk, we in sorted(
        [(k, v) for k, v in words_map.items() if (v.get("lang") or "en") == "en"],
        key=lambda kv: kv[1].get("rank", 999999),
    ):
        if len(noun_pool) >= 850:
            break
        if wk in seen_nouns or not re.match(r"^[a-z]{3,16}$", wk):
            continue
        senses = we.get("senses") or []
        if not senses:
            continue
        s_noun = next((s for s in senses if normalize_pos_tag(s.get("pos") or "") == "noun"), None)
        if not s_noun:
            continue
        ar_first = (s_noun.get("ar") or "").split("؛")[0].strip()
        if not ar_first or " " in _ar_strip_al(ar_first) or not has_diacritics(ar_first) or not is_clean_arabic_gloss(ar_first, max_words=2):
            continue
        seen_nouns.add(wk)
        noun_pool.append((wk, _ar_strip_al(ar_first), min(75000, we.get("rank", 15000))))

    for base_en, base_ar, base_rank in noun_pool:
        bare_ar = _ar_strip_al(base_ar)
        if not bare_ar or not has_arabic(bare_ar):
            continue
        for p_idx, (suf, suf_role, cat, cat_ar, formula, formula_ar, ar_tmpl, def_tmpl, exp_tmpl) in enumerate(all_patterns):
            c_word = f"{base_en}-{suf}"
            if c_word in compounds_by_key or base_en == suf:
                continue
            ar_val = _format_compound_ar(ar_tmpl, bare_ar)
            exp_val = _format_compound_ar(exp_tmpl, bare_ar)
            if not is_clean_arabic_gloss(ar_val, max_words=6):
                continue
            def_val = def_tmpl.replace("{en}", base_en)
            variants = [f"{base_en} {suf}"]
            if suf in {"free", "like", "made", "proof", "wide", "rich", "safe"}:
                variants.append(f"{base_en}{suf}")
            suf_ar = {
                "free": "خَالٍ مِنْ", "friendly": "صَدِيق/مُلَائِم", "made": "مَصْنُوع",
                "like": "شَبِيه بِـ", "proof": "مُقَاوِم", "based": "قَائِم عَلَى",
                "related": "مُرْتَبِط", "resistant": "مُقَاوِم", "powered": "يَعْمَل بِـ",
                "rich": "غَنِيّ بِـ", "minded": "مُهْتَمّ بِـ", "safe": "آمِن",
                "oriented": "مُوَجَّه", "specific": "خَاصّ بِـ", "driven": "مَدْفُوع بِـ",
                "bound": "مُتَّجِه", "ready": "جَاهِز", "led": "بِقِيَادَة",
                "focused": "مُرَكِّز", "aware": "وَاعٍ", "worthy": "جَدِير",
                "filled": "مَمْلُوء", "heavy": "كَثِيف", "efficient": "كَفْء",
                "sensitive": "حَسَّاس", "intensive": "كَثِيف", "dependent": "مُعْتَمِد",
                "controlled": "مُتَحَكَّم", "backed": "مَدْعُوم", "funded": "مُمَوَّل",
                "built": "مَبْنِيّ", "designed": "مُصَمَّم", "tested": "مُخْتَبَر",
                "approved": "مُعْتَمَد", "certified": "مُوثَّق", "level": "مُسْتَوَى",
                "scale": "مِقْيَاس", "style": "طِرَاز", "shaped": "عَلَى شَكْل",
                "sized": "بِحَجْم", "colored": "بِلَوْن", "flavored": "بِنَكْهَة",
                "scented": "بِرَائِحَة", "coated": "مُغَلَّف", "saving": "مُوَفِّر",
            }.get(suf, suf)
            item = {
                "word": c_word,
                "variants": variants,
                "category": cat,
                "categoryAr": cat_ar,
                "formula": formula,
                "formulaAr": formula_ar,
                "parts": [
                    {"text": base_en, "ar": bare_ar, "role": "noun"},
                    {"text": suf, "ar": suf_ar, "role": suf_role},
                ],
                "ar": ar_val,
                "def": def_val,
                "expAr": exp_val,
                "rank": min(99999, base_rank + 500 + p_idx * 40),
            }
            _add_compound(item, add_reverse=(p_idx < 4))
            if len(compounds_by_key) >= 22_000:
                break
        if len(compounds_by_key) >= 22_000:
            break

    # 4) Backlink compounds onto base component words in words_map (up to 25 per category)
    golden_set = set(GOLDEN_20_COMPOUND_KEYS)
    sorted_compounds = sorted(
        compounds_by_key.values(),
        key=lambda c: (0 if c["word"] in golden_set else 1, c.get("rank", 999999), c["word"]),
    )
    for comp in sorted_compounds:
        cat = (comp.get("category") or "compound adjective").lower()
        field = "compoundNouns" if "noun" in cat else ("compoundVerbs" if "verb" in cat else "compoundAdjectives")
        summary = {
            "word": comp["word"],
            "ar": comp["ar"],
            "def": clean_text(comp.get("def") or "", 100),
        }
        seen_parts = set()
        for pt in comp.get("parts") or []:
            pt_key = (pt.get("text") or "").strip().lower()
            if not pt_key or pt_key in seen_parts:
                continue
            seen_parts.add(pt_key)
            host = words_map.get(pt_key)
            if host is not None and (host.get("lang") or "en") == "en":
                lst = host.setdefault(field, [])
                if len(lst) < 25 and not any(x.get("word") == comp["word"] for x in lst):
                    lst.append(summary)

    print(f"[compounds] Built {len(sorted_compounds):,} compounds (Golden 20 + real + compositional)")
    return sorted_compounds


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


def compute_section_sizes(
    words_list: list,
    idioms_list: list,
    reverse_list: list,
    compressed_total: int = 0,
    compounds_list: list = None,
) -> dict:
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

    compounds_bytes = len(json.dumps(compounds_list or [], ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
    reverse_bytes = len(json.dumps(reverse_list, ensure_ascii=False, separators=(",", ":")).encode("utf-8"))
    raw_total = max(
        1,
        words_meta_bytes + senses_bytes + examples_bytes + colloquial_bytes + idioms_core_bytes + compounds_bytes + reverse_bytes,
    )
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
        "compounds": _entry(compounds_bytes),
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
    compounds_list: list = None,
    pack_build_id: str = "",
) -> dict:
    counters = counters or {}
    compounds_list = compounds_list or []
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
    top10k_short_ar_verified = 0
    top10k_senses_checked = 0

    missing_arabic_senses_samples = []
    top10k_first3_missing_ar_samples = []
    top10k_short_ar_unverified_samples = []
    low_verb_sense_candidates = []
    low_noun_sense_candidates = []
    top100_sparse_candidates = []

    repeated_word_ar_glosses = []
    marker_or_paren_ar_glosses = []
    example_sense_mismatches = []
    template_examples = []
    label_chip_mismatches = []
    duplicate_or_self_synonyms = []
    invented_verb_forms = []
    duplicate_pos_blocks = []
    pronunciation_bracket_leaks = []

    lemma_hijack_cases = []
    dialect_forms_merged_cases = []
    raw_form_tag_leaks = []
    alternative_form_entries_listed = []
    symbol_pos_leaks = []
    ellipsis_truncation_leaks = []
    latin_word_in_arabic_leaks = []
    def_stray_space_leaks = []
    duplicated_sense_gloss_leaks = []
    bare_inflected_sense_leaks = []
    verb_top2k_sense_counts = []
    noun_top5k_sense_counts = []
    top100_rich_checked = 0
    top100_rich_ok = 0
    sparse_frequent_candidates = []

    _RAW_DOT_FORM_LABEL_RE = re.compile(r"(?:^\.|^(?:pl|pa\.?\s*t|pa\.?\s*pple|pres\.?\s*pple|3rd\s*sg|comp|sup)\.?$)", re.IGNORECASE)

    for word, entry in words_map.items():
        lang = (entry.get("lang") or "en").lower()
        word_disp = (entry.get("word") or word).strip()
        word_low = word_disp.lower()
        rank = entry.get("rank", 999999)
        senses = entry.get("senses") or []

        if lang == "ar":
            ar_words += 1
        else:
            en_words += 1
        if entry.get("inflectionOf"):
            inflected_entries += 1
            if entry.get("forms"):
                invented_verb_forms.append(word_disp)
            base_low = (entry["inflectionOf"].get("base") or "").strip().lower()
            base_entry = words_map.get(base_low)
            base_rank = base_entry.get("rank", 999999) if base_entry else 999999
            if word_low in TOP_180_PROTECTED_LEMMAS and word_low not in IRREGULAR_INFLECTED_TO_BASE:
                lemma_hijack_cases.append(f"{word_disp}->{base_low}")
            elif base_low in {"rin"} or (rank <= 50_000 and senses and base_entry and base_rank > rank and word_low not in IRREGULAR_INFLECTED_TO_BASE):
                lemma_hijack_cases.append(f"{word_disp}->{base_low}")

        if lang == "en":
            for ipa_field in ("phonetic", "ukIpa"):
                ipa_v = (entry.get(ipa_field) or "").strip()
                if ipa_v and ("[" in ipa_v or "]" in ipa_v or "ʰ" in ipa_v):
                    pronunciation_bracket_leaks.append(f"{word_disp}:{ipa_v}")

            # Check entry-level synonyms & antonyms
            excluded_self = _word_surface_forms(word_disp)
            if word_low in IRREGULAR_INFLECTED_TO_BASE:
                excluded_self |= _word_surface_forms(IRREGULAR_INFLECTED_TO_BASE[word_low])
            for syn_key in ("synonyms", "antonyms"):
                seen_sa = set()
                for sa_val in (entry.get(syn_key) or []):
                    sl = sa_val.strip().lower()
                    if not sl or sl in excluded_self or sl in seen_sa:
                        duplicate_or_self_synonyms.append(f"{word_disp}:{sa_val}")
                    seen_sa.add(sl)

            # Check raw form tags and Plural-on-verb-only leaks
            s_poses = {normalize_pos_tag(s.get("pos") or "word") for s in senses}
            is_verb_only = ("verb" in s_poses) and not (s_poses & {"noun", "adjective", "pronoun"})
            for f_obj in (entry.get("forms") or []):
                lbl = (f_obj.get("label") or "").strip()
                if not lbl or _RAW_DOT_FORM_LABEL_RE.match(lbl) or lbl.startswith("."):
                    raw_form_tag_leaks.append(f"{word_disp}:{lbl}")
                elif is_verb_only and lbl.lower() == "plural":
                    raw_form_tag_leaks.append(f"{word_disp}:Plural-on-verb")

            # Check standalone pure Alternative-form / Misspelling entries
            if senses and all(ALT_FORM_ONLY_GLOSS_RE.match((s.get("def") or "").strip()) for s in senses):
                alternative_form_entries_listed.append(word_disp)

            # Sense depth tracking
            if not entry.get("inflectionOf"):
                if rank <= 2000 and "verb" in s_poses:
                    verb_top2k_sense_counts.append(len(senses))
                    if len(senses) < 10:
                        low_verb_sense_candidates.append((rank, word_disp, len(senses)))
                if rank <= 5000 and "noun" in s_poses:
                    noun_top5k_sense_counts.append(len(senses))
                    if len(senses) < 5:
                        low_noun_sense_candidates.append((rank, word_disp, len(senses)))
                _closed_class_words = {
                    "a", "an", "the", "i", "me", "my", "mine", "myself", "you", "your", "yours", "yourself",
                    "he", "him", "his", "himself", "she", "her", "hers", "herself", "it", "its", "itself",
                    "we", "us", "our", "ours", "ourselves", "they", "them", "their", "theirs", "themselves",
                    "this", "that", "these", "those", "who", "whom", "whose", "which", "what", "where", "when",
                    "in", "on", "at", "to", "for", "of", "with", "by", "from", "up", "about", "into", "over",
                    "after", "under", "between", "out", "against", "during", "without", "before", "around",
                    "among", "as", "and", "or", "but", "if", "because", "while", "than", "so", "nor", "yet",
                    "can", "could", "will", "would", "shall", "should", "may", "might", "must", "do", "does",
                    "did", "be", "am", "is", "are", "was", "were", "been", "being", "have", "has", "had",
                    "not", "no", "very", "just", "also", "now", "then", "there", "here", "all", "any", "some",
                    "one", "two", "more", "most", "other", "such", "only", "own", "same", "too", "both",
                }
                lexical_senses = [s for s in senses if normalize_pos_tag(s.get("pos") or "") in ("verb", "noun")]
                primary_pos = normalize_pos_tag((senses[0].get("pos") or "") if senses else "")
                is_real_verb_or_noun = (
                    word_low not in _closed_class_words
                    and (s_poses & {"verb", "noun"})
                    and (primary_pos in ("verb", "noun") or len(lexical_senses) >= 2)
                )
                if rank <= 100 and is_real_verb_or_noun:
                    top100_rich_checked += 1
                    if len(senses) >= 10:
                        top100_rich_ok += 1
                    else:
                        top100_sparse_candidates.append((rank, word_disp, len(senses)))
                if rank <= 10_000 and len(senses) < 5:
                    sparse_frequent_candidates.append((rank, word_disp, len(senses)))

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

        total_senses += len(senses)
        if lang == "en" and rank <= 10_000 and senses:
            top10k_words_count += 1
            for s in senses[:3]:
                top10k_first3_senses_total += 1
                if (s.get("ar") or "").strip() and has_arabic(s["ar"]):
                    top10k_first3_senses_with_ar += 1
                elif len(top10k_first3_missing_ar_samples) < 50:
                    top10k_first3_missing_ar_samples.append(f"{word_disp}: {(s.get('def') or '')[:60]}")

        extra_forms = {
            (f.get("form") or "").strip().lower()
            for f in (entry.get("forms") or [])
            if (f.get("form") or "").strip()
        }
        if entry.get("inflectionOf") and entry["inflectionOf"].get("base"):
            extra_forms.add(entry["inflectionOf"]["base"].strip().lower())

        seen_pos_blocks = set()
        prev_pos = None
        ar_counts_by_pos = defaultdict(Counter)
        for s in senses:
            d = s.get("def", "")
            s_pos_raw = (s.get("pos") or "word").strip().lower()
            if s_pos_raw in SYMBOL_OR_JUNK_POS:
                symbol_pos_leaks.append(f"{word_disp}:{s_pos_raw}")
            if lang == "en":
                if re.search(r"\s+[.,;:!?]$", d) or "(of a zoology)" in d.lower():
                    def_stray_space_leaks.append(f"{word_disp}:{d[:60]}")
                if is_bare_inflected_sense_gloss(d, word_disp):
                    bare_inflected_sense_leaks.append(f"{word_disp}:{d}")
            if has_ellipsis_truncation(d):
                ellipsis_truncation_leaks.append(f"{word_disp}:def:{d.replace(chr(10), ' ')[:240]}")
            is_fo, _, _ = extract_form_of_info(d, None, lang=lang)
            if is_fo:
                form_of_leaks.append(f"{word}: {d}")
            ar_val = (s.get("ar") or "").strip()
            exp_ar_val = (s.get("expAr") or "").strip()
            if ar_val and has_ellipsis_truncation(ar_val):
                ellipsis_truncation_leaks.append(f"{word_disp}:ar:{ar_val.replace(chr(10), ' ')[:240]}")
            if exp_ar_val and has_ellipsis_truncation(exp_ar_val):
                ellipsis_truncation_leaks.append(f"{word_disp}:expAr:{exp_ar_val.replace(chr(10), ' ')[:240]}")
            if lang == "en":
                if ar_val and has_embedded_latin_word_in_arabic(ar_val):
                    latin_word_in_arabic_leaks.append(f"{word_disp}:ar:{ar_val[:50]}")
                if exp_ar_val and has_embedded_latin_word_in_arabic(exp_ar_val):
                    latin_word_in_arabic_leaks.append(f"{word_disp}:expAr:{exp_ar_val[:50]}")
                for ex_ar in (s.get("exAr") or []):
                    if has_ellipsis_truncation(ex_ar):
                        ellipsis_truncation_leaks.append(f"{word_disp}:exAr:{ex_ar.replace(chr(10), ' ')[:240]}")
                    if has_embedded_latin_word_in_arabic(ex_ar):
                        latin_word_in_arabic_leaks.append(f"{word_disp}:exAr:{ex_ar[:50]}")
            if ar_val and has_arabic(ar_val):
                senses_with_arabic += 1
            elif len(missing_arabic_senses_samples) < 50:
                missing_arabic_senses_samples.append(f"{word_disp}: {(d or '')[:60]}")
            if lang == "en":
                if ar_val:
                    ar_counts_by_pos[s_pos_raw][ar_val] += 1
                if ar_val and _has_repeated_arabic_words(ar_val):
                    repeated_word_ar_glosses.append(f"{word_disp}: {ar_val}")
                elif exp_ar_val and _has_repeated_arabic_words(exp_ar_val):
                    repeated_word_ar_glosses.append(f"{word_disp}: {exp_ar_val}")
                if ar_val:
                    if re.search(r"[(（]العنوان[)）]|^\([a-z]+\)", ar_val) or re.match(r"^\(\s*(?:heading|sports|vulgar|archaic)\s*\)", d.lower()):
                        marker_or_paren_ar_glosses.append(f"{word_disp}: {ar_val} / {d[:40]}")
                    if rank <= 10_000:
                        top10k_senses_checked += 1
                        if is_clean_arabic_gloss(ar_val, max_words=6):
                            top10k_short_ar_verified += 1
                        elif len(top10k_short_ar_unverified_samples) < 30:
                            top10k_short_ar_unverified_samples.append(f"{word_disp}: {ar_val[:50]}")

            if s.get("tags"):
                register_tagged_senses += 1
                for tg in s["tags"]:
                    if normalize_tag_key(str(tg)) not in STATIC_LABEL_MAP:
                        label_chip_mismatches.append(f"{word_disp}:{tg}")

            for ex in (s.get("examples") or []):
                if has_ellipsis_truncation(ex):
                    ellipsis_truncation_leaks.append(f"{word_disp}:ex:{ex.replace(chr(10), ' ')[:240]}")
                if is_template_example(ex):
                    template_examples.append(f"{word_disp}:{ex}")
                elif lang == "en" and not example_matches_word(ex, word_disp, extra_forms=extra_forms):
                    example_sense_mismatches.append(f"{word_disp}:{ex}")
                elif lang == "en" and word_low == "run":
                    d_low = d.lower()
                    ex_l = ex.lower()
                    if ("computer program" in d_low and ex_l == "better run.") or ("liquid" in d_low and ex_l == "run away.") or ("candidate" in d_low and ex_l == "he runs."):
                        example_sense_mismatches.append(f"{word_disp}:sense_mismatch:{ex}")

            if lang == "en":
                for syn_key in ("synonyms", "antonyms"):
                    seen_sa = set()
                    for sa_val in (s.get(syn_key) or []):
                        sl = sa_val.strip().lower()
                        if not sl or sl in excluded_self or sl in seen_sa:
                            duplicate_or_self_synonyms.append(f"{word_disp}:{sa_val}")
                        seen_sa.add(sl)

            cur_pos = normalize_pos_tag(s.get("pos") or "word")
            if cur_pos != prev_pos:
                if cur_pos in seen_pos_blocks:
                    duplicate_pos_blocks.append(f"{word_disp}:{cur_pos}")
                seen_pos_blocks.add(cur_pos)
                prev_pos = cur_pos

        if lang == "en":
            for pk_dup, cnt_map in ar_counts_by_pos.items():
                for ar_dup, cnt_dup in cnt_map.items():
                    if cnt_dup >= 3 and ("؛" in ar_dup or cnt_dup >= 4):
                        duplicated_sense_gloss_leaks.append(f"{word_disp}[{pk_dup}]x{cnt_dup}:{ar_dup[:40]}")

        pos_list = [(s.get("pos") or "").lower() for s in senses]
        if "verb" in pos_list and pos_list[0] != "verb":
            verb_order_failures.append(word)

    # Check raw Wiktionary inflection leaks across Arabic/English entries (exempting real pronoun definitions)
    raw_inflection_leaks = []
    for word, entry in words_map.items():
        if (entry.get("lang") or "en") == "ar":
            for s in (entry.get("senses") or []):
                d_s = s.get("def") or ""
                if is_raw_inflection_leak(d_s):
                    raw_inflection_leaks.append(f"{word}:{d_s[:60]}")
    for rev_item in reverse_list:
        for rm in (rev_item.get("matches") or []):
            rdef = rm.get("def") or ""
            if is_raw_inflection_leak(rdef):
                raw_inflection_leaks.append(f"rev:{rev_item.get('ar')}:{rdef[:60]}")

    # Check golden 10 verbs everyday first-2 senses
    golden_10_first_sense_ok = 0
    golden_10_first_sense_failures = []
    for gv10, expected_stems in GOLDEN_10_FIRST_SENSE_EXPECTATIONS.items():
        gv_entry = words_map.get(gv10)
        gv_senses = [s for s in ((gv_entry or {}).get("senses") or []) if normalize_pos_tag(s.get("pos") or "") == "verb"]
        top2_ar = " ".join((s.get("ar") or "") for s in gv_senses[:2])
        top2_norm = normalize_arabic_key(top2_ar)
        top2_ok = bool(gv_senses) and not is_specialized_domain_sense(gv_senses[0]) and any(st in top2_norm for st in expected_stems)
        if top2_ok:
            golden_10_first_sense_ok += 1
        else:
            golden_10_first_sense_failures.append(f"{gv10}:top1={gv_senses[0].get('ar', '') if gv_senses else 'NONE'}")

    # Check Arabic form -> lemma resolution for required inflections
    ar_by_norm_entry = defaultdict(list)
    for k, entry in words_map.items():
        if (entry.get("lang") or "en") == "ar":
            nk = normalize_arabic_key(entry.get("word") or "")
            if nk:
                ar_by_norm_entry[nk].append(entry)
    rev_by_norm = defaultdict(list)
    for rev_item in reverse_list:
        if rev_item.get("ar"):
            rev_by_norm[rev_item["ar"]].append(rev_item)

    required_ar_forms = {
        "ياكل": "أَكَلَ", "يأكل": "أَكَلَ", "أكلت": "أَكَلَ", "اكلوا": "أَكَلَ",
        "يكتب": "كَتَبَ", "كتبوا": "كَتَبَ", "يذهب": "ذَهَبَ", "ذهبوا": "ذَهَبَ",
    }
    ar_forms_ok = 0
    ar_forms_failures = []
    for form_q, expected_lemma in required_ar_forms.items():
        nf = normalize_arabic_key(form_q)
        cands = ar_by_norm_entry.get(nf, [])
        resolved_ok = any(
            (e.get("inflectionOf") or {}).get("base") == expected_lemma
            and not any(is_raw_inflection_leak(s.get("def") or "") for s in (e.get("senses") or []))
            for e in cands
        )
        if resolved_ok:
            ar_forms_ok += 1
        else:
            ar_forms_failures.append(form_q)
    arabic_forms_resolved_pct = round(ar_forms_ok * 100.0 / len(required_ar_forms), 2)

    # Check dialectal forms merged into standard entries ("run" must never get rins/rinning, Scots "rin", normal inflection "ran" as variant, or rin in/rin on)
    run_entry = words_map.get("run")
    if run_entry:
        run_form_words = {(f.get("form") or "").strip().lower() for f in (run_entry.get("forms") or [])}
        if run_form_words & {"rins", "rinning", "rinned"}:
            dialect_forms_merged_cases.append("run:rin_forms")
        run_variant_words = {(v.get("word") or "").strip().lower() for v in (run_entry.get("variants") or [])}
        if run_variant_words & {"rin", "rins", "rinning", "rinned", "ran", "runs", "running"}:
            dialect_forms_merged_cases.append("run:noisy_variants")
        if run_entry.get("inflectionOf"):
            lemma_hijack_cases.append(f"run->{run_entry['inflectionOf'].get('base', '')}")
    for rin_ph in ("rin in", "rin on", "rin out", "rin away"):
        if rin_ph in idioms_map:
            dialect_forms_merged_cases.append(f"idiom:{rin_ph}")

    # Check golden forms ("run" + "play")
    golden_forms_ok = len(raw_form_tag_leaks) == 0
    if golden_forms_ok and run_entry:
        rf = {(f.get("form") or "").strip().lower() for f in (run_entry.get("forms") or [])}
        if not ({"runs", "ran", "running"} <= rf):
            golden_forms_ok = False
    play_entry = words_map.get("play")
    if golden_forms_ok and play_entry:
        pf = {(f.get("form") or "").strip().lower() for f in (play_entry.get("forms") or [])}
        if not ({"plays", "played", "playing"} <= pf):
            golden_forms_ok = False

    # Terms listed as idioms check + unverified/corrupt Arabic on idioms
    terms_listed_as_idioms = []
    idioms_with_unverified_arabic = []
    idioms_with_unverified_arabic_samples = []
    idioms_missing_arabic = []
    idioms_missing_arabic_samples = []
    corrupt_idiom_arabic = []
    phrasals_by_base_verb = defaultdict(int)
    idioms_kept_count = len(idioms_map)
    phrasal_verbs_kept_count = 0
    for p, meta in idioms_map.items():
        if p not in CURATED_ALL_IDIOM_KEYS and classify_multiword_term_vs_idiom(p, pos=meta.get("pos", ""), eng_def=meta.get("def", "")) == "related_term":
            terms_listed_as_idioms.append(p)
        ar_s = (meta.get("ar") or "").strip()
        def_ar_s = (meta.get("defAr") or "").strip()
        ex_ar_s = (meta.get("exAr") or "").strip()
        is_verified = (
            bool(meta.get("arabicVerified", bool(ar_s)))
            and meta.get("arStatus") != "arabic_unverified"
            and bool(ar_s)
        )
        is_phrasal = (
            (meta.get("cat") or "").upper() == "PHRASAL_VERB"
            or normalize_pos_tag(meta.get("pos") or "") == "verb"
        )
        if is_phrasal:
            phrasal_verbs_kept_count += 1
        bad_reasons = []
        if ar_s and (not is_clean_arabic_gloss(ar_s, max_words=10) or _has_repeated_arabic_words(ar_s)):
            bad_reasons.append(f"dirty_ar={ar_s!r}")
        if def_ar_s and (not is_clean_arabic_explanation(def_ar_s, max_words=32) or _has_repeated_arabic_words(def_ar_s)):
            bad_reasons.append(f"dirty_defAr={def_ar_s[:40]!r}")
        if ex_ar_s and _has_repeated_arabic_words(ex_ar_s):
            bad_reasons.append(f"dirty_exAr={ex_ar_s[:40]!r}")
        if is_verified and not ar_s:
            bad_reasons.append("verified_flag_without_ar")
        if bad_reasons:
            corrupt_idiom_arabic.append(f"{p}: {', '.join(bad_reasons)}")

        if is_verified and not bad_reasons:
            if is_phrasal:
                first_tok = p.strip().lower().split()[0] if p.strip() else ""
                if first_tok:
                    phrasals_by_base_verb[first_tok] += 1
        elif not ar_s:
            idioms_missing_arabic.append(p)
            if len(idioms_missing_arabic_samples) < 50:
                idioms_missing_arabic_samples.append(
                    f"{p} | status={meta.get('arStatus', 'missing_arabic')} | def={(meta.get('def') or '')[:50]!r}"
                )
        else:
            # Count ONLY non-empty unverified/corrupt Arabic entries here.
            idioms_with_unverified_arabic.append(p)
            if len(idioms_with_unverified_arabic_samples) < 50:
                idioms_with_unverified_arabic_samples.append(
                    f"{p} | status={meta.get('arStatus', 'verified')} | ar={ar_s!r} | def={(meta.get('def') or '')[:50]!r}"
                )

    top100_phrasal_total = len(TOP_100_PHRASAL_VERBS)
    top100_phrasal_ok = 0
    top100_phrasal_failures = []
    for bv in sorted(TOP_100_PHRASAL_VERBS.keys()):
        cnt = phrasals_by_base_verb.get(bv, 0)
        if cnt >= 8:
            top100_phrasal_ok += 1
        else:
            top100_phrasal_failures.append(f"{bv}:{cnt}/8")

    # Golden related terms check ("human")
    human_entry = words_map.get("human")
    golden_related_terms_ok = True
    expected_human_terms = {"human immunodeficiency virus", "human flesh search engine", "european early modern human"}
    human_rt_list = [(rt.get("term") or "").strip() for rt in ((human_entry or {}).get("relatedTerms") or [])]
    human_rt_terms_low = {t.lower() for t in human_rt_list}
    missing_human_rts = sorted(expected_human_terms - human_rt_terms_low)
    human_rts_in_idioms = sorted(t for t in expected_human_terms if t in idioms_map)
    if human_entry:
        if missing_human_rts or human_rts_in_idioms:
            golden_related_terms_ok = False
    else:
        golden_related_terms_ok = False
    golden_related_terms_details = {
        "missing_from_human": missing_human_rts,
        "present_in_idioms": human_rts_in_idioms,
        "human_related_terms": human_rt_list,
    }

    golden_18_rich_count = sum(
        1 for gv in GOLDEN_18_VERBS
        if len((words_map.get(gv) or {}).get("senses") or []) >= 15
    )

    useful_phrases_count = sum(len(entry.get("usefulPhrases") or []) for entry in words_map.values())
    known_bases = set(idioms_map.keys())
    inflected_idiom_leaks = [
        p for p, meta in idioms_map.items()
        if (
            p not in CURATED_ALL_IDIOM_KEYS
            and resolve_inflected_phrasal_base(
                p,
                meta.get("def", ""),
                known_base_phrases=known_bases,
                pos=meta.get("pos", ""),
            )[0]
        )
        or p in {"eats with", "eats at", "eats away", "eats into", "eats in", "eats of", "eats from", "eats for"}
    ]
    noise_idiom_leaks = [
        p for p, meta in idioms_map.items()
        if is_noise_or_mnemonic_idiom(
            p,
            meta.get("def", ""),
            tags=meta.get("tags"),
            pos=meta.get("pos", ""),
        )
        or (
            not is_proverb_phrase(p, eng_def=meta.get("def", ""), tags=meta.get("tags"), pos=meta.get("pos", ""))
            and is_useful_conversational_phrase(p, pos=meta.get("pos", ""), eng_def=meta.get("def", ""))
        )
    ]
    banned_template_ar = (
        "تعبير اصطلاحي يشير",
        "تعبير اصطلاحي:",
        "يُفهم معناه من السياق",
    )
    template_explanations = []
    for p, meta in idioms_map.items():
        if meta.get("ex") and is_template_example(meta["ex"]):
            template_examples.append(f"idiom:{p}")
        da = (meta.get("defAr") or "").strip()
        if da and any(bt in da for bt in banned_template_ar):
            template_explanations.append(f"idiom:{p}: {da[:60]}")

    shown_idioms = [
        meta for meta in idioms_map.values()
        if (meta.get("ar") or "").strip() and has_arabic(meta["ar"])
        and bool(meta.get("arabicVerified", True))
        and meta.get("arStatus") != "arabic_unverified"
    ]
    shown_idioms_with_arabic = sum(1 for meta in shown_idioms if (meta.get("ar") or "").strip() and has_arabic(meta["ar"]))
    shown_idioms_complete = sum(
        1 for meta in shown_idioms
        if (meta.get("ar") or "").strip() and has_arabic(meta["ar"])
        and (meta.get("defAr") or "").strip() and has_arabic(meta["defAr"])
        and (meta.get("ex") or "").strip()
        and (meta.get("exAr") or "").strip() and has_arabic(meta["exAr"])
    )
    shown_idioms_with_arabic_pct = round((shown_idioms_with_arabic * 100.0 / max(1, len(shown_idioms))), 2) if shown_idioms else 0.0
    shown_idioms_complete_pct = round((shown_idioms_complete * 100.0 / max(1, len(shown_idioms))), 2) if shown_idioms else 0.0
    hidden_unverified_idioms_count = max(0, len(idioms_map) - len(shown_idioms))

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

    # Compounds gates (Part B2 & B3)
    compounds_count = len(compounds_list)
    compounds_with_arabic = sum(
        1 for c in compounds_list
        if (c.get("ar") or "").strip() and has_arabic(c["ar"]) and is_clean_arabic_gloss(c["ar"], max_words=8)
    )
    compounds_with_arabic_pct = round(compounds_with_arabic * 100.0 / max(1, compounds_count), 2) if compounds_count else 0.0
    comp_by_norm = {}
    for c in compounds_list:
        nk = normalize_compound_key(c.get("word") or "")
        if nk:
            comp_by_norm[nk] = c
        for var in (c.get("variants") or []):
            vk = normalize_compound_key(var)
            if vk:
                comp_by_norm[vk] = c

    golden_compounds_ok = 0
    total_golden_variants = 0
    resolved_golden_variants = 0
    for gc in GOLDEN_20_COMPOUNDS:
        canon_k = normalize_compound_key(gc["word"])
        c_found = comp_by_norm.get(canon_k)
        if c_found and (c_found.get("ar") or "").strip() and has_arabic(c_found["ar"]) and (c_found.get("parts") or []):
            golden_compounds_ok += 1
        for v in [gc["word"]] + list(gc.get("variants") or []):
            total_golden_variants += 1
            vn = normalize_compound_key(v)
            if vn in comp_by_norm and comp_by_norm[vn].get("word") == canon_k:
                resolved_golden_variants += 1
    compound_variant_resolution_pct = round(resolved_golden_variants * 100.0 / max(1, total_golden_variants), 2)

    senses_with_arabic_pct = round((senses_with_arabic * 100.0 / max(1, total_senses)), 2)
    top10k_first3_arabic_pct = round((top10k_first3_senses_with_ar * 100.0 / max(1, top10k_first3_senses_total)), 2)
    top10k_short_ar_verified_pct = round((top10k_short_ar_verified * 100.0 / max(1, top10k_senses_checked)), 2) if top10k_senses_checked else 0.0
    avg_senses_verb_top2k = round(sum(verb_top2k_sense_counts) / max(1, len(verb_top2k_sense_counts)), 2) if verb_top2k_sense_counts else 0.0
    avg_senses_noun_top5k = round(sum(noun_top5k_sense_counts) / max(1, len(noun_top5k_sense_counts)), 2) if noun_top5k_sense_counts else 0.0
    top_100_rich_pct = round(top100_rich_ok * 100.0 / max(1, top100_rich_checked), 2) if top100_rich_checked else 100.0
    top30_sparse_frequent_words = [
        {"rank": r, "word": w, "senses": sc}
        for r, w, sc in sorted(sparse_frequent_candidates, key=lambda x: (x[0], x[1]))[:30]
    ]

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

    curated_idioms_count = len(CURATED_IDIOMS_1500)
    curated_phrasals_count = len(CURATED_PHRASAL_VERBS_800)
    is_full_pack = en_words >= 5000
    is_fixture_or_full = is_full_pack or len(idioms_map) >= 1000
    idioms_min_req = 5000 if is_full_pack else (1500 if is_fixture_or_full else 15)
    phrasals_min_req = 3000 if is_full_pack else (800 if is_fixture_or_full else 0)

    low_verb_sense_samples = [
        f"{w} (rank={r}, senses={sc})"
        for r, w, sc in sorted(low_verb_sense_candidates, key=lambda x: (x[0], x[1]))[:30]
    ]
    low_noun_sense_samples = [
        f"{w} (rank={r}, senses={sc})"
        for r, w, sc in sorted(low_noun_sense_candidates, key=lambda x: (x[0], x[1]))[:30]
    ]
    top100_sparse_samples = [
        f"{w} (rank={r}, senses={sc})"
        for r, w, sc in sorted(top100_sparse_candidates, key=lambda x: (x[0], x[1]))[:30]
    ]

    gates = [
        # INTEGRITY gates (block publishing on failure)
        {"name": "lemma_hijack_cases", "gate_class": "integrity", "value": str(len(lemma_hijack_cases)), "threshold": "== 0", "passed": len(lemma_hijack_cases) == 0, "hard": True, "samples": lemma_hijack_cases[:30]},
        {"name": "dialect_forms_merged_into_other_entries", "gate_class": "integrity", "value": str(len(dialect_forms_merged_cases)), "threshold": "== 0", "passed": len(dialect_forms_merged_cases) == 0, "hard": True, "samples": dialect_forms_merged_cases[:30]},
        {"name": "golden_forms_ok", "gate_class": "integrity", "value": str(golden_forms_ok), "threshold": "True", "passed": golden_forms_ok, "hard": True, "samples": (raw_form_tag_leaks or ["run or play missing required forms"])[:30]},
        {"name": "terms_listed_as_idioms", "gate_class": "integrity", "value": str(len(terms_listed_as_idioms)), "threshold": "== 0", "passed": len(terms_listed_as_idioms) == 0, "hard": True, "samples": terms_listed_as_idioms[:30]},
        {"name": "alternative_form_entries_listed", "gate_class": "integrity", "value": str(len(alternative_form_entries_listed)), "threshold": "== 0", "passed": len(alternative_form_entries_listed) == 0, "hard": True, "samples": alternative_form_entries_listed[:30]},
        {"name": "corrupt_idiom_arabic", "gate_class": "integrity", "value": str(len(corrupt_idiom_arabic)), "threshold": "== 0", "passed": len(corrupt_idiom_arabic) == 0, "hard": True, "samples": corrupt_idiom_arabic[:30]},
        {"name": "curated_idioms_1500", "gate_class": "integrity", "value": str(curated_idioms_count), "threshold": ">= 1500", "passed": curated_idioms_count >= 1500, "hard": True, "samples": [f"curated_idioms={curated_idioms_count} < 1500"] if curated_idioms_count < 1500 else []},
        {"name": "curated_phrasals_800", "gate_class": "integrity", "value": str(curated_phrasals_count), "threshold": ">= 800", "passed": curated_phrasals_count >= 800, "hard": True, "samples": [f"curated_phrasals={curated_phrasals_count} < 800"] if curated_phrasals_count < 800 else []},
        {"name": "golden_related_terms_ok", "gate_class": "integrity", "value": str(golden_related_terms_ok), "threshold": "True", "passed": golden_related_terms_ok, "hard": True, "samples": ([f"missing_from_human={missing_human_rts}", f"present_in_idioms={human_rts_in_idioms}"])[:30]},
        {"name": "repeated_word_ar_glosses", "gate_class": "integrity", "value": str(len(repeated_word_ar_glosses)), "threshold": "== 0", "passed": len(repeated_word_ar_glosses) == 0, "hard": True, "samples": repeated_word_ar_glosses[:30]},
        {"name": "marker_or_paren_ar_glosses", "gate_class": "integrity", "value": str(len(marker_or_paren_ar_glosses)), "threshold": "== 0", "passed": len(marker_or_paren_ar_glosses) == 0, "hard": True, "samples": marker_or_paren_ar_glosses[:30]},
        {"name": "first_sense_is_basic_for_golden_verbs", "gate_class": "integrity", "value": f"{golden_10_first_sense_ok}/10", "threshold": "10/10", "passed": golden_10_first_sense_ok == 10, "hard": True, "samples": golden_10_first_sense_failures[:30]},
        {"name": "arabic_forms_resolved_to_lemma", "gate_class": "integrity", "value": f"{arabic_forms_resolved_pct}% ({ar_forms_ok}/{len(required_ar_forms)})", "threshold": "100.0%", "passed": arabic_forms_resolved_pct == 100.0, "hard": True, "samples": ar_forms_failures[:30]},
        {"name": "raw_inflection_text_in_entries", "gate_class": "integrity", "value": str(len(raw_inflection_leaks)), "threshold": "== 0", "passed": len(raw_inflection_leaks) == 0, "hard": True, "samples": raw_inflection_leaks[:30]},
        {"name": "label_chip_mismatches", "gate_class": "integrity", "value": str(len(label_chip_mismatches)), "threshold": "== 0", "passed": len(label_chip_mismatches) == 0, "hard": True, "samples": label_chip_mismatches[:30]},
        {"name": "duplicate_or_self_synonyms", "gate_class": "integrity", "value": str(len(duplicate_or_self_synonyms)), "threshold": "== 0", "passed": len(duplicate_or_self_synonyms) == 0, "hard": True, "samples": duplicate_or_self_synonyms[:30]},
        {"name": "pronunciation_bracket_or_aspiration_leaks", "gate_class": "integrity", "value": str(len(pronunciation_bracket_leaks)), "threshold": "== 0", "passed": len(pronunciation_bracket_leaks) == 0, "hard": True, "samples": pronunciation_bracket_leaks[:30]},
        {"name": "noise_idiom_leaks", "gate_class": "integrity", "value": str(len(noise_idiom_leaks)), "threshold": "== 0", "passed": len(noise_idiom_leaks) == 0, "hard": True, "samples": noise_idiom_leaks[:30]},
        {"name": "ambiguous_skeletons_diacritized_pct", "gate_class": "integrity", "value": f"{ambiguous_diacritized_pct}% ({ambiguous_voc_forms}/{ambiguous_total_forms})", "threshold": ">= 97.0%", "passed": collision_stats.get("ambiguous_skeletons", 0) > 0 and ambiguous_diacritized_pct >= 97.0, "hard": True, "samples": [f"{x.get('ar')} ({x.get('voc')}) rank={x.get('rank')} sample={x.get('sample_en')}" for x in unresolved_ambiguous_top30[:30]]},
        {"name": "diacritized_top10k_pct", "gate_class": "integrity", "value": f"{diacritized_top10k_pct}%", "threshold": ">= 80.0%", "passed": diacritized_top10k_pct >= 80.0, "hard": True, "samples": []},
        {"name": "diacritized_reverse_pct", "gate_class": "integrity", "value": f"{diacritized_reverse_pct}%", "threshold": ">= 60.0%", "passed": diacritized_reverse_pct >= 60.0, "hard": True, "samples": []},
        {"name": "form_of_leaks", "gate_class": "integrity", "value": str(len(form_of_leaks)), "threshold": "== 0", "passed": len(form_of_leaks) == 0, "hard": True, "samples": form_of_leaks[:30]},
        {"name": "inflected_idiom_leaks", "gate_class": "integrity", "value": str(len(inflected_idiom_leaks)), "threshold": "== 0", "passed": len(inflected_idiom_leaks) == 0, "hard": True, "samples": inflected_idiom_leaks[:30]},
        {"name": "invented_verb_forms", "gate_class": "integrity", "value": str(len(invented_verb_forms)), "threshold": "== 0", "passed": len(invented_verb_forms) == 0, "hard": True, "samples": invented_verb_forms[:30]},
        {"name": "duplicate_pos_blocks", "gate_class": "integrity", "value": str(len(duplicate_pos_blocks)), "threshold": "== 0", "passed": len(duplicate_pos_blocks) == 0, "hard": True, "samples": duplicate_pos_blocks[:30]},
        {"name": "verb_order_failures", "gate_class": "integrity", "value": str(len(verb_order_failures)), "threshold": "== 0", "passed": len(verb_order_failures) == 0, "hard": True, "samples": verb_order_failures[:30]},
        {"name": "dialect_order_failures", "gate_class": "integrity", "value": str(len(dialect_order_failures)), "threshold": "== 0", "passed": len(dialect_order_failures) == 0, "hard": True, "samples": dialect_order_failures[:30]},
        {"name": "golden_verbs_present", "gate_class": "integrity", "value": f"{len(GOLDEN_VERBS_30) - len(missing_golden)}/30", "threshold": "30/30", "passed": len(missing_golden) == 0, "hard": True, "samples": missing_golden[:30]},
        {"name": "golden_verbs_18_senses_15", "gate_class": "integrity", "value": f"{golden_18_rich_count}/18", "threshold": "18/18", "passed": golden_18_rich_count == len(GOLDEN_18_VERBS), "hard": True, "samples": [f"{gv}:{len((words_map.get(gv) or {}).get('senses') or [])}" for gv in GOLDEN_18_VERBS if len((words_map.get(gv) or {}).get("senses") or []) < 15][:30]},
        {"name": "murr_variants_present", "gate_class": "integrity", "value": str(murr_variants_present), "threshold": ">= 3", "passed": murr_variants_present >= 3, "hard": True, "samples": [f"murr_vocs={sorted(murr_vocs)}"]},
        {"name": "golden_colloquial_ok", "gate_class": "integrity", "value": str(golden_colloquial_ok), "threshold": "True", "passed": golden_colloquial_ok, "hard": True, "samples": [f"because_col={because_col}", f"want_slang={want_slang}"]},
        {"name": "golden_idioms_15", "gate_class": "integrity", "value": f"{len(GOLDEN_15_IDIOMS) - len(missing_golden_idioms)}/15", "threshold": "15/15", "passed": golden_idioms_present, "hard": True, "samples": missing_golden_idioms[:30]},
        {"name": "compounds_count", "gate_class": "integrity", "value": f"{compounds_count:,}", "threshold": ">= 20000", "passed": compounds_count >= 20_000, "hard": True, "samples": [f"compounds_count={compounds_count} < 20000"] if compounds_count < 20_000 else []},
        {"name": "compounds_with_arabic_pct", "gate_class": "integrity", "value": f"{compounds_with_arabic_pct}%", "threshold": "100.0%", "passed": compounds_count > 0 and compounds_with_arabic_pct == 100.0, "hard": True, "samples": [c.get("word", "") for c in compounds_list if not ((c.get("ar") or "").strip() and has_arabic(c["ar"]) and is_clean_arabic_gloss(c["ar"], max_words=8))][:30]},
        {"name": "golden_compounds_passed", "gate_class": "integrity", "value": f"{golden_compounds_ok}/20", "threshold": "20/20", "passed": golden_compounds_ok == len(GOLDEN_20_COMPOUNDS), "hard": True, "samples": [gc["word"] for gc in GOLDEN_20_COMPOUNDS if not comp_by_norm.get(normalize_compound_key(gc["word"]))][:30]},
        {"name": "compound_variant_resolution_pct", "gate_class": "integrity", "value": f"{compound_variant_resolution_pct}%", "threshold": "100.0%", "passed": compound_variant_resolution_pct == 100.0, "hard": True, "samples": []},
        {"name": "symbol_pos_leaks", "gate_class": "integrity", "value": str(len(symbol_pos_leaks)), "threshold": "== 0", "passed": len(symbol_pos_leaks) == 0, "hard": True, "samples": symbol_pos_leaks[:30]},
        {"name": "ellipsis_truncation_leaks", "gate_class": "integrity", "value": str(len(ellipsis_truncation_leaks)), "threshold": "== 0", "passed": len(ellipsis_truncation_leaks) == 0, "hard": True, "samples": ellipsis_truncation_leaks},
        {"name": "latin_word_in_arabic_leaks", "gate_class": "integrity", "value": str(len(latin_word_in_arabic_leaks)), "threshold": "== 0", "passed": len(latin_word_in_arabic_leaks) == 0, "hard": True, "samples": latin_word_in_arabic_leaks[:30]},
        {"name": "def_stray_space_leaks", "gate_class": "integrity", "value": str(len(def_stray_space_leaks)), "threshold": "== 0", "passed": len(def_stray_space_leaks) == 0, "hard": True, "samples": def_stray_space_leaks[:30]},
        {"name": "duplicated_sense_gloss_leaks", "gate_class": "integrity", "value": str(len(duplicated_sense_gloss_leaks)), "threshold": "== 0", "passed": len(duplicated_sense_gloss_leaks) == 0, "hard": True, "samples": duplicated_sense_gloss_leaks[:30]},
        {"name": "bare_inflected_sense_leaks", "gate_class": "integrity", "value": str(len(bare_inflected_sense_leaks)), "threshold": "== 0", "passed": len(bare_inflected_sense_leaks) == 0, "hard": True, "samples": bare_inflected_sense_leaks[:50]},
        {"name": "template_explanations", "gate_class": "integrity", "value": str(len(template_explanations)), "threshold": "== 0", "passed": len(template_explanations) == 0, "hard": True, "samples": template_explanations[:50]},
        {"name": "compressed_size_mb", "gate_class": "integrity", "value": f"{compressed_mb} MB", "threshold": "< 80.0 MB", "passed": size_ok, "hard": True, "samples": [f"compressed_mb={compressed_mb} >= 80.0"] if not size_ok else []},
        # QUALITY gates (reported in summary with top-50 samples, do NOT block publishing)
        {"name": "idioms_kept", "gate_class": "quality", "value": f"{idioms_kept_count:,}", "threshold": f">= {idioms_min_req} (quality)", "passed": idioms_kept_count >= idioms_min_req, "hard": False, "samples": [f"idioms_kept={idioms_kept_count} < {idioms_min_req}"] if idioms_kept_count < idioms_min_req else []},
        {"name": "phrasal_verbs_kept", "gate_class": "quality", "value": f"{phrasal_verbs_kept_count:,}", "threshold": f">= {phrasals_min_req} (quality)" if is_fixture_or_full else ">= 0 (unit)", "passed": phrasal_verbs_kept_count >= phrasals_min_req, "hard": False, "samples": [f"phrasal_verbs_kept={phrasal_verbs_kept_count} < {phrasals_min_req}"] if phrasal_verbs_kept_count < phrasals_min_req else []},
        {"name": "top100_verbs_8_phrasals", "gate_class": "quality", "value": f"{top100_phrasal_ok}/{top100_phrasal_total}", "threshold": f"{top100_phrasal_total}/{top100_phrasal_total} (quality)" if is_fixture_or_full else "quality (unit)", "passed": (top100_phrasal_total > 0 and top100_phrasal_ok == top100_phrasal_total) if is_fixture_or_full else True, "hard": False, "samples": top100_phrasal_failures[:50]},
        {"name": "example_sense_mismatches", "gate_class": "quality", "value": str(len(example_sense_mismatches)), "threshold": "== 0 (quality)", "passed": len(example_sense_mismatches) == 0, "hard": False, "samples": example_sense_mismatches[:50]},
        {"name": "template_examples", "gate_class": "quality", "value": str(len(template_examples)), "threshold": "== 0 (quality)", "passed": len(template_examples) == 0, "hard": False, "samples": template_examples[:50]},
        {"name": "shown_idioms_with_arabic_pct", "gate_class": "quality", "value": f"{shown_idioms_with_arabic_pct}% ({shown_idioms_with_arabic}/{len(shown_idioms)})", "threshold": "100.0% (quality)", "passed": len(shown_idioms) > 0 and shown_idioms_with_arabic_pct == 100.0, "hard": False, "samples": []},
        {"name": "shown_idioms_complete_pct", "gate_class": "quality", "value": f"{shown_idioms_complete_pct}% ({shown_idioms_complete}/{len(shown_idioms)})", "threshold": ">= 95.0% (quality)", "passed": len(shown_idioms) > 0 and shown_idioms_complete_pct >= 95.0, "hard": False, "samples": []},
        {"name": "idioms_with_arabic_pct", "gate_class": "quality", "value": f"{idioms_with_arabic_pct}% ({idioms_with_arabic}/{len(idioms_map)})", "threshold": ">= 50.0% (quality)", "passed": len(idioms_map) > 0 and idioms_with_arabic_pct >= 50.0, "hard": False, "samples": idioms_missing_arabic_samples[:50]},
        {"name": "idioms_complete_pct", "gate_class": "quality", "value": f"{idioms_complete_pct}% ({idioms_complete}/{len(idioms_map)})", "threshold": ">= 50.0% (quality)", "passed": len(idioms_map) > 0 and idioms_complete_pct >= 50.0, "hard": False, "samples": idioms_missing_arabic_samples[:50]},
        {"name": "idioms_with_unverified_arabic", "gate_class": "quality", "value": str(len(idioms_with_unverified_arabic)), "threshold": "== 0 (quality)", "passed": len(idioms_with_unverified_arabic) == 0, "hard": False, "samples": idioms_with_unverified_arabic_samples[:50]},
        {"name": "idioms_missing_arabic", "gate_class": "quality", "value": str(len(idioms_missing_arabic)), "threshold": "== 0 (quality)", "passed": len(idioms_missing_arabic) == 0, "hard": False, "samples": idioms_missing_arabic_samples[:50]},
        {"name": "senses_with_arabic_pct", "gate_class": "quality", "value": f"{senses_with_arabic_pct}%", "threshold": ">= 90.0% (quality)", "passed": senses_with_arabic_pct >= 90.0, "hard": False, "samples": missing_arabic_senses_samples[:50]},
        {"name": "top10k_first3_arabic_pct", "gate_class": "quality", "value": f"{top10k_first3_arabic_pct}% ({top10k_first3_senses_with_ar}/{top10k_first3_senses_total})", "threshold": ">= 98.0% (quality)", "passed": top10k_first3_arabic_pct >= 98.0 and top10k_first3_senses_total > 0, "hard": False, "samples": top10k_first3_missing_ar_samples[:50]},
        {"name": "top10k_short_ar_verified_pct", "gate_class": "quality", "value": f"{top10k_short_ar_verified_pct}% ({top10k_short_ar_verified}/{top10k_senses_checked})", "threshold": ">= 85.0% (quality)", "passed": top10k_senses_checked > 0 and top10k_short_ar_verified_pct >= 85.0, "hard": False, "samples": top10k_short_ar_unverified_samples[:50]},
        {"name": "avg_senses_per_verb_top2000", "gate_class": "quality", "value": f"{avg_senses_verb_top2k}", "threshold": ">= 10.0 (quality)", "passed": avg_senses_verb_top2k >= 10.0, "hard": False, "samples": low_verb_sense_samples[:50]},
        {"name": "avg_senses_per_noun_top5000", "gate_class": "quality", "value": f"{avg_senses_noun_top5k}", "threshold": ">= 5.0 (quality)", "passed": avg_senses_noun_top5k >= 5.0, "hard": False, "samples": low_noun_sense_samples[:50]},
        {"name": "top_100_verbs_and_nouns_with_10_senses_pct", "gate_class": "quality", "value": f"{top_100_rich_pct}% ({top100_rich_ok}/{top100_rich_checked})", "threshold": ">= 80.0% (quality)", "passed": top_100_rich_pct >= 80.0, "hard": False, "samples": top100_sparse_samples[:50]},
    ]

    failed_integrity_gates = [
        g["name"] for g in gates
        if not g["passed"] and (g.get("gate_class") == "integrity" or g.get("hard", True))
    ]
    failed_quality_gates = [
        g["name"] for g in gates
        if not g["passed"] and g.get("gate_class") == "quality" and not g.get("hard", False)
    ]
    integrity_passed = len(failed_integrity_gates) == 0
    quality_passed = len(failed_quality_gates) == 0
    passed = integrity_passed
    failed_gate_samples = {
        g["name"]: (g.get("samples") or [])[:50]
        for g in gates
        if not g["passed"]
    }

    report = {
        "pack_build_id": pack_build_id,
        "integrity_passed": integrity_passed,
        "quality_passed": quality_passed,
        "failed_integrity_gates": failed_integrity_gates,
        "failed_quality_gates": failed_quality_gates,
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
        "top10k_short_ar_verified_pct": top10k_short_ar_verified_pct,
        "avg_senses_per_verb_top2000": avg_senses_verb_top2k,
        "avg_senses_per_noun_top5000": avg_senses_noun_top5k,
        "top_100_verbs_and_nouns_with_10_senses_pct": top_100_rich_pct,
        "golden_verbs_18_senses_15": golden_18_rich_count,
        "top30_sparse_frequent_words": top30_sparse_frequent_words,
        "lemma_hijack_cases": len(lemma_hijack_cases),
        "lemma_hijack_samples": lemma_hijack_cases[:50],
        "dialect_forms_merged_into_other_entries": len(dialect_forms_merged_cases),
        "raw_form_tag_leaks": len(raw_form_tag_leaks),
        "golden_forms_ok": golden_forms_ok,
        "terms_listed_as_idioms": len(terms_listed_as_idioms),
        "terms_listed_as_idioms_samples": terms_listed_as_idioms[:50],
        "alternative_form_entries_listed": len(alternative_form_entries_listed),
        "corrupt_idiom_arabic": len(corrupt_idiom_arabic),
        "corrupt_idiom_arabic_samples": corrupt_idiom_arabic[:50],
        "curated_idioms_1500": curated_idioms_count,
        "curated_phrasals_800": curated_phrasals_count,
        "idioms_kept": idioms_kept_count,
        "phrasal_verbs_kept": phrasal_verbs_kept_count,
        "top100_verbs_8_phrasals": top100_phrasal_ok,
        "top100_phrasal_failures": top100_phrasal_failures[:30],
        "idioms_with_unverified_arabic": len(idioms_with_unverified_arabic),
        "idioms_with_unverified_arabic_samples": idioms_with_unverified_arabic_samples[:50],
        "idioms_missing_arabic": len(idioms_missing_arabic),
        "idioms_missing_arabic_samples": idioms_missing_arabic_samples[:50],
        "golden_related_terms_ok": golden_related_terms_ok,
        "golden_related_terms_details": golden_related_terms_details,
        "repeated_word_ar_glosses": len(repeated_word_ar_glosses),
        "marker_or_paren_ar_glosses": len(marker_or_paren_ar_glosses),
        "example_sense_mismatches": len(example_sense_mismatches),
        "example_sense_mismatch_samples": example_sense_mismatches[:50],
        "rejected_external_examples": counters.get("rejected_external_examples", 0),
        "first_sense_is_basic_for_golden_verbs": golden_10_first_sense_ok,
        "golden_10_first_sense_failures": golden_10_first_sense_failures,
        "arabic_forms_resolved_to_lemma_pct": arabic_forms_resolved_pct,
        "arabic_forms_failures": ar_forms_failures,
        "raw_inflection_text_in_entries": len(raw_inflection_leaks),
        "raw_inflection_leak_samples": raw_inflection_leaks[:50],
        "template_examples": len(template_examples),
        "template_explanations": len(template_explanations),
        "label_chip_mismatches": len(label_chip_mismatches),
        "duplicate_or_self_synonyms": len(duplicate_or_self_synonyms),
        "pronunciation_bracket_or_aspiration_leaks": len(pronunciation_bracket_leaks),
        "invented_verb_forms": len(invented_verb_forms),
        "duplicate_pos_blocks": len(duplicate_pos_blocks),
        "total_idioms": len(idioms_map),
        "shown_idioms": len(shown_idioms),
        "hidden_unverified_idioms": hidden_unverified_idioms_count,
        "shown_idioms_with_arabic_pct": shown_idioms_with_arabic_pct,
        "shown_idioms_complete_pct": shown_idioms_complete_pct,
        "idioms_with_arabic": idioms_with_arabic,
        "idioms_with_arabic_pct": idioms_with_arabic_pct,
        "idioms_complete": idioms_complete,
        "idioms_complete_pct": idioms_complete_pct,
        "total_compounds": compounds_count,
        "compounds_with_arabic_pct": compounds_with_arabic_pct,
        "golden_compounds_passed": golden_compounds_ok,
        "compound_variant_resolution_pct": compound_variant_resolution_pct,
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
        "form_of_leak_samples": form_of_leaks[:50],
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
            "repaired_glosses": counters.get("repaired_glosses", 0),
            "unverified_ar_senses": counters.get("unverified_ar_senses", 0),
            "unverified_ar_idioms": counters.get("unverified_ar_idioms", 0),
            "noise_idioms": counters.get("removed_noise_idioms", 0),
            "moved_useful_phrases": counters.get("moved_useful_phrases", 0),
            "empty_words": counters.get("removed_empty_words", 0),
            "folded_inflected_idioms": counters.get("folded_inflected_idioms", 0),
        },
        "section_sizes": section_sizes or {},
        "mt_stats": counters.get("mt_stats") or {},
        "gemini_stats": counters.get("gemini_stats") or {},
        "gates": gates,
        "failed_gate_samples": failed_gate_samples,
        "passed": passed,
    }
    return report


def print_failed_gates_summary(report: dict):
    all_failed = [g for g in (report.get("gates") or []) if not g.get("passed", True)]
    if not all_failed:
        print("Blocking Integrity Failures: none", flush=True)
        print("Non-Blocking Coverage Warnings: none", flush=True)
        return
    blocking = [g for g in all_failed if g.get("gate_class") == "integrity" or (g.get("gate_class") is None and g.get("hard", True))]
    warnings = [g for g in all_failed if g not in blocking]
    fg_samples_map = report.get("failed_gate_samples") or {}
    if blocking:
        print("\n=== BLOCKING INTEGRITY FAILURES (RELEASE-BLOCKING; FIRST 50 SAMPLES EACH) ===", flush=True)
        for g in blocking:
            gname = g["name"]
            print(
                f"  [BLOCKING FAIL] {gname} | value={g.get('value', '')} | threshold={g.get('threshold', '')}",
                flush=True,
            )
            g_samples = g.get("samples") or fg_samples_map.get(gname) or []
            samples_to_print = g_samples if gname == "ellipsis_truncation_leaks" else g_samples[:50]
            for idx, smp in enumerate(samples_to_print, start=1):
                print(f"    {idx:2d}. {smp}", flush=True)
    if warnings:
        print("\n=== NON-BLOCKING COVERAGE / QUALITY WARNINGS (DO NOT BLOCK PUBLISH; FIRST 50 SAMPLES EACH) ===", flush=True)
        for g in warnings:
            gname = g["name"]
            print(
                f"  [WARN] {gname} | value={g.get('value', '')} | threshold={g.get('threshold', '')}",
                flush=True,
            )
            g_samples = g.get("samples") or fg_samples_map.get(gname) or []
            for idx, smp in enumerate(g_samples[:50], start=1):
                print(f"    {idx:2d}. {smp}", flush=True)
    print(f"Blocking Integrity Failures: {', '.join(g['name'] for g in blocking) if blocking else 'none'}", flush=True)
    print(f"Non-Blocking Coverage Warnings: {', '.join(g['name'] for g in warnings) if warnings else 'none'}", flush=True)


def print_gate_diagnostics(report: dict):
    rc = report.get("removed_counts") or {}
    if rc:
        print("\n=== PRUNED / FOLDED COUNTS ===", flush=True)
        for k, v in rc.items():
            print(f"  {k}: {v:,}", flush=True)
    mt_s = report.get("mt_stats") or {}
    if mt_s:
        print("\n=== OPUS-MT TELEMETRY ===", flush=True)
        print(f"  {json.dumps(mt_s, ensure_ascii=False)}", flush=True)
    gm_s = report.get("gemini_stats") or {}
    if gm_s:
        print("\n=== GEMINI ARABIC MEANINGS TELEMETRY ===", flush=True)
        print(f"  {json.dumps(gm_s, ensure_ascii=False)}", flush=True)
    ss = report.get("section_sizes") or {}
    if ss:
        print("\n=== PACK SIZE BREAKDOWN PER SECTION ===", flush=True)
        for k in ("senses", "idioms", "compounds", "reverse_ar", "colloquial", "examples", "words_meta"):
            if k in ss:
                s = ss[k]
                print(
                    f"  {k:<12}: raw={s['raw_mb']:6.2f} MB | est_gz={s['est_compressed_mb']:6.2f} MB | share={s['share_pct']:5.1f}%",
                    flush=True,
                )

    sparse30 = report.get("top30_sparse_frequent_words") or []
    if sparse30:
        print("\n=== TOP 30 FREQUENT WORDS WITH < 5 SENSES ===", flush=True)
        for idx, item in enumerate(sparse30, start=1):
            print(f"    {idx:2d}. {item['word']} (rank={item['rank']}, senses={item['senses']})", flush=True)

    fo_samples = report.get("form_of_leak_samples") or []
    if fo_samples or report.get("form_of_leaks", 0) > 0:
        print(f"\n=== FORM-OF LEAKS DIAGNOSTIC (count={report.get('form_of_leaks', 0)}, first 50) ===", flush=True)
        for idx, item in enumerate(fo_samples[:50], start=1):
            print(f"    {idx:2d}. {item}", flush=True)

    lh_samples = report.get("lemma_hijack_samples") or []
    if lh_samples or report.get("lemma_hijack_cases", 0) > 0:
        print(f"\n=== LEMMA HIJACK DIAGNOSTIC (count={report.get('lemma_hijack_cases', 0)}, first 50) ===", flush=True)
        for idx, item in enumerate(lh_samples[:50], start=1):
            print(f"    {idx:2d}. {item}", flush=True)

    unv_idioms = report.get("idioms_with_unverified_arabic_samples") or []
    if unv_idioms or report.get("idioms_with_unverified_arabic", 0) > 0:
        print(
            f"\n=== IDIOMS WITH UNVERIFIED ARABIC DIAGNOSTIC (count={report.get('idioms_with_unverified_arabic', 0)}, first 50) ===",
            flush=True,
        )
        for idx, item in enumerate(unv_idioms[:50], start=1):
            print(f"    {idx:2d}. {item}", flush=True)

    miss_idioms = report.get("idioms_missing_arabic_samples") or []
    if miss_idioms or report.get("idioms_missing_arabic", 0) > 0:
        print(
            f"\n=== IDIOMS MISSING ARABIC DIAGNOSTIC (count={report.get('idioms_missing_arabic', 0)}, first 50) ===",
            flush=True,
        )
        for idx, item in enumerate(miss_idioms[:50], start=1):
            print(f"    {idx:2d}. {item}", flush=True)

    if report.get("rejected_external_examples", 0) > 0:
        print(f"  rejected_external_examples: {report['rejected_external_examples']:,}", flush=True)
    if report.get("golden_10_first_sense_failures"):
        print(f"  golden_10_first_sense_failures: {report['golden_10_first_sense_failures']}", flush=True)
    if report.get("raw_inflection_leak_samples"):
        print(f"  raw_inflection_leak_samples: {report['raw_inflection_leak_samples'][:20]}", flush=True)
    if report.get("arabic_forms_failures"):
        print(f"  arabic_forms_failures: {report['arabic_forms_failures']}", flush=True)

    if not report.get("golden_related_terms_ok", True):
        grt = report.get("golden_related_terms_details") or {}
        print("\n=== GOLDEN RELATED TERMS DIAGNOSTIC (human) ===", flush=True)
        print(f"  missing_from_human: {grt.get('missing_from_human')}", flush=True)
        print(f"  present_in_idioms: {grt.get('present_in_idioms')}", flush=True)
        print(f"  human.relatedTerms: {grt.get('human_related_terms')}", flush=True)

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

    # Print [gate] ... lines in ONE contiguous block
    print("\n=== QUALITY GATE SUMMARY ===", flush=True)
    for g in report.get("gates") or []:
        res = "PASS" if g["passed"] else "FAIL"
        print(
            f"[gate] {g['name']} | value={g['value']} | threshold={g['threshold']} | {res}",
            flush=True,
        )
    integrity_ok = report.get("integrity_passed", report.get("passed"))
    quality_ok = report.get("quality_passed")
    if quality_ok is None:
        quality_ok = all(
            g.get("passed", True)
            for g in (report.get("gates") or [])
            if g.get("gate_class") == "quality" or not g.get("hard", True)
        )
    print(f"Integrity Gate Result: {'PASS' if integrity_ok else 'FAIL'}", flush=True)
    print(f"Quality Gate Result: {'PASS' if quality_ok else 'WARN'}", flush=True)
    print(f"Overall Gate Result: {'PASS' if report.get('passed') else 'FAIL'}", flush=True)
    print_failed_gates_summary(report)


def serialize_pack(
    words_list: list,
    idioms_list: list,
    reverse_list: list,
    out_path: str,
    collision_stats: dict = None,
    compounds_list: list = None,
    build_id: str = None,
    gemini_stats: dict = None,
):
    compounds_list = compounds_list or []
    now_dt = datetime.datetime.now(datetime.timezone.utc)
    now_iso = now_dt.isoformat()
    build_id = build_id or f"v{PACK_SCHEMA_VERSION}-{now_dt.strftime('%Y%m%dT%H%M%SZ')}"
    stats = {
        "words": len(words_list),
        "idioms": len(idioms_list),
        "compounds": len(compounds_list),
        "reverse_ar": len(reverse_list),
    }
    if gemini_stats:
        stats["gemini_words_completed_total"] = int(gemini_stats.get("words_completed_total", 0))
        stats["gemini_words_with_ai_in_pack"] = int(gemini_stats.get("words_with_ai_in_pack", 0))
    if collision_stats:
        stats["ambiguous_skeletons"] = collision_stats.get("ambiguous_skeletons", 0)
        stats["ambiguous_vocalized_forms"] = collision_stats.get("ambiguous_vocalized_forms", 0)
        stats["ambiguous_unresolved_count"] = collision_stats.get("ambiguous_unresolved_count", 0)
        stats["diacritized_reverse_count"] = collision_stats.get("diacritized_reverse_count", 0)
        stats["diacritized_reverse_ratio"] = collision_stats.get("diacritized_reverse_ratio", 0.0)
    meta_obj = {
        "packSchemaVersion": PACK_SCHEMA_VERSION,
        "packBuildId": build_id,
        "generatedAt": now_iso,
    }
    if gemini_stats:
        meta_obj["geminiMeanings"] = gemini_stats
    payload = {
        "version": PACK_SCHEMA_VERSION,
        "packSchemaVersion": PACK_SCHEMA_VERSION,
        "packBuildId": build_id,
        "meta": meta_obj,
        "generated_at": now_iso,
        "stats": stats,
        "words": words_list,
        "idioms": idioms_list,
        "compounds": compounds_list,
        "reverse_ar": reverse_list,
    }
    tmp_path = out_path + ".tmp"
    with gzip.open(tmp_path, "wt", encoding="utf-8", compresslevel=9) as gz:
        json.dump(payload, gz, ensure_ascii=False, separators=(",", ":"))
    os.replace(tmp_path, out_path)
    return os.path.getsize(out_path)


def write_markdown_report(report: dict, md_path: str, source_label: str):
    integrity_ok = report.get("integrity_passed", report.get("passed"))
    quality_ok = report.get("quality_passed")
    if quality_ok is None:
        quality_ok = all(
            g.get("passed", True)
            for g in (report.get("gates") or [])
            if g.get("gate_class") == "quality" or not g.get("hard", True)
        )
    pack_build_id = report.get("pack_build_id") or "unknown"
    failed_integrity = report.get("failed_integrity_gates")
    if failed_integrity is None:
        failed_integrity = [
            g["name"] for g in (report.get("gates") or [])
            if not g.get("passed", True) and (g.get("gate_class") == "integrity" or g.get("hard", True))
        ]
    failed_quality = report.get("failed_quality_gates")
    if failed_quality is None:
        failed_quality = [
            g["name"] for g in (report.get("gates") or [])
            if not g.get("passed", True) and not (g.get("gate_class") == "integrity" or g.get("hard", True))
        ]

    lines = [
        f"## Pack Verification Summary ({source_label})",
        f"- **Pack Build ID**: `{pack_build_id}`",
        f"- **Integrity Gates (Release-Blocking)**: **{'PASS' if integrity_ok else 'FAIL'}**"
        + (f" (`{', '.join(failed_integrity)}`)" if failed_integrity else ""),
        f"- **Quality Gates (Metrics / Non-Blocking)**: **{'PASS' if quality_ok else 'WARN'}**"
        + (f" (`{', '.join(failed_quality)}`)" if failed_quality else ""),
        f"- **Words Kept**: `{report.get('total_words', 0):,}` (EN: `{report.get('en_words', 0):,}`, AR: `{report.get('ar_words', 0):,}`)",
        f"- **Senses Kept**: `{report.get('total_senses', 0):,}` (`{report.get('senses_with_arabic_pct', 0.0)}%` with Arabic; top-10k first 3 senses: `{report.get('top10k_first3_arabic_pct', 0.0)}%`; short AR verified: `{report.get('top10k_short_ar_verified_pct', 0.0)}%`)",
        f"- **Golden 18 Verbs >=15 senses**: `{report.get('golden_verbs_18_senses_15', 0)}/18` | **Avg verb (top 2k)**: `{report.get('avg_senses_per_verb_top2000', 0.0)}` | **Avg noun (top 5k)**: `{report.get('avg_senses_per_noun_top5000', 0.0)}`",
        f"- **Idioms & Phrasal Verbs Kept**: `{report.get('total_idioms', 0):,}` (`{report.get('idioms_with_arabic_pct', 0.0)}%` with Arabic; `{report.get('idioms_complete_pct', 0.0)}%` complete with meaning, explanation & translated example; Useful phrases separated: `{report.get('useful_phrases_count', 0):,}`)",
        f"- **Compounds Kept**: `{report.get('total_compounds', 0):,}` (`{report.get('compounds_with_arabic_pct', 0.0)}%` with Arabic; Golden 20: `{report.get('golden_compounds_passed', 0)}/20`; variants: `{report.get('compound_variant_resolution_pct', 0.0)}%`)",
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
    mt_s = report.get("mt_stats") or {}
    if mt_s:
        lines.append(
            f"- **OPUS-MT Telemetry**: backend=`{mt_s.get('backend', 'none')}`, "
            f"elapsed=`{mt_s.get('elapsed_seconds', 0)}s` / budget=`{mt_s.get('wall_budget_seconds', 0)}s` "
            f"(exhausted=`{mt_s.get('budget_exhausted', False)}`), "
            f"cache=`{mt_s.get('cache_loaded', 0):,} -> {mt_s.get('cache_saved', 0):,}` "
            f"(hits=`{mt_s.get('cache_hits', 0):,}`), "
            f"attempted=`{mt_s.get('mt_attempted', 0):,}`, ok=`{mt_s.get('mt_translated_ok', 0):,}`, "
            f"senses_filled=`{mt_s.get('mt_filled_senses', 0):,}`, idioms_used=`{mt_s.get('mt_idioms_used', 0):,}`, "
            f"rejected_rt=`{mt_s.get('mt_rejected_round_trip', 0):,}`"
        )
    gm_s = report.get("gemini_stats") or {}
    if gm_s:
        lines.append(
            f"- **Gemini Arabic Meanings (CI)**: key_present=`{gm_s.get('key_present', False)}`, "
            f"model=`{gm_s.get('model', 'none')}`, "
            f"completed=`{gm_s.get('words_eligible_completed_total', 0):,}/{gm_s.get('words_total_eligible', 0):,}` "
            f"(cache_total=`{gm_s.get('words_completed_total', 0):,}`, "
            f"+`{gm_s.get('words_completed_this_run', 0):,}` this run, "
            f"ai_in_pack=`{gm_s.get('words_with_ai_in_pack', 0):,}`, "
            f"multi_meanings=`{gm_s.get('words_with_multi_meanings', 0):,}`), "
            f"elapsed=`{gm_s.get('elapsed_seconds', 0)}s`, "
            f"budget_exhausted=`{gm_s.get('budget_exhausted', False)}`, "
            f"rate_limited_stop=`{gm_s.get('rate_limited_stop', False)}`"
        )

    integrity_gates = [
        g for g in (report.get("gates") or [])
        if g.get("gate_class") == "integrity" or (g.get("gate_class") is None and g.get("hard", True))
    ]
    quality_gates = [
        g for g in (report.get("gates") or [])
        if g.get("gate_class") == "quality" or (g.get("gate_class") is None and not g.get("hard", True))
    ]
    lines.extend([
        "",
        "### Integrity Gates (Release-Blocking)",
        "| Gate | Value | Threshold | Result |",
        "| :--- | :--- | :--- | :--- |",
    ])
    for g in integrity_gates:
        lines.append(f"| `{g['name']}` | `{g['value']}` | `{g['threshold']}` | **{'PASS' if g['passed'] else 'FAIL'}** |")
    lines.extend([
        "",
        "### Quality Gates (Non-Blocking Warnings)",
        "| Gate | Value | Threshold | Result |",
        "| :--- | :--- | :--- | :--- |",
    ])
    for g in quality_gates:
        lines.append(f"| `{g['name']}` | `{g['value']}` | `{g['threshold']}` | **{'PASS' if g['passed'] else 'WARN'}** |")

    blocking_failed = [g for g in integrity_gates if not g.get("passed", True)]
    warning_failed = [g for g in quality_gates if not g.get("passed", True)]
    fg_samples_map = report.get("failed_gate_samples") or {}
    if blocking_failed:
        lines.extend(["", "### Blocking Integrity Failures (First 30 Samples)"])
        for g in blocking_failed:
            lines.append(f"- **`[BLOCKING] {g['name']}`**: value=`{g.get('value', '')}`, threshold=`{g.get('threshold', '')}`")
            g_samples = g.get("samples") or fg_samples_map.get(g["name"]) or []
            for idx, smp in enumerate(g_samples[:30], start=1):
                lines.append(f"  {idx}. `{smp}`")
    if warning_failed:
        lines.extend(["", "### Non-Blocking Coverage Warnings (First 30 Samples)"])
        for g in warning_failed:
            lines.append(f"- **`[WARN] {g['name']}`**: value=`{g.get('value', '')}`, threshold=`{g.get('threshold', '')}`")
            g_samples = g.get("samples") or fg_samples_map.get(g["name"]) or []
            for idx, smp in enumerate(g_samples[:30], start=1):
                lines.append(f"  {idx}. `{smp}`")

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
    sparse30 = report.get("top30_sparse_frequent_words") or []
    if sparse30:
        lines.extend(["", "### Top 30 Frequent Words With < 5 Senses"])
        for idx, item in enumerate(sparse30, start=1):
            lines.append(f"- `{idx}.` `{item['word']}` (rank `{item['rank']}`, senses `{item['senses']}`)")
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
        for k in ("senses", "idioms", "compounds", "reverse_ar", "colloquial", "examples", "words_meta"):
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
    Deterministic multi-source fixture harness testing v5 quality gates:
      - lemma protection (`run` never hijacked by Scots dialect `rin`, `rins/rin in` never merged into `run`)
      - mapped Word Forms without raw dots or `Plural` on verb-only entries
      - multi-word medical/technical/taxonomy terms routed into `relatedTerms` (not idioms)
      - numbered duplicates (`virus 1`, `virus 2`) merged and standalone `Alternative form of...` folded
      - auto-repaired Arabic glosses + 18 golden verbs >= 15 senses + 20,000+ compounds
    """
    import tempfile

    sample_entries = []
    for v in GOLDEN_VERBS_30:
        sample_entries.append({
            "word": v,
            "pos": "noun",
            "senses": [{"glosses": [f"A noun sense of {v}."], "tags": ["rare"]}],
            "translations": [{"code": "ar", "word": "مَدْلُولٌ اِسْمِيٌّ", "sense": f"noun sense of {v}"}],
        })
        sample_entries.append({
            "word": v,
            "pos": "verb",
            "senses": [{"glosses": [f"To perform the core action of {v}."], "examples": [{"text": f"I {v} well."}]}],
            "translations": [{"code": "ar", "word": "يَفْعَلُ" if v != "eat" else "يَأْكُلُ", "sense": f"perform the core action of {v}"}],
        })

    sample_entries.extend([
        {
            "word": "eat",
            "pos": "verb",
            "sounds": [{"ipa": "[iːtʰ]", "tags": ["US"]}, {"ipa": "/iːt/", "tags": ["UK"]}],
            "senses": [
                {"glosses": ["Rare obscure regional sense lacking translation."]},
                {"glosses": ["(vulgar) To engage in an obscene slang act."], "tags": ["vulgar"]},
            ],
            "translations": [{"code": "ar", "word": "فِعْلٌ بَذِيءٌ", "sense": "obscene slang act"}],
        },
        # Lemma hijack trap: Scots "rin" + spurious "pa. pple. of rin" on "run"
        {
            "word": "rin",
            "pos": "verb",
            "tags": ["Scots", "dialectal"],
            "forms": [{"form": "rins", "tags": ["3rd sg"]}, {"form": "rinning", "tags": ["present", "participle"]}],
            "senses": [{"glosses": ["(Scots) To run; dialectal spelling of run."], "tags": ["Scots"]}],
            "translations": [{"code": "ar", "word": "رِين"}],
        },
        {
            "word": "rin in",
            "pos": "verb",
            "tags": ["Scots", "phrasal"],
            "senses": [{"glosses": ["(Scots) Dialectal phrasal verb."], "tags": ["Scots"]}],
            "translations": [{"code": "ar", "word": "يَجْرِي دَاخِلًا"}],
        },
        {
            "word": "run",
            "pos": "verb",
            "senses": [{"glosses": ["pa. pple. of rin"], "tags": ["form-of"], "form_of": [{"word": "rin"}]}],
        },
        # Raw dot-tag & invalid Plural-on-verb test on "play"
        {
            "word": "play",
            "pos": "verb",
            "forms": [
                {"form": "plays", "tags": ["pl."]},
                {"form": "played", "tags": ["pa. t."]},
                {"form": "playing", "tags": ["pres. pple."]},
            ],
            "senses": [{"glosses": ["To engage in a game or sport."], "examples": [{"text": "Kids play together."}]}],
            "translations": [{"code": "ar", "word": "يَلْعَبُ"}],
        },
        # Multi-word noun phrases / technical terms -> MUST become relatedTerms on "human", NOT idioms
        {
            "word": "human immunodeficiency virus",
            "pos": "noun",
            "senses": [{"glosses": ["A retrovirus that attacks the human immune system."]}],
            "translations": [{"code": "ar", "word": "فَيْرُوسُ نَقْصِ الْمَنَاعَةِ الْبَشَرِيَّةِ"}],
        },
        {
            "word": "human flesh search engine",
            "pos": "noun",
            "senses": [{"glosses": ["A distributed internet phenomenon where users research people online."]}],
            "translations": [{"code": "ar", "word": "مُحَرِّكُ بَحْثٍ جَمَاعِيٌّ"}],
        },
        {
            "word": "European early modern human",
            "pos": "noun",
            "senses": [{"glosses": ["Earliest anatomically modern human populations in Europe."]}],
            "translations": [{"code": "ar", "word": "الْإِنْسَانُ الْحَدِيثُ الْأُورُوبِّيُّ الْمُبَكِّرُ"}],
        },
        # Pure "Alternative form of..." & numbered duplicate headwords ("virus 1", "virus 2")
        {
            "word": "hueman",
            "pos": "noun",
            "senses": [{"glosses": ["Alternative spelling of human."], "tags": ["alt-of", "nonstandard"], "form_of": [{"word": "human"}]}],
        },
        {
            "word": "virus 1",
            "pos": "noun",
            "senses": [{"glosses": ["An infectious submicroscopic agent."], "examples": [{"text": "A virus can spread quickly."}]}],
            "translations": [{"code": "ar", "word": "فَيْرُوسٌ"}],
        },
        {
            "word": "virus 2",
            "pos": "noun",
            "senses": [{"glosses": ["Malicious self-replicating computer code."]}],
            "translations": [{"code": "ar", "word": "فَيْرُوسٌ حَاسُوبِيٌّ"}],
        },
        # Repeated-word Arabic gloss auto-repair check
        {
            "word": "work",
            "pos": "verb",
            "senses": [{"glosses": ["To exert effort to accomplish a task."]}],
            "translations": [{"code": "ar", "word": "للقيام أو القيام", "sense": "exert effort"}],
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
            "word": "caught", "pos": "verb",
            "senses": [{"glosses": ["simple past and past participle of catch"], "tags": ["form-of"], "form_of": [{"word": "catch"}]}],
        },
        {
            "word": "undertake", "pos": "verb",
            "senses": [{"glosses": ["To take upon oneself; to commit to doing."], "examples": [{"text": "We undertake challenging projects."}]}],
            "translations": [{"code": "ar", "word": "يَتَعَهَّدُ؛ يَتَوَلَّى", "sense": "commit to doing"}],
        },
        {
            "word": "undertaken", "pos": "verb",
            "senses": [{"glosses": ["past participle of undertake"], "tags": ["form-of"], "form_of": [{"word": "undertake"}]}],
        },
        {
            "word": "children", "pos": "noun",
            "senses": [{"glosses": ["plural of child"], "tags": ["form-of"], "form_of": [{"word": "child"}]}],
        },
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
    freq_ranks.update({gv: i + 1 for i, gv in enumerate(GOLDEN_18_VERBS)})
    freq_ranks.update({"undertake": 1800, "catch": 650, "caught": 850, "undertaken": 2900, "human": 320, "run": 95, "bother": 1400, "rock": 550, "slay": 4800, "virus": 1900})
    counters = defaultdict(int)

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

    ar_sample_entries.extend([
        {
            "word": "أكل",
            "pos": "verb",
            "forms": [
                {"form": "أَكَلَ", "tags": ["canonical"]},
                {"form": "يَأْكُلُ", "tags": ["imperfect"]},
            ],
            "senses": [{"glosses": ["to eat; consume food"]}],
        },
        {
            "word": "ياكل",
            "pos": "verb",
            "senses": [{
                "glosses": ["inflection of أَكَلَ (ʔakala): يَأْكُلُ (yaʔkulu) /jaʔ.ku.lu/: third-person masculine singular non-past active indicative"],
                "tags": ["form-of"],
                "form_of": [{"word": "أَكَلَ"}],
            }],
        },
        {
            "word": "ذهب",
            "pos": "verb",
            "forms": [
                {"form": "ذَهَبَ", "tags": ["canonical"]},
                {"form": "يَذْهَبُ", "tags": ["imperfect"]},
            ],
            "senses": [{"glosses": ["to go; depart"]}],
        },
    ])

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

    for p, meta in list(idioms_map.items()):
        if not meta.get("defAr") and meta.get("ar"):
            meta["defAr"] = meta["ar"]

    from colloquial_seed_data import apply_colloquial_seed_to_pack
    apply_curated_arabic_verbs(words_map, reverse_ar)
    apply_curated_core_words(words_map, reverse_ar)
    resolve_inflection_links_and_inherit_base(words_map, reverse_ar)
    apply_curated_idioms(idioms_map)
    apply_curated_useful_phrases(words_map)
    apply_common_names(words_map, reverse_ar)
    apply_curated_ambiguous_arabic(reverse_ar)
    apply_colloquial_seed_to_pack(words_map, reverse_ar)
    fold_and_prune_inflected_idioms(idioms_map, words_map, counters)
    enrich_and_prune_coverage(words_map, idioms_map, LocalRoundTripTranslator(enable_mt=False), {}, counters)
    compounds_sorted = build_compounds_and_link_components(words_map, reverse_ar)
    unresolved_meta = vocalize_pack_and_reconcile_reverse(
        words_map, idioms_map, reverse_ar, voc_gloss_profiles=voc_gloss_profiles
    )
    finalize_word_senses(words_map)

    kept_en_words = {k for k, v in words_map.items() if (v.get("lang") or "en") == "en"}
    reverse_list = build_reverse_list_from_reconciled(reverse_ar, unresolved_meta, kept_en_words=kept_en_words)
    words_sorted = sorted(words_map.values(), key=lambda x: (x.get("rank", 999999), x.get("word", "")))
    idioms_sorted = sorted(
        idioms_map.values(),
        key=lambda x: (0 if x.get("arabicVerified", True) else 1, x.get("rank", 999999), x.get("phrase", "")),
    )

    pack_build_id = f"v{PACK_SCHEMA_VERSION}-{datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ')}"
    compressed_bytes = 0
    if out_pack_path:
        collision_stats = analyze_arabic_collisions(reverse_list)
        compressed_bytes = serialize_pack(
            words_sorted, idioms_sorted, reverse_list, out_pack_path,
            collision_stats=collision_stats, compounds_list=compounds_sorted,
            build_id=pack_build_id,
        )

    section_sizes = compute_section_sizes(
        words_sorted, idioms_sorted, reverse_list,
        compressed_total=compressed_bytes, compounds_list=compounds_sorted,
    )
    report = evaluate_pack_quality_gates(
        words_map=words_map,
        idioms_map=idioms_map,
        reverse_list=reverse_list,
        compressed_bytes=compressed_bytes,
        counters=counters,
        section_sizes=section_sizes,
        compounds_list=compounds_sorted,
        pack_build_id=pack_build_id,
    )

    assert report["passed"], f"Fixture gate failed: {report}"
    assert len(CURATED_IDIOMS_1500) >= 1500
    assert len(CURATED_PHRASAL_VERBS_800) >= 800
    assert len(TOP_100_PHRASAL_VERBS) >= 100
    assert "taxonomicus_obscurus" not in words_map and "untranslated_rare_lemma" not in words_map
    assert "incomplete idiom missing ar" in idioms_map
    assert idioms_map["incomplete idiom missing ar"].get("arStatus") == "arabic_unverified"
    assert idioms_map["incomplete idiom missing ar"].get("arabicVerified") is False
    assert idioms_map["incomplete idiom missing ar"].get("ar") == ""
    assert "all cows eat grass" not in idioms_map and "leopards eating people's faces party" not in idioms_map
    assert "i don't eat beef" not in idioms_map
    assert any(up.get("phrase") == "I don't eat beef" for up in (words_map["eat"].get("usefulPhrases") or []))
    for leak in ("divided up", "shared out", "taken up", "heated up", "taken with", "taken for granted", "played out", "going away", "digging up", "running away", "eats away", "eats with"):
        assert leak not in idioms_map, f"Leak remained: {leak}"
    assert idioms_map["divide up"].get("forms") and any(f["form"] == "divided up" for f in idioms_map["divide up"]["forms"])
    assert idioms_map["eat away"].get("forms") and any(f["form"] == "eats away" for f in idioms_map["eat away"]["forms"])
    assert words_map["caught"].get("inflectionOf", {}).get("base") == "catch"
    assert not words_map["caught"].get("forms")
    assert words_map["undertaken"].get("inflectionOf", {}).get("base") == "undertake"
    assert not words_map["undertaken"].get("forms")
    assert not words_map["run"].get("inflectionOf"), "run must NOT be hijacked by rin"
    assert len(words_map["run"].get("senses") or []) >= 15
    assert not any(v["word"].lower() in ("rin", "ran", "runs", "running") for v in (words_map["run"].get("variants") or []))
    assert normalize_arabic_key((words_map["run"]["senses"][0].get("ar") or "")).startswith("يجري")
    assert "rin in" not in idioms_map
    assert "virus" in words_map and "virus 1" not in words_map and "virus 2" not in words_map
    assert "hueman" not in words_map
    assert "human" in words_map and any(rt["term"] == "human immunodeficiency virus" for rt in (words_map["human"].get("relatedTerms") or []))
    assert "human immunodeficiency virus" not in idioms_map
    assert "ʰ" not in (words_map["eat"].get("phonetic") or "") and "[" not in (words_map["eat"].get("phonetic") or "")
    assert len(compounds_sorted) >= 20_000
    assert any(c["word"] == "hand-made" for c in compounds_sorted)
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
        compounds_list = payload.get("compounds") or []
        reverse_list = payload.get("reverse_ar") or []
        pack_build_id = (payload.get("packBuildId") or (payload.get("meta") or {}).get("packBuildId") or "").strip()
    elif isinstance(payload, list):
        words_list = payload
        idioms_list = []
        compounds_list = []
        reverse_list = []
        pack_build_id = ""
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
    section_sizes = compute_section_sizes(
        words_list, idioms_list, reverse_list,
        compressed_total=compressed_bytes, compounds_list=compounds_list,
    )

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
                        "repaired_glosses": "repaired_glosses",
                        "unverified_ar_senses": "unverified_ar_senses",
                        "unverified_ar_idioms": "unverified_ar_idioms",
                        "incomplete_idioms": "removed_incomplete_idioms",
                        "noise_idioms": "removed_noise_idioms",
                        "moved_useful_phrases": "moved_useful_phrases",
                        "empty_words": "removed_empty_words",
                        "folded_inflected_idioms": "folded_inflected_idioms",
                    }
                    if k in key_map and v:
                        existing_counters[key_map[k]] = v
                if prev_rep.get("mt_stats"):
                    existing_counters["mt_stats"] = prev_rep["mt_stats"]
                if prev_rep.get("gemini_stats"):
                    existing_counters["gemini_stats"] = prev_rep["gemini_stats"]
        except Exception:
            pass
    if isinstance(payload, dict) and not existing_counters.get("gemini_stats"):
        meta_gm = (payload.get("meta") or {}).get("geminiMeanings")
        if isinstance(meta_gm, dict) and meta_gm:
            existing_counters["gemini_stats"] = meta_gm

    report = evaluate_pack_quality_gates(
        words_map=words_map,
        idioms_map=idioms_map,
        reverse_list=reverse_list,
        compressed_bytes=compressed_bytes,
        counters=existing_counters or None,
        section_sizes=section_sizes,
        compounds_list=compounds_list,
        pack_build_id=pack_build_id,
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
    parser.add_argument("--fail-on-gate", action="store_true", help="Fail non-zero if integrity gates fail")
    parser.add_argument("--verify-fixtures", action="store_true", help="Run deterministic offline quality-gate harness")
    parser.add_argument("--fixture-pack-out", default="", help="Optional .json.gz path to serialize the fixture pack")
    parser.add_argument("--verify-pack", default="", help="Verify an already-built dictionary pack")
    parser.add_argument("--report-out", default="", help="Optional JSON metrics report path")
    parser.add_argument("--markdown-report", default="", help="Optional Markdown pack metrics report path")
    parser.add_argument("--print-failed-summary", default="", help="Print Failed Gates line + top 30 samples from an existing JSON report")
    parser.add_argument("--disable-mt", action="store_true", help="Disable Argos Translate EN<->AR step")
    parser.add_argument("--disable-opus", action="store_true", help="Skip downloading OPUS parallel corpora (uses cache if present)")
    parser.add_argument("--opus-budget-seconds", type=float, default=180.0, help="Wall-clock budget (seconds) for OPUS download & filtering")
    parser.add_argument("--mt-budget-seconds", type=float, default=DEFAULT_MT_WALL_SECONDS, help="Wall-clock budget (seconds) for live OPUS-MT round-trip generation")
    parser.add_argument("--disable-gemini", action="store_true", help="Disable live Gemini API Arabic meanings generation (still merges cached AI meanings)")
    parser.add_argument("--gemini-budget-seconds", type=float, default=1200.0, help="Wall-clock budget (seconds) for CI Gemini Arabic meanings generation")
    parser.add_argument("--gemini-batch-size", type=int, default=20, help="Words per Gemini API request")
    parser.add_argument("--gemini-min-interval", type=float, default=4.5, help="Minimum seconds between Gemini API requests (free-tier rate limit)")
    parser.add_argument("--gemini-model", default="", help="Optional Gemini model override (defaults to GEMINI_MODEL env or gemini-2.5-flash)")
    parser.add_argument("--skip-gate-report", action="store_true", help="Skip printing full gate report after pack serialization (still prints Failed Gates summary at end)")
    args = parser.parse_args()

    if args.print_failed_summary:
        with open(args.print_failed_summary, "r", encoding="utf-8") as rf:
            rep = json.load(rf)
        print_failed_gates_summary(rep)
        return

    if args.verify_pack:
        report = verify_built_pack(args.verify_pack, args.report_out or None)
        if args.markdown_report:
            write_markdown_report(report, args.markdown_report, source_label=os.path.basename(args.verify_pack))
        if args.fail_on_gate and not report.get("integrity_passed", report.get("passed")):
            sys.exit(1)
        return

    if args.verify_fixtures:
        report = run_fixture_verification(args.report_out or None, args.fixture_pack_out or None)
        if args.markdown_report:
            write_markdown_report(report, args.markdown_report, source_label="synthetic-fixtures")
        if args.fail_on_gate and not report.get("integrity_passed", report.get("passed")):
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
    apply_curated_arabic_verbs(words_map, reverse_ar)
    apply_curated_core_words(words_map, reverse_ar, idioms_map=idioms_map)
    resolve_inflection_links_and_inherit_base(words_map, reverse_ar, freq_ranks=freq_ranks)
    apply_curated_idioms(idioms_map)
    apply_curated_useful_phrases(words_map)
    apply_common_names(words_map, reverse_ar)
    apply_curated_ambiguous_arabic(reverse_ar)
    apply_colloquial_seed_to_pack(words_map, reverse_ar)
    fold_and_prune_inflected_idioms(idioms_map, words_map, counters)

    mt_cache_path = os.path.join(args.cache_dir, "mt_roundtrip_cache.json.gz")
    translator = LocalRoundTripTranslator(
        enable_mt=not args.disable_mt,
        cache_path=mt_cache_path,
        wall_budget_seconds=args.mt_budget_seconds,
    )
    try:
        enrich_and_prune_coverage(words_map, idioms_map, translator, tatoeba_examples, counters)
    finally:
        translator.save_cache()
    compounds_sorted = build_compounds_and_link_components(words_map, reverse_ar, omwn_all_synsets=omwn_all_synsets)
    unresolved_meta = vocalize_pack_and_reconcile_reverse(
        words_map, idioms_map, reverse_ar, voc_gloss_profiles=voc_gloss_profiles
    )
    finalize_word_senses(words_map)

    try:
        import opus_corpora_enrichment as opus_enrich
        en_target_words = {
            (v.get("word") or "").strip().lower()
            for v in words_map.values()
            if (v.get("lang") or "en") == "en"
        }
        opus_word_examples = {}
        opus_stats = {}
        if not args.disable_opus:
            opus_word_examples, opus_stats = opus_enrich.load_and_cache_opus_pairs(
                cache_dir=args.cache_dir,
                target_words=en_target_words,
                wall_budget_seconds=args.opus_budget_seconds,
                has_ellipsis_fn=has_ellipsis_truncation,
                has_embedded_latin_fn=has_embedded_latin_word_in_arabic,
            )
        rich_stats = opus_enrich.attach_rich_corpus_data(
            words_map=words_map,
            tatoeba_examples=tatoeba_examples,
            opus_word_examples=opus_word_examples,
            has_ellipsis_fn=has_ellipsis_truncation,
            has_embedded_latin_fn=has_embedded_latin_word_in_arabic,
        )
        print(f"[opus-enrich] {rich_stats} | corpus_pairs={opus_stats}")
        val20 = opus_enrich.validate_20_common_words(words_map)
        present20 = sum(1 for v in val20.values() if v.get("present"))
        print(f"[validate-20] present={present20}/20")
    except Exception as exc:
        print(f"[warn] OPUS enrichment skipped ({exc})", file=sys.stderr)

    gemini_stats = {}
    try:
        import gemini_ar_meanings as gemini_meanings
        gemini_stats = gemini_meanings.enrich_words_with_gemini_meanings(
            words_map=words_map,
            cache_dir=args.cache_dir,
            enable_gemini=not args.disable_gemini,
            model=args.gemini_model,
            batch_size=args.gemini_batch_size,
            min_interval_seconds=args.gemini_min_interval,
            wall_budget_seconds=args.gemini_budget_seconds,
            bad_tokens_by_word=BAD_SENSE_AR_BY_HEADWORD,
            is_bare_grammar_fn=is_bare_grammar_label_ar,
            has_ellipsis_fn=has_ellipsis_truncation,
        )
        counters["gemini_stats"] = gemini_stats
    except Exception as exc:
        print(f"[warn] Gemini meanings enrichment skipped ({exc})", file=sys.stderr)

    words_sorted = sorted(words_map.values(), key=lambda x: (x.get("rank", 999999), x["word"]))
    idioms_sorted = sorted(
        idioms_map.values(),
        key=lambda x: (0 if x.get("arabicVerified", True) else 1, x.get("rank", 999999), x["phrase"]),
    )

    kept_en_words = {k for k, v in words_map.items() if (v.get("lang") or "en") == "en"}
    reverse_list = build_reverse_list_from_reconciled(reverse_ar, unresolved_meta, kept_en_words=kept_en_words)

    pack_build_id = f"v{PACK_SCHEMA_VERSION}-{datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ')}"
    max_words = len(words_sorted)
    max_idioms = len(idioms_sorted)
    max_compounds = len(compounds_sorted)
    max_reverse = min(len(reverse_list), MAX_REVERSE_FORMS)
    size_bytes = 0
    w_slice = words_sorted
    i_slice = idioms_sorted
    c_slice = compounds_sorted
    r_slice = reverse_list

    for attempt in range(1, 7):
        w_slice = words_sorted[:max_words]
        i_slice = idioms_sorted[:max_idioms]
        c_slice = compounds_sorted[:max_compounds]
        r_slice = reverse_list[:max_reverse]
        slice_collisions = analyze_arabic_collisions(r_slice)
        size_bytes = serialize_pack(
            w_slice, i_slice, r_slice, args.out,
            collision_stats=slice_collisions, compounds_list=c_slice,
            build_id=pack_build_id,
            gemini_stats=gemini_stats or None,
        )
        size_mb = size_bytes / (1024 * 1024)
        print(
            f"[pack attempt {attempt}] words={len(w_slice):,}, idioms={len(i_slice):,}, "
            f"compounds={len(c_slice):,}, reverse_ar={len(r_slice):,}, size={size_mb:.2f} MB"
        )
        if size_bytes <= MAX_PACK_BYTES:
            break
        max_words = max(25_000, int(max_words * 0.78))
        max_reverse = max(35_000, int(max_reverse * 0.78))
        max_idioms = max(8_000, int(max_idioms * 0.85))
        max_compounds = max(20_000, int(max_compounds * 0.85))

    final_words_map = {
        (f"ar:{w['word']}" if (w.get("lang") or "en") == "ar" else w["word"].lower()): w
        for w in w_slice
    }
    final_idioms_map = {i["phrase"].lower(): i for i in i_slice}
    section_sizes = compute_section_sizes(
        w_slice, i_slice, r_slice,
        compressed_total=size_bytes, compounds_list=c_slice,
    )
    gate_report = evaluate_pack_quality_gates(
        words_map=final_words_map,
        idioms_map=final_idioms_map,
        reverse_list=r_slice,
        compressed_bytes=size_bytes,
        counters=counters,
        section_sizes=section_sizes,
        compounds_list=c_slice,
        pack_build_id=pack_build_id,
    )
    if args.report_out:
        with open(args.report_out, "w", encoding="utf-8") as rf:
            json.dump(gate_report, rf, indent=2, ensure_ascii=False)
    if args.markdown_report:
        write_markdown_report(gate_report, args.markdown_report, source_label=os.path.basename(args.out))
    if not args.skip_gate_report:
        print_gate_diagnostics(gate_report)
    else:
        print_failed_gates_summary(gate_report)
    if args.fail_on_gate and not gate_report.get("integrity_passed", gate_report.get("passed")):
        sys.exit(1)


if __name__ == "__main__":
    main()

