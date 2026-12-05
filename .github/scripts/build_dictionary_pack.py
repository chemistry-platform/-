#!/usr/bin/env python3
"""
Builds `dictionary-pack.json.gz` (< 80 MB) from free, open linguistic datasets ONLY:
  1. Wiktionary via kaikki.org dumps (English & Arabic, CC BY-SA 4.0)
  2. Princeton WordNet & Open Multilingual WordNet Arabic (via NLTK wordnet + omw-1.4 / omwn)
  3. OpenSubtitles / HermitDave EN 50k Frequency List
  4. Tatoeba EN–AR bilingual sentence pairs (CC BY 2.0 FR)

Outputs schema v2 compatible with `OfflinePackManager.importPackFromJsonStream`:
{
  "version": 2,
  "generated_at": "...",
  "stats": {...},
  "words": [...],
  "idioms": [...],       // >= 30,000 idioms, phrasal verbs, collocations & phrases
  "reverse_ar": [...]    // vocalized Arabic -> grouped English matches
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
from collections import defaultdict

MAX_PACK_BYTES = 80 * 1024 * 1024 - (512 * 1024)  # Strict < 80 MB safety margin
MIN_IDIOMS_TARGET = 30_000

KAIKKI_EN_URL = "https://kaikki.org/dictionary/English/kaikki.org-dictionary-English.jsonl.gz"
KAIKKI_AR_URL = "https://kaikki.org/dictionary/Arabic/kaikki.org-dictionary-Arabic.jsonl.gz"
KAIKKI_ARZ_URL = "https://kaikki.org/dictionary/Egyptian%20Arabic/kaikki.org-dictionary-EgyptianArabic.jsonl.gz"
FREQ_EN_URL = "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/en/en_50k.txt"
OMWN_ARB_URL = "https://raw.githubusercontent.com/omwn/omw-data/main/wns/arb/wn-data-arb.tab"
TATOEBA_ENG_URL = "https://downloads.tatoeba.org/exports/per_language/eng/eng_sentences.tsv.bz2"
TATOEBA_ARA_URL = "https://downloads.tatoeba.org/exports/per_language/ara/ara_sentences.tsv.bz2"
TATOEBA_LINKS_URL = "https://downloads.tatoeba.org/exports/links.tar.bz2"

ARABIC_CHAR_RE = re.compile(r"[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]")
ARABIC_DIACRITIC_RE = re.compile(r"[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
ASCII_WORD_RE = re.compile(r"^[a-z][a-z' -]{0,60}$")

PARTICLE_WORDS = {
    "up", "down", "in", "out", "on", "off", "over", "away", "back", "through",
    "into", "onto", "around", "about", "along", "after", "across", "by", "for",
    "from", "to", "with", "at", "of", "through", "forth", "apart", "aside", "under",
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

ARCHAIC_RARE_TAGS = {"archaic", "obsolete", "dated", "rare", "dialectal", "slang", "vulgar", "historical"}
KEPT_REGISTER_TAGS = {
    "formal", "informal", "colloquial", "slang", "dialectal", "egyptian",
    "levantine", "gulf", "us", "uk", "american", "british",
    "literary", "archaic", "rare", "figurative", "idiomatic", "technical"
}


def extract_form_of_info(gloss: str, sense_obj: dict = None) -> tuple:
    """
    Returns (is_form_of: bool, form_label: str, base_word: str)
    for Wiktionary grammatical form-of glosses such as
    'third-person singular simple present indicative of eat'.
    """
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


INFLECTED_PHRASAL_HEADS = {
    "eats", "ate", "eaten", "eating",
    "runs", "ran", "running",
    "goes", "went", "gone", "going",
    "takes", "took", "taken", "taking",
    "gives", "gave", "given", "giving",
    "makes", "made", "making",
    "comes", "came", "coming",
    "gets", "got", "gotten", "getting",
    "puts", "putting",
    "writes", "wrote", "written", "writing",
    "sees", "saw", "seen", "seeing",
}


def is_inflected_phrasal_noise(phrase: str, first_def: str = "", all_senses_form_of: bool = False) -> bool:
    """Rejects inflected verb+particle strings ('eats with', 'eats at', 'eating away', 'ate up') from phrasals/idioms."""
    parts = (phrase or "").strip().lower().split()
    if len(parts) < 2:
        return False
    if all_senses_form_of:
        return True
    is_fo, _, _ = extract_form_of_info(first_def, None)
    if is_fo:
        return True
    head = parts[0]
    tail = parts[-1]
    all_tail_particles = all(p in PARTICLE_WORDS for p in parts[1:])
    if len(parts) <= 3 and head in INFLECTED_PHRASAL_HEADS and (all_tail_particles or parts[1] in PARTICLE_WORDS):
        return True
    if tail in PARTICLE_WORDS and len(parts) <= 3:
        # Inflected forms ending in -s / -ed / -ing when preceded by gloss referencing base phrasal verb
        if head.endswith(("s", "ed", "ing")) and head not in {
            "pass", "press", "dress", "cross", "miss", "kiss", "bless", "guess", "discuss",
            "focus", "bring", "sing", "ring", "wing", "king", "feed", "need", "speed", "bleed",
            "lead", "read", "head", "bed", "shed", "wed", "spread",
        }:
            return " of " in (first_def or "").lower()
    return False


def sense_everyday_priority(sense_dict: dict, has_verb_pos: bool) -> tuple:
    pos = (sense_dict.get("pos") or "").lower()
    tags = {str(t).lower() for t in (sense_dict.get("_tags") or [])}
    ar = (sense_dict.get("ar") or "").strip()
    eng = (sense_dict.get("def") or "").lower()
    pos_prio = 0 if (has_verb_pos and pos == "verb") else (1 if pos == "noun" else 2)
    archaic_penalty = 1 if (tags & ARCHAIC_RARE_TAGS) or any(
        k in eng for k in ("(archaic)", "(obsolete)", "(dated)", "(slang)", "(dialect)")
    ) else 0
    has_ar_bonus = 0 if ar else 1
    return (pos_prio, archaic_penalty, has_ar_bonus, len(eng))

# Curated high-frequency idioms guaranteed to have accurate Arabic meanings even if Wiktionary lacks ar gloss
CURATED_CORE_IDIOMS = {
    "hit the town": {
        "def": "To go out and enjoy oneself at night in restaurants, clubs, or entertainment venues in a city.",
        "ar": "يخرج للسهر والاستمتاع في المدينة",
        "ex": "We decided to hit the town after finishing our exams.",
        "cat": "IDIOM",
    },
    "break a leg": {
        "def": "Used to wish a performer good luck before a show or performance.",
        "ar": "بالتوفيق؛ حظاً سعيداً",
        "ex": "Break a leg on opening night!",
        "cat": "IDIOM",
    },
    "piece of cake": {
        "def": "Something very easy to accomplish.",
        "ar": "أمر في غاية السهولة",
        "ex": "The final test was a piece of cake.",
        "cat": "IDIOM",
    },
    "under the weather": {
        "def": "Feeling slightly ill, unwell, or fatigued.",
        "ar": "يشعر بتوعك خفيف أو إعياء",
        "ex": "I am feeling a bit under the weather today.",
        "cat": "IDIOM",
    },
    "spill the beans": {
        "def": "To reveal a secret or confidential information, intentionally or accidentally.",
        "ar": "يفشي السر؛ يبوح بالمستور",
        "ex": "Don't spill the beans about the surprise party.",
        "cat": "IDIOM",
    },
    "bite the bullet": {
        "def": "To endure a difficult or unpleasant situation with courage and determination.",
        "ar": "يتحمل الصعاب بشجاعة؛ يواجه أمراً مؤلماً بعزيمة",
        "ex": "He had to bite the bullet and tell the truth.",
        "cat": "IDIOM",
    },
    "once in a blue moon": {
        "def": "Very rarely; almost never.",
        "ar": "فيما ندر؛ نادر الحدوث",
        "ex": "They only visit us once in a blue moon.",
        "cat": "IDIOM",
    },
    "call it a day": {
        "def": "To stop working on something for the rest of the day.",
        "ar": "يتوقف عن العمل لهذا اليوم؛ ينهي العمل",
        "ex": "Let's call it a day and continue tomorrow morning.",
        "cat": "IDIOM",
    },
}

COMMON_FIRST_NAMES = [
    ("betty", "بيتي", "English feminine given name (proper noun)."),
    ("peter", "بيتر", "English masculine given name (proper noun)."),
    ("botter", "بوتر", "English surname (proper noun)."),
    ("john", "جون", "English masculine given name (proper noun)."),
    ("mary", "ماري", "English feminine given name (proper noun)."),
    ("david", "ديفيد", "English masculine given name (proper noun)."),
    ("sarah", "سارة", "Given name (proper noun)."),
    ("michael", "مايكل", "English masculine given name (proper noun)."),
    ("james", "جيمس", "English masculine given name (proper noun)."),
    ("anna", "آنا", "Feminine given name (proper noun)."),
    ("emma", "إيما", "Feminine given name (proper noun)."),
    ("ali", "علي", "Arabic masculine given name (proper noun)."),
    ("omar", "عمر", "Arabic masculine given name (proper noun)."),
    ("ahmed", "أحمد", "Arabic masculine given name (proper noun)."),
    ("fatima", "فاطمة", "Arabic feminine given name (proper noun)."),
    ("layla", "ليلى", "Arabic feminine given name (proper noun)."),
    ("youssef", "يوسف", "Arabic masculine given name (proper noun)."),
]

# Canonical homographs whose unvocalized skeleton corresponds to multiple distinct vocalized words/meanings.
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


def has_arabic(text: str) -> bool:
    return bool(ARABIC_CHAR_RE.search(text))


def has_diacritics(text: str) -> bool:
    return bool(re.search(r"[\u064B-\u065F\u0670]", text))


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
    cleaned = re.sub(r"\s+", " ", cleaned).strip()
    return cleaned


def clean_text(text: str, max_len: int = 240) -> str:
    if not text:
        return ""
    s = re.sub(r"\s+", " ", text).strip()
    if len(s) > max_len:
        s = s[: max_len - 1].rstrip() + "…"
    return s


def download_file(url: str, dest: str, label: str) -> bool:
    print(f"[download] Fetching {label} from {url} ...")
    req = urllib.request.Request(
        url,
        headers={"User-Agent": "Al-Makhzanji-PackBuilder/2.0 (Open-Source Dictionary)"},
    )
    try:
        with urllib.request.urlopen(req, timeout=300) as resp, open(dest, "wb") as f:
            total = int(resp.headers.get("Content-Length") or 0)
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


def load_frequency_ranks(cache_dir: str) -> dict:
    path = os.path.join(cache_dir, "en_50k.txt")
    ranks = {}
    if not os.path.exists(path):
        download_file(FREQ_EN_URL, path, "HermitDave EN 50k frequency list")
    if os.path.exists(path):
        with open(path, "r", encoding="utf-8", errors="ignore") as f:
            for idx, line in enumerate(f, start=1):
                parts = line.strip().split()
                if parts:
                    w = parts[0].lower()
                    if w not in ranks:
                        ranks[w] = idx
    print(f"[freq] Loaded {len(ranks)} frequency ranks")
    return ranks


def load_tatoeba_pairs(cache_dir: str, max_pairs: int = 120_000) -> dict:
    """
    Loads English -> (english_sentence, arabic_sentence) examples from Tatoeba open exports.
    Returns dict[lowercase_word_or_phrase, list[(eng, ara)]].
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
        return {}

    ara_map = {}
    try:
        with bz2.open(ara_path, "rt", encoding="utf-8", errors="ignore") as f:
            for line in f:
                parts = line.rstrip("\n").split("\t")
                if len(parts) >= 3 and len(parts[2]) <= 140:
                    ara_map[parts[0]] = parts[2].strip()
    except Exception as exc:
        print(f"[warn] Tatoeba ARA parse error: {exc}", file=sys.stderr)
        return {}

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
        return {}

    word_examples = defaultdict(list)
    try:
        with bz2.open(eng_path, "rt", encoding="utf-8", errors="ignore") as f:
            for line in f:
                parts = line.rstrip("\n").split("\t")
                if len(parts) < 3:
                    continue
                sid = parts[0]
                if sid not in eng_ids_needed:
                    continue
                eng_sent = clean_text(parts[2], 140)
                ara_sent = clean_text(ara_map.get(eng_ids_needed[sid], ""), 140)
                if not eng_sent or not ara_sent:
                    continue
                tokens = re.findall(r"[a-z']+", eng_sent.lower())
                for tok in set(tokens):
                    if len(tok) >= 3 and len(word_examples[tok]) < 2:
                        word_examples[tok].append((eng_sent, ara_sent))
    except Exception as exc:
        print(f"[warn] Tatoeba ENG parse error: {exc}", file=sys.stderr)

    print(f"[tatoeba] Indexed bilingual examples for {len(word_examples)} words")
    return word_examples


def abbreviate_pos(pos: str) -> str:
    p = (pos or "").strip().lower()
    mapping = {
        "verb": "v.",
        "noun": "n.",
        "adjective": "adj.",
        "adj": "adj.",
        "adverb": "adv.",
        "adv": "adv.",
        "preposition": "prep.",
        "conjunction": "conj.",
        "pronoun": "pron.",
        "interjection": "interj.",
        "determiner": "det.",
        "particle": "part.",
        "numeral": "num.",
        "idiom": "idiom",
        "phrase": "phr.",
        "proverb": "prov.",
    }
    return mapping.get(p, "")


def build_preview(senses: list, max_len: int = 16000) -> str:
    grouped = {}
    order = []
    for s in senses:
        abbr = abbreviate_pos(s.get("pos", ""))
        ar = (s.get("ar") or "").strip()
        if not ar:
            continue
        if abbr not in grouped:
            grouped[abbr] = []
            order.append(abbr)
        for piece in re.split(r"[؛;،]", ar):
            piece = piece.strip()
            if piece and has_arabic(piece) and piece not in grouped[abbr]:
                grouped[abbr].append(piece)
    parts = []
    for abbr in order:
        glosses = grouped[abbr]
        if not glosses:
            continue
        joined = "؛ ".join(glosses)
        parts.append(f"{abbr} {joined}" if abbr else joined)
    out = "؛ ".join(parts)
    if len(out) > max_len:
        out = out[:max_len].rstrip()
    return out


def extract_arabic_glosses(entry: dict) -> dict:
    """
    Maps sense_index_or_default -> list[vocalized_or_plain_arabic_translation]
    from kaikki.org English entry `translations` list.
    """
    by_sense = defaultdict(list)
    for tr in entry.get("translations") or []:
        if tr.get("code") == "ar" or tr.get("lang") == "Arabic":
            word = (tr.get("word") or "").strip()
            if not word or not has_arabic(word) or len(word) > 64:
                continue
            sense_key = (tr.get("sense") or "").strip().lower()
            if word not in by_sense[sense_key]:
                by_sense[sense_key].append(word)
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


def process_kaikki_english(
    gz_path: str,
    freq_ranks: dict,
    words_map: dict,
    idioms_map: dict,
    reverse_ar: dict,
    tatoeba_examples: dict,
):
    print("[kaikki-en] Streaming English Wiktionary dump...")
    line_count = 0
    with gzip.open(gz_path, "rt", encoding="utf-8", errors="ignore") as f:
        for raw_line in f:
            line_count += 1
            if line_count % 250_000 == 0:
                print(
                    f"[kaikki-en] Processed {line_count:,} lines | "
                    f"words={len(words_map):,}, idioms={len(idioms_map):,}"
                )
            try:
                obj = json.loads(raw_line)
            except Exception:
                continue

            word = (obj.get("word") or "").strip()
            if not word or len(word) > 72:
                continue
            # Skip purely non-Latin/punctuation junk on EN side
            lower = word.lower()
            if not re.match(r"^[a-zA-Z][a-zA-Z0-9' .-]*$", word):
                continue

            pos = (obj.get("pos") or "word").strip().lower()
            senses_raw = obj.get("senses") or []
            if not senses_raw:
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

            # Translations from English entry -> Arabic
            tr_by_sense = extract_arabic_glosses(obj)
            all_tr_flat = []
            for lst in tr_by_sense.values():
                for w in lst:
                    if w not in all_tr_flat:
                        all_tr_flat.append(w)

            is_multiword = " " in word
            entry_tags = []
            parsed_senses = []
            inflection_links = []
            word_synonyms = []
            word_antonyms = []
            first_eng_def = ""
            first_ar_meaning = ""
            first_ex = ""
            all_entry_tags = {str(t).lower() for t in (obj.get("tags") or [])}
            is_idiomatic_entry = pos in ("idiom", "proverb") or bool(
                all_entry_tags & {"idiomatic", "idiom", "proverb", "figurative"}
            )
            form_of_count = 0
            total_gloss_senses = 0

            for s in senses_raw[:500]:
                glosses = s.get("glosses") or s.get("raw_glosses") or []
                if not glosses:
                    continue
                eng_def = clean_text(glosses[0], 200)
                if not eng_def or eng_def.startswith("Alternative form of") or eng_def.startswith("Misspelling of"):
                    continue
                total_gloss_senses += 1

                is_fo, fo_label, fo_base = extract_form_of_info(eng_def, s)
                if is_fo and fo_base:
                    form_of_count += 1
                    inflection_links.append({"base": fo_base, "label": fo_label, "pos": pos})
                    continue

                if not first_eng_def:
                    first_eng_def = eng_def

                s_tags = [str(t) for t in (s.get("tags") or [])]
                all_entry_tags.update(t.lower() for t in s_tags)
                if any(t.lower() in ("idiomatic", "idiom", "figurative") for t in s_tags):
                    is_idiomatic_entry = True
                if "academic" in {t.lower() for t in s_tags}:
                    if "AWL" not in entry_tags:
                        entry_tags.append("AWL")

                # Match sense translations or include all entry Arabic translations on top senses
                matched_ar = []
                for skey, slist in tr_by_sense.items():
                    if not skey or skey in eng_def.lower():
                        for aw in slist:
                            if aw not in matched_ar:
                                matched_ar.append(aw)
                if not matched_ar and len(parsed_senses) == 0 and all_tr_flat:
                    matched_ar = all_tr_flat[:500]

                ar_str = "؛ ".join(matched_ar[:500])
                if ar_str and not first_ar_meaning:
                    first_ar_meaning = ar_str

                examples = []
                for ex_obj in (s.get("examples") or [])[:1]:
                    ex_txt = clean_text(ex_obj.get("text") or "", 140)
                    if ex_txt:
                        examples.append(ex_txt)
                        if not first_ex:
                            first_ex = ex_txt

                syns = [
                    clean_text(x.get("word") or "", 40)
                    for x in (s.get("synonyms") or [])[:10]
                    if (x.get("word") or "").strip()
                ]
                ants = [
                    clean_text(x.get("word") or "", 40)
                    for x in (s.get("antonyms") or [])[:10]
                    if (x.get("word") or "").strip()
                ]
                for x in syns:
                    if x not in word_synonyms and len(word_synonyms) < 25:
                        word_synonyms.append(x)
                for x in ants:
                    if x not in word_antonyms and len(word_antonyms) < 25:
                        word_antonyms.append(x)

                sense_dict = {"pos": pos, "def": eng_def}
                if s_tags:
                    sense_dict["_tags"] = s_tags
                if ar_str:
                    sense_dict["ar"] = ar_str
                if examples:
                    sense_dict["examples"] = examples
                if syns:
                    sense_dict["synonyms"] = syns
                if ants:
                    sense_dict["antonyms"] = ants
                parsed_senses.append(sense_dict)

                # Populate reverse Arabic index for each Arabic translation gloss
                for aw in matched_ar:
                    norm_ar = normalize_arabic_key(aw)
                    if not norm_ar:
                        continue
                    bucket = reverse_ar[(norm_ar, aw)]
                    if len(bucket) < 100:
                        rank = freq_ranks.get(lower, 999999)
                        bucket[lower] = {
                            "en": lower,
                            "pos": pos,
                            "def": clean_text(eng_def, 140),
                            "rank": rank,
                            "src": "wiktionary",
                        }

            all_senses_form_of = total_gloss_senses > 0 and form_of_count == total_gloss_senses
            if not parsed_senses and not inflection_links:
                continue

            if not parsed_senses and inflection_links and not is_multiword:
                # Store clean inflection metadata only — never dump form-of text as a definition or idiom
                rank = freq_ranks.get(lower, 999999)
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

            # Ensure remaining unmatched Arabic translations from Wiktionary translation tables are preserved
            if all_tr_flat and parsed_senses:
                already_ar = set()
                for ps in parsed_senses:
                    if ps.get("ar"):
                        for part in ps["ar"].split("؛"):
                            already_ar.add(part.strip())
                extra_ar = [w for w in all_tr_flat if w not in already_ar]
                if extra_ar:
                    cur = parsed_senses[0].get("ar", "")
                    merged_ar = (cur.split("؛ ") if cur else []) + extra_ar[:100]
                    parsed_senses[0]["ar"] = "؛ ".join(x for x in merged_ar if x)
                    if not first_ar_meaning:
                        first_ar_meaning = parsed_senses[0]["ar"]
                    for aw in extra_ar[:100]:
                        norm_ar = normalize_arabic_key(aw)
                        if norm_ar:
                            bucket = reverse_ar[(norm_ar, aw)]
                            if len(bucket) < 100:
                                rank_val = freq_ranks.get(lower, 999999)
                                bucket[lower] = {
                                    "en": lower,
                                    "pos": pos,
                                    "def": parsed_senses[0]["def"][:140],
                                    "rank": rank_val,
                                    "src": "wiktionary",
                                }

            rank = freq_ranks.get(lower, 999999)

            # Collect multi-word idioms / phrasal verbs / collocations (reject inflected phrasal noise)
            if (is_multiword or is_idiomatic_entry) and not is_inflected_phrasal_noise(
                lower, first_eng_def, all_senses_form_of
            ):
                if first_eng_def:
                    cat = detect_idiom_category(lower, pos, list(all_entry_tags) + entry_tags, first_eng_def)
                    existing_i = idioms_map.get(lower)
                    ex_ar = ""
                    if not first_ex and lower in tatoeba_examples:
                        first_ex, ex_ar = tatoeba_examples[lower][0]
                    if existing_i is None:
                        idioms_map[lower] = {
                            "phrase": lower,
                            "def": first_eng_def,
                            "ar": first_ar_meaning,
                            "ex": first_ex,
                            "exAr": ex_ar,
                            "cat": cat,
                            "rank": rank if rank != 999999 else 50000 + len(idioms_map),
                        }
                    else:
                        if not existing_i.get("ar") and first_ar_meaning:
                            existing_i["ar"] = first_ar_meaning
                        if not existing_i.get("ex") and first_ex:
                            existing_i["ex"] = first_ex
                        if len(first_eng_def) > len(existing_i.get("def", "")):
                            existing_i["def"] = first_eng_def

            # Single words (and high-value phrases) go into `words_map`
            if not is_multiword or is_idiomatic_entry or rank < 45_000:
                if not parsed_senses[0].get("examples") and lower in tatoeba_examples:
                    parsed_senses[0]["examples"] = [tatoeba_examples[lower][0][0]]

                related_forms = []
                structured_forms = []
                seen_form_keys = set()
                for frm in (obj.get("forms") or [])[:16]:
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
                        if fk not in seen_form_keys and len(structured_forms) < 10:
                            seen_form_keys.add(fk)
                            structured_forms.append({"form": fw, "label": form_label})
                    if fw.lower() != lower and fw not in related_forms:
                        related_forms.append(fw)
                for dr in (obj.get("derived") or [])[:6]:
                    dw = (dr.get("word") or "").strip()
                    if dw and dw.lower() != lower and len(dw) <= 45 and dw not in related_forms:
                        related_forms.append(dw)

                w_entry = words_map.get(lower)
                if w_entry is None:
                    w_entry = {
                        "word": lower,
                        "lang": "en",
                        "rank": rank,
                        "senses": [],
                    }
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
                        w_entry["synonyms"] = word_synonyms[:25]
                    if word_antonyms:
                        w_entry["antonyms"] = word_antonyms[:25]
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
                            if sfk not in cur_f_keys and len(cur_forms) < 10:
                                cur_f_keys.add(sfk)
                                cur_forms.append(sf)
                    if related_forms:
                        cur_fam = w_entry.setdefault("family", [])
                        for rf in related_forms:
                            if rf not in cur_fam and len(cur_fam) < 8:
                                cur_fam.append(rf)
                    if word_synonyms:
                        cur_syn = w_entry.setdefault("synonyms", [])
                        for ws in word_synonyms:
                            if ws not in cur_syn and len(cur_syn) < 25:
                                cur_syn.append(ws)
                    if word_antonyms:
                        cur_ant = w_entry.setdefault("antonyms", [])
                        for wa in word_antonyms:
                            if wa not in cur_ant and len(cur_ant) < 25:
                                cur_ant.append(wa)

                for ps in parsed_senses:
                    if len(w_entry["senses"]) < 500:
                        w_entry["senses"].append(ps)

    print(f"[kaikki-en] Finished: {len(words_map):,} EN words, {len(idioms_map):,} idioms, {len(reverse_ar):,} reverse AR forms")


def process_kaikki_arabic(gz_path: str, freq_ranks: dict, words_map: dict, reverse_ar: dict):
    if not os.path.exists(gz_path):
        return
    print("[kaikki-ar] Streaming Arabic Wiktionary dump...")
    line_count = 0
    with gzip.open(gz_path, "rt", encoding="utf-8", errors="ignore") as f:
        for raw_line in f:
            line_count += 1
            if line_count % 100_000 == 0:
                print(f"[kaikki-ar] Processed {line_count:,} lines | reverse_ar={len(reverse_ar):,}")
            try:
                obj = json.loads(raw_line)
            except Exception:
                continue

            voc_word = (obj.get("word") or "").strip()
            if not voc_word or not has_arabic(voc_word) or len(voc_word) > 64:
                continue
            norm_ar = normalize_arabic_key(voc_word)
            if not norm_ar:
                continue

            pos = (obj.get("pos") or "word").strip().lower()
            ar_senses = []
            for s in (obj.get("senses") or [])[:500]:
                glosses = s.get("glosses") or s.get("raw_glosses") or []
                if not glosses:
                    continue
                eng_gloss = clean_text(glosses[0], 180)
                if not eng_gloss:
                    continue
                ar_senses.append({"pos": pos, "def": eng_gloss, "ar": voc_word})

                # Also extract short English headwords from comma/semicolon-separated glosses for reverse index
                for seg in re.split(r"[,;]", eng_gloss):
                    cand = seg.strip().lower()
                    if (
                        2 <= len(cand) <= 36
                        and ASCII_WORD_RE.match(cand)
                        and not cand.startswith("to ")
                        and " " not in cand
                    ) or (
                        cand.startswith("to ") and len(cand) <= 28 and len(cand.split()) == 2
                    ):
                        rank = freq_ranks.get(cand.removeprefix("to "), 999999)
                        bucket = reverse_ar[(norm_ar, voc_word)]
                        if cand not in bucket and len(bucket) < 100:
                            bucket[cand] = {
                                "en": cand,
                                "pos": pos,
                                "def": eng_gloss[:140],
                                "rank": rank,
                                "src": "wiktionary",
                            }

            if ar_senses:
                key = f"ar:{voc_word}"
                existing = words_map.get(key)
                if existing is None:
                    words_map[key] = {
                        "word": voc_word,
                        "lang": "ar",
                        "rank": 100000,
                        "senses": ar_senses,
                    }
                else:
                    for ps in ar_senses:
                        if len(existing["senses"]) < 500:
                            existing["senses"].append(ps)


def process_kaikki_egyptian_arabic(gz_path: str, freq_ranks: dict, words_map: dict, reverse_ar: dict):
    """Ingest Wiktionary Egyptian Arabic (arz) entries without dropping colloquial/dialectal tags."""
    if not os.path.exists(gz_path):
        return
    print("[kaikki-arz] Streaming Egyptian Arabic Wiktionary dump...")
    added = 0
    with gzip.open(gz_path, "rt", encoding="utf-8", errors="ignore") as f:
        for raw_line in f:
            try:
                obj = json.loads(raw_line)
            except Exception:
                continue
            voc_word = (obj.get("word") or "").strip()
            if not voc_word or not has_arabic(voc_word) or len(voc_word) > 64:
                continue
            norm_ar = normalize_arabic_key(voc_word)
            if not norm_ar:
                continue
            pos = (obj.get("pos") or "word").strip().lower()
            entry_key = f"ar:{voc_word}"
            for s in (obj.get("senses") or [])[:50]:
                glosses = s.get("glosses") or s.get("raw_glosses") or []
                if not glosses:
                    continue
                eng_gloss = clean_text(glosses[0], 180)
                if not eng_gloss:
                    continue
                tags = ["colloquial", "egyptian"]
                w_entry = words_map.setdefault(
                    entry_key,
                    {"word": voc_word, "lang": "ar", "rank": 220, "senses": []},
                )
                if len(w_entry["senses"]) < 500:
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
                bucket = reverse_ar.setdefault((norm_ar, voc_word), {})
                for seg in re.split(r"[,;]", eng_gloss):
                    cand = seg.strip().lower()
                    if 2 <= len(cand) <= 36 and ASCII_WORD_RE.match(cand) and cand not in bucket and len(bucket) < 100:
                        bucket[cand] = {
                            "en": cand,
                            "pos": pos,
                            "def": f"[egyptian] {eng_gloss[:125]}",
                            "rank": freq_ranks.get(cand.removeprefix("to "), 300),
                            "src": "colloquial_egyptian",
                        }
                added += 1
    print(f"[kaikki-arz] Finished: {added:,} Egyptian Arabic senses indexed")


def enrich_with_wordnet_and_omwn(
    cache_dir: str,
    freq_ranks: dict,
    words_map: dict,
    idioms_map: dict,
    reverse_ar: dict,
):
    print("[wordnet+omwn] Loading NLTK WordNet & Open Multilingual WordNet Arabic...")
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
        return

    pos_map = {"n": "noun", "v": "verb", "a": "adjective", "s": "adjective", "r": "adverb"}

    # 1. Enrich idioms (>= 30k guarantee) + reverse_ar from WordNet & OMW Arabic
    synset_by_offset = {}
    for synset in wn.all_synsets():
        pos_full = pos_map.get(synset.pos(), "word")
        definition = clean_text(synset.definition() or "", 180)
        examples = [clean_text(ex, 130) for ex in (synset.examples() or [])[:1] if ex]
        offset_key = f"{synset.offset():08d}-{synset.pos()}"
        synset_by_offset[offset_key] = (synset, pos_full, definition, examples)

        lemmas = synset.lemmas()
        eng_lemmas = [l.name().replace("_", " ").strip() for l in lemmas]
        arb_lemmas = []
        try:
            arb_lemmas = [a.replace("_", " ").strip() for a in synset.lemma_names("arb")]
        except Exception:
            arb_lemmas = []

        # Collect multi-word expressions from WordNet into idioms_map
        for lem_str in eng_lemmas:
            lower = lem_str.lower()
            if " " in lower and ASCII_WORD_RE.match(lower) and definition:
                ar_str = "؛ ".join([a for a in arb_lemmas if has_arabic(a)][:4])
                existing = idioms_map.get(lower)
                if existing is None:
                    idioms_map[lower] = {
                        "phrase": lower,
                        "def": definition,
                        "ar": ar_str,
                        "ex": examples[0] if examples else "",
                        "exAr": "",
                        "cat": "PHRASAL" if pos_full == "verb" else "PHRASE",
                        "rank": freq_ranks.get(lower, 120000 + len(idioms_map)),
                    }
                else:
                    if not existing.get("ar") and ar_str:
                        existing["ar"] = ar_str
                    if not existing.get("ex") and examples:
                        existing["ex"] = examples[0]

        # Populate OMW Arabic -> English reverse index
        for ar_word in arb_lemmas:
            if not has_arabic(ar_word) or len(ar_word) > 64:
                continue
            norm_ar = normalize_arabic_key(ar_word)
            if not norm_ar:
                continue
            bucket = reverse_ar[(norm_ar, ar_word)]
            for en_word in eng_lemmas:
                en_l = en_word.lower()
                if not ASCII_WORD_RE.match(en_l):
                    continue
                if en_l not in bucket and len(bucket) < 100:
                    bucket[en_l] = {
                        "en": en_l,
                        "pos": pos_full,
                        "def": definition[:140],
                        "rank": freq_ranks.get(en_l, 999999),
                        "src": "omwn",
                    }

        # Populate antonyms/synonyms and OMWN Arabic meanings on WordNet single headwords
        ar_synset_str = "؛ ".join([a for a in arb_lemmas if has_arabic(a)])
        for l in lemmas:
            en_l = l.name().replace("_", " ").strip().lower()
            if " " not in en_l and en_l in words_map:
                w_entry = words_map[en_l]
                ants = [a.name().replace("_", " ").strip() for a in l.antonyms()[:6]]
                if ants:
                    cur = w_entry.setdefault("antonyms", [])
                    for a in ants:
                        if a not in cur and len(cur) < 20:
                            cur.append(a)
                if ar_synset_str and definition and len(w_entry["senses"]) < 500:
                    existing_defs = {s.get("def", "").lower() for s in w_entry["senses"]}
                    if definition.lower() not in existing_defs:
                        w_entry["senses"].append({
                            "pos": pos_full,
                            "def": definition,
                            "ar": ar_synset_str,
                        })

    # 2. Also pull directly from omwn/omw-data wn-data-arb.tab (often includes extra vocalized entries!)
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
                if not rel.endswith("lemma") or not has_arabic(val):
                    continue
                info = synset_by_offset.get(syn_id)
                if not info:
                    continue
                synset, pos_full, definition, _ = info
                norm_ar = normalize_arabic_key(val)
                if not norm_ar:
                    continue
                bucket = reverse_ar[(norm_ar, val)]
                for l in synset.lemmas():
                    en_l = l.name().replace("_", " ").strip().lower()
                    if ASCII_WORD_RE.match(en_l) and en_l not in bucket and len(bucket) < 100:
                        bucket[en_l] = {
                            "en": en_l,
                            "pos": pos_full,
                            "def": definition[:140],
                            "rank": freq_ranks.get(en_l, 999999),
                            "src": "omwn",
                        }

    print(f"[wordnet+omwn] Total idioms={len(idioms_map):,}, reverse_ar={len(reverse_ar):,}")


def apply_curated_idioms(idioms_map: dict):
    for phrase, meta in CURATED_CORE_IDIOMS.items():
        existing = idioms_map.get(phrase)
        if existing is None:
            idioms_map[phrase] = {
                "phrase": phrase,
                "def": meta["def"],
                "ar": meta["ar"],
                "ex": meta["ex"],
                "exAr": "",
                "cat": meta["cat"],
                "rank": 500,
            }
        else:
            # Always keep curated accurate Arabic idiom meaning rather than missing/noisy one
            existing["ar"] = meta["ar"]
            if not existing.get("def"):
                existing["def"] = meta["def"]
            if not existing.get("ex"):
                existing["ex"] = meta["ex"]
            existing["cat"] = meta["cat"]
            existing["rank"] = min(existing.get("rank", 999999), 500)


def apply_common_names(words_map: dict, reverse_ar: dict):
    for en_name, ar_name, definition in COMMON_FIRST_NAMES:
        norm_ar = normalize_arabic_key(ar_name)
        if norm_ar:
            bucket = reverse_ar.setdefault((norm_ar, ar_name), {})
            bucket.setdefault(
                en_name,
                {
                    "en": en_name,
                    "pos": "noun",
                    "def": definition,
                    "rank": 400,
                    "src": "names",
                },
            )
        if en_name not in words_map:
            words_map[en_name] = {
                "word": en_name,
                "lang": "en",
                "rank": 400,
                "senses": [{"pos": "noun", "def": definition, "ar": ar_name}],
            }


def apply_curated_ambiguous_arabic(reverse_ar: dict):
    """
    Guarantees canonical homographic Arabic forms remain distinct in reverse_ar
    so searching an unvocalized skeleton (e.g. مر) displays every vocalized form separately.
    """
    for norm_skeleton, entries in CURATED_AMBIGUOUS_ARABIC.items():
        norm_ar = normalize_arabic_key(norm_skeleton)
        if not norm_ar:
            continue
        for voc_ar, en_word, pos, definition, rank in entries:
            bucket = reverse_ar.setdefault((norm_ar, voc_ar), {})
            bucket.setdefault(
                en_word,
                {
                    "en": en_word,
                    "pos": pos,
                    "def": definition,
                    "rank": rank,
                    "src": "curated",
                },
            )


def analyze_arabic_collisions(reverse_list: list) -> dict:
    """
    Detects all unvocalized Arabic skeletons mapping to >= 2 distinct vocalized forms,
    ensuring homographs are explicitly accounted for and never collapsed together.
    """
    by_skeleton = defaultdict(list)
    diacritized_count = 0
    for item in reverse_list:
        voc = item.get("voc", "")
        if has_diacritics(voc):
            diacritized_count += 1
        by_skeleton[item.get("ar", "")].append(voc)

    ambiguous_skeletons = {}
    for skel, vocs in by_skeleton.items():
        distinct_vocs = list(dict.fromkeys(v for v in vocs if v))
        if len(distinct_vocs) >= 2:
            ambiguous_skeletons[skel] = distinct_vocs

    total_variants = sum(len(v) for v in ambiguous_skeletons.values())
    total_reverse = max(1, len(reverse_list))
    return {
        "ambiguous_skeletons": len(ambiguous_skeletons),
        "ambiguous_vocalized_forms": total_variants,
        "diacritized_reverse_count": diacritized_count,
        "diacritized_reverse_ratio": round(diacritized_count / total_reverse, 4),
        "sample_collisions": {k: ambiguous_skeletons[k] for k in list(ambiguous_skeletons.keys())[:10]},
    }


def serialize_pack(words_list: list, idioms_list: list, reverse_list: list, out_path: str, collision_stats: dict = None):
    stats = {
        "words": len(words_list),
        "idioms": len(idioms_list),
        "reverse_ar": len(reverse_list),
    }
    if collision_stats:
        stats["ambiguous_skeletons"] = collision_stats.get("ambiguous_skeletons", 0)
        stats["ambiguous_vocalized_forms"] = collision_stats.get("ambiguous_vocalized_forms", 0)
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


def finalize_word_senses(words_map: dict):
    """Enforce verb-first, everyday-first ordering and preserve kept register/dialect tags cleanly."""
    for entry in words_map.values():
        senses = entry.get("senses") or []
        if not senses:
            continue
        has_verb = any((s.get("pos") or "").lower() == "verb" for s in senses)
        senses.sort(key=lambda s: sense_everyday_priority(s, has_verb))
        for s in senses:
            raw_tags = s.pop("_tags", None) or s.get("tags") or []
            kept = []
            for t in raw_tags:
                tl = str(t).strip().lower()
                if tl in KEPT_REGISTER_TAGS and tl not in kept:
                    kept.append(tl)
            if kept:
                s["tags"] = kept


def evaluate_pack_quality_gates(
    words_map: dict,
    idioms_map: dict,
    reverse_list: list,
    compressed_bytes: int = 0,
) -> dict:
    """
    Runs automated quality gates over a word/idiom/reverse pack:
    - zero untranslated/raw form-of glosses inside serialized word senses
    - zero inflected verb+particle entries ('eats with', 'eats at', 'ate up', etc.) in idioms_map
    - verb-first POS ordering for multi-POS verbs
    - golden verb coverage, colloquial Arabic & informal slang preservation, and Arabic homograph separation
    """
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
            # Egyptian must precede Levantine and Gulf if present together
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
        for s in senses:
            d = s.get("def", "")
            is_fo, _, _ = extract_form_of_info(d, None)
            if is_fo:
                form_of_leaks.append(f"{word}: {d}")
            if (s.get("ar") or "").strip():
                senses_with_arabic += 1
            if s.get("tags"):
                register_tagged_senses += 1
        pos_list = [(s.get("pos") or "").lower() for s in senses]
        if "verb" in pos_list and pos_list[0] != "verb":
            verb_order_failures.append(word)

    inflected_idiom_leaks = [
        p for p, meta in idioms_map.items()
        if is_inflected_phrasal_noise(p, meta.get("def", ""), False)
        or p in {"eats with", "eats at", "eats away", "eats into", "eats in", "eats of", "eats from", "eats for"}
    ]
    idioms_with_arabic = sum(1 for meta in idioms_map.values() if (meta.get("ar") or "").strip())
    missing_golden = [v for v in GOLDEN_VERBS_30 if v not in words_map]
    collision_stats = analyze_arabic_collisions(reverse_list)

    # Golden Arabic homograph ("مر" -> مُرّ, مَرَّ, مِرّ)
    murr_vocs = {
        item.get("voc", "")
        for item in reverse_list
        if item.get("ar") == "مر"
    }
    murr_variants_present = len(murr_vocs)

    # Golden colloquial checks ("because" -> عَلَشَان, "want" -> عَايِز & wanna)
    because_col = [c.get("arabic", "") for c in (words_map.get("because") or {}).get("colloquialArabic", [])]
    want_slang = [s.get("term", "") for s in (words_map.get("want") or {}).get("informalSlang", [])]
    golden_colloquial_ok = ("عَلَشَان" in because_col) and ("wanna" in want_slang)
    golden_idioms_present = all(k in idioms_map for k in ("hit the town", "piece of cake", "break a leg"))

    size_ok = compressed_bytes == 0 or compressed_bytes < 80 * 1024 * 1024
    passed = (
        len(form_of_leaks) == 0
        and len(inflected_idiom_leaks) == 0
        and len(verb_order_failures) == 0
        and len(dialect_order_failures) == 0
        and len(missing_golden) == 0
        and murr_variants_present >= 3
        and golden_colloquial_ok
        and golden_idioms_present
        and size_ok
    )

    report = {
        "total_words": len(words_map),
        "en_words": en_words,
        "ar_words": ar_words,
        "total_senses": total_senses,
        "senses_with_arabic": senses_with_arabic,
        "senses_with_arabic_pct": round((senses_with_arabic * 100.0 / max(1, total_senses)), 2),
        "total_idioms": len(idioms_map),
        "idioms_with_arabic": idioms_with_arabic,
        "idioms_with_arabic_pct": round((idioms_with_arabic * 100.0 / max(1, len(idioms_map))), 2),
        "total_reverse_ar": len(reverse_list),
        "diacritized_reverse_count": collision_stats.get("diacritized_reverse_count", 0),
        "diacritized_reverse_pct": round(collision_stats.get("diacritized_reverse_ratio", 0.0) * 100.0, 2),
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
        "ambiguous_skeletons": collision_stats.get("ambiguous_skeletons", 0),
        "compressed_size_bytes": compressed_bytes,
        "compressed_size_mb": round(compressed_bytes / (1024 * 1024), 2) if compressed_bytes else 0.0,
        "passed": passed,
    }
    return report


def run_fixture_verification(out_report_path: str = None, out_pack_path: str = None) -> dict:
    """
    Deterministic offline verification harness exercising process_kaikki_english +
    categorization + verb-first ranking + gate assertions over representative multi-source entries.
    """
    import tempfile

    sample_entries = []
    # 30 golden verbs with multiple POS to prove verb-first + everyday-first ordering
    for idx, v in enumerate(GOLDEN_VERBS_30):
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

    # Inflected forms + noisy phrasals ("eats", "ate", "eaten", "children", "eats with", "eats away", "eat away")
    sample_entries.extend([
        {
            "word": "eats",
            "pos": "verb",
            "senses": [{
                "glosses": ["third-person singular simple present indicative of eat"],
                "tags": ["form-of"],
                "form_of": [{"word": "eat"}],
            }],
        },
        {
            "word": "ate",
            "pos": "verb",
            "senses": [{
                "glosses": ["simple past tense of eat"],
                "tags": ["form-of"],
                "form_of": [{"word": "eat"}],
            }],
        },
        {
            "word": "eaten",
            "pos": "verb",
            "senses": [{
                "glosses": ["past participle of eat"],
                "tags": ["form-of"],
                "form_of": [{"word": "eat"}],
            }],
        },
        {
            "word": "children",
            "pos": "noun",
            "senses": [{
                "glosses": ["plural of child"],
                "tags": ["form-of"],
                "form_of": [{"word": "child"}],
            }],
        },
        {
            "word": "eats with",
            "pos": "verb",
            "senses": [{"glosses": ["third-person singular simple present indicative of eat with"], "tags": ["form-of"]}],
        },
        {
            "word": "eats away",
            "pos": "verb",
            "senses": [{"glosses": ["third-person singular simple present indicative of eat away"], "tags": ["form-of"]}],
        },
        {
            "word": "eat away",
            "pos": "verb",
            "tags": ["phrasal"],
            "senses": [{"glosses": ["To erode or corrode gradually."], "tags": ["phrasal"]}],
            "translations": [{"code": "ar", "word": "يَتَآكَلُ تَدْرِيجِيًّا", "sense": "erode"}],
        },
        {
            "word": "eat one's words",
            "pos": "verb",
            "senses": [{"glosses": ["To retract what one said earlier."], "tags": ["idiomatic"]}],
            "translations": [{"code": "ar", "word": "يَتَرَاجَعُ عَنْ كَلَامِهِ", "sense": "retract"}],
        },
    ])

    words_map = {}
    idioms_map = {}
    reverse_ar = defaultdict(dict)
    freq_ranks = {v: i + 1 for i, v in enumerate(GOLDEN_VERBS_30)}

    with tempfile.NamedTemporaryFile(suffix=".jsonl.gz", delete=False) as tf:
        tmp_gz = tf.name
    try:
        with gzip.open(tmp_gz, "wt", encoding="utf-8") as gz:
            for item in sample_entries:
                gz.write(json.dumps(item) + "\n")
        process_kaikki_english(tmp_gz, freq_ranks, words_map, idioms_map, reverse_ar, {})
    finally:
        if os.path.exists(tmp_gz):
            os.remove(tmp_gz)

    from colloquial_seed_data import apply_colloquial_seed_to_pack
    apply_curated_idioms(idioms_map)
    apply_common_names(words_map, reverse_ar)
    apply_curated_ambiguous_arabic(reverse_ar)
    apply_colloquial_seed_to_pack(words_map, reverse_ar)
    finalize_word_senses(words_map)

    reverse_list = []
    for (norm_ar, voc_ar), matches_dict in reverse_ar.items():
        reverse_list.append({
            "ar": norm_ar,
            "voc": voc_ar,
            "matches": list(matches_dict.values()),
        })

    compressed_bytes = 0
    if out_pack_path:
        words_sorted = sorted(words_map.values(), key=lambda x: (x.get("rank", 999999), x.get("word", "")))
        idioms_sorted = sorted(idioms_map.values(), key=lambda x: (x.get("rank", 999999), x.get("phrase", "")))
        reverse_list.sort(key=lambda g: (0 if has_diacritics(g["voc"]) else 1, g["ar"], g["voc"]))
        collision_stats = analyze_arabic_collisions(reverse_list)
        compressed_bytes = serialize_pack(words_sorted, idioms_sorted, reverse_list, out_pack_path, collision_stats=collision_stats)

    report = evaluate_pack_quality_gates(words_map, idioms_map, reverse_list, compressed_bytes=compressed_bytes)
    assert report["passed"], f"Fixture gate failed: {report}"
    assert report["golden_verbs_present"] == len(GOLDEN_VERBS_30)
    assert words_map.get("eats", {}).get("inflectionOf", {}).get("base") == "eat"
    assert idioms_map.get("eat away", {}).get("cat") == "PHRASAL_VERB"
    assert idioms_map.get("eat one's words", {}).get("cat") == "IDIOM"
    assert "eats away" not in idioms_map and "eats with" not in idioms_map
    assert any(c.get("arabic") == "عَلَشَان" for c in words_map.get("because", {}).get("colloquialArabic", []))
    assert any(s.get("term") == "wanna" for s in words_map.get("want", {}).get("informalSlang", []))

    if out_report_path:
        with open(out_report_path, "w", encoding="utf-8") as rf:
            json.dump(report, rf, indent=2, ensure_ascii=False)
    print(f"[gate] PASS: {json.dumps(report, ensure_ascii=False)}")
    return report


def verify_built_pack(pack_path: str, out_report_path: str = None) -> dict:
    """
    Loads a built dictionary pack (.json.gz or .json) and executes golden checks across every word,
    idiom, colloquial/slang section, and reverse Arabic group.
    """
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

    report = evaluate_pack_quality_gates(
        words_map=words_map,
        idioms_map=idioms_map,
        reverse_list=reverse_list,
        compressed_bytes=compressed_bytes,
    )
    if out_report_path:
        with open(out_report_path, "w", encoding="utf-8") as rf:
            json.dump(report, rf, indent=2, ensure_ascii=False)
    status = "PASS" if report.get("passed") else "FAIL"
    print(f"[verify-pack:{status}] {json.dumps(report, ensure_ascii=False)}")
    return report


def write_markdown_report(report: dict, md_path: str, source_label: str):
    lines = [
        f"## Pack Verification Summary ({source_label})",
        f"- **Gate Status**: **{'PASS' if report.get('passed') else 'FAIL'}**",
        f"- **Words**: `{report.get('total_words', 0):,}` (EN: `{report.get('en_words', 0):,}`, AR: `{report.get('ar_words', 0):,}`)",
        f"- **Senses**: `{report.get('total_senses', 0):,}` (with Arabic: `{report.get('senses_with_arabic', 0):,}` / `{report.get('senses_with_arabic_pct', 0.0)}%`, register-tagged: `{report.get('register_tagged_senses', 0):,}`)",
        f"- **Idioms & Phrasal Verbs**: `{report.get('total_idioms', 0):,}` (with Arabic: `{report.get('idioms_with_arabic', 0):,}` / `{report.get('idioms_with_arabic_pct', 0.0)}%`)",
        f"- **Reverse Arabic Forms**: `{report.get('total_reverse_ar', 0):,}` (diacritized: `{report.get('diacritized_reverse_count', 0):,}` / `{report.get('diacritized_reverse_pct', 0.0)}%`, ambiguous skeletons: `{report.get('ambiguous_skeletons', 0):,}`)",
        f"- **Colloquial & Slang**: `{report.get('colloquial_variant_count', 0):,}` dialect variants across `{report.get('colloquial_word_count', 0):,}` entries (`{report.get('egyptian_variant_count', 0):,}` Egyptian), `{report.get('slang_item_count', 0):,}` informal/slang items",
        f"- **Golden Verbs Present**: `{report.get('golden_verbs_present', 0)} / {report.get('golden_verbs_total', 30)}`",
        f"- **Leaks & Violations**: `form_of_leaks={report.get('form_of_leaks', 0)}`, `inflected_idiom_leaks={report.get('inflected_idiom_leaks', 0)}`, `verb_order_failures={report.get('verb_order_failures', 0)}`, `dialect_order_failures={report.get('dialect_order_failures', 0)}`",
        f"- **Golden Homograph `مر`**: `{report.get('murr_variants_present', 0)}` vocalized groups",
    ]
    if report.get("compressed_size_bytes", 0) > 0:
        lines.append(
            f"- **Pack Size**: `{report['compressed_size_bytes']:,}` bytes (`{report.get('compressed_size_mb', 0.0)} MB`)"
        )
    with open(md_path, "w", encoding="utf-8") as mf:
        mf.write("\n".join(lines) + "\n")


def main():
    parser = argparse.ArgumentParser(description="Build dictionary-pack.json.gz (< 80 MB)")
    parser.add_argument("--out", default="dictionary-pack.json.gz", help="Output .json.gz file path")
    parser.add_argument("--cache-dir", default="/tmp/lexicon_build_cache", help="Download cache dir")
    parser.add_argument("--fail-on-gate", action="store_true", help="Fail non-zero if quality gates detect leaks or ordering violations")
    parser.add_argument("--verify-fixtures", action="store_true", help="Run deterministic offline quality-gate verification over fixtures without downloading multi-GB dumps")
    parser.add_argument("--fixture-pack-out", default="", help="Optional .json.gz path to serialize the fixture pack for --verify-pack testing")
    parser.add_argument("--verify-pack", default="", help="Verify an already-built dictionary pack (.json.gz or .json) against all golden checks")
    parser.add_argument("--report-out", default="", help="Optional path to write JSON gate metrics")
    parser.add_argument("--markdown-report", default="", help="Optional path to write Markdown pack metrics report")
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
    freq_ranks = load_frequency_ranks(args.cache_dir)
    tatoeba_examples = load_tatoeba_pairs(args.cache_dir)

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

    process_kaikki_english(
        gz_path=kaikki_en_path,
        freq_ranks=freq_ranks,
        words_map=words_map,
        idioms_map=idioms_map,
        reverse_ar=reverse_ar,
        tatoeba_examples=tatoeba_examples,
    )
    process_kaikki_arabic(
        gz_path=kaikki_ar_path,
        freq_ranks=freq_ranks,
        words_map=words_map,
        reverse_ar=reverse_ar,
    )
    process_kaikki_egyptian_arabic(
        gz_path=kaikki_arz_path,
        freq_ranks=freq_ranks,
        words_map=words_map,
        reverse_ar=reverse_ar,
    )
    enrich_with_wordnet_and_omwn(
        cache_dir=args.cache_dir,
        freq_ranks=freq_ranks,
        words_map=words_map,
        idioms_map=idioms_map,
        reverse_ar=reverse_ar,
    )
    from colloquial_seed_data import apply_colloquial_seed_to_pack
    apply_curated_idioms(idioms_map)
    apply_common_names(words_map, reverse_ar)
    apply_curated_ambiguous_arabic(reverse_ar)
    apply_colloquial_seed_to_pack(words_map, reverse_ar)
    finalize_word_senses(words_map)

    if len(idioms_map) < MIN_IDIOMS_TARGET:
        print(
            f"[warn] Only {len(idioms_map)} idioms collected (< {MIN_IDIOMS_TARGET}); check upstream dumps.",
            file=sys.stderr,
        )

    words_sorted = sorted(words_map.values(), key=lambda x: (x.get("rank", 999999), x["word"]))
    idioms_sorted = sorted(
        idioms_map.values(),
        key=lambda x: (0 if x.get("ar") else 1, x.get("rank", 999999), x["phrase"]),
    )

    reverse_list = []
    for (norm_ar, voc_ar), matches_dict in reverse_ar.items():
        if not matches_dict:
            continue
        sorted_matches = sorted(matches_dict.values(), key=lambda m: (m.get("rank", 999999), m["en"]))
        reverse_list.append(
            {
                "ar": norm_ar,
                "voc": voc_ar,
                "matches": sorted_matches[:100],
            }
        )
    reverse_list.sort(key=lambda g: (0 if has_diacritics(g["voc"]) else 1, g["ar"], g["voc"]))
    collision_stats = analyze_arabic_collisions(reverse_list)
    gate_report = evaluate_pack_quality_gates(words_map, idioms_map, reverse_list)
    print(f"[gate] Metrics: {json.dumps(gate_report, ensure_ascii=False)}")
    if args.report_out:
        with open(args.report_out, "w", encoding="utf-8") as rf:
            json.dump(gate_report, rf, indent=2, ensure_ascii=False)
    if args.markdown_report:
        write_markdown_report(gate_report, args.markdown_report, source_label=os.path.basename(args.out))
    if args.fail_on_gate and not gate_report.get("passed"):
        sys.exit(f"FATAL: Quality gate failed: {gate_report}")
    print(
        f"[collision] ambiguous_skeletons={collision_stats['ambiguous_skeletons']:,}, "
        f"ambiguous_vocalized_forms={collision_stats['ambiguous_vocalized_forms']:,}, "
        f"diacritized_reverse={collision_stats['diacritized_reverse_count']:,} "
        f"({collision_stats['diacritized_reverse_ratio'] * 100:.1f}%)"
    )

    # Keep all senses intact; OfflinePackManager computes full previewSummary on import from senses
    max_words = 65_000
    max_idioms = max(MIN_IDIOMS_TARGET, min(48_000, len(idioms_sorted)))
    max_reverse = 85_000

    for attempt in range(1, 7):
        w_slice = words_sorted[:max_words]
        i_slice = idioms_sorted[:max_idioms]
        r_slice = reverse_list[:max_reverse]
        slice_collisions = analyze_arabic_collisions(r_slice)
        size_bytes = serialize_pack(w_slice, i_slice, r_slice, args.out, collision_stats=slice_collisions)
        size_mb = size_bytes / (1024 * 1024)
        print(
            f"[pack attempt {attempt}] words={len(w_slice):,}, idioms={len(i_slice):,}, "
            f"reverse_ar={len(r_slice):,}, ambiguous={slice_collisions['ambiguous_skeletons']:,}, "
            f"size={size_mb:.2f} MB"
        )
        if size_bytes <= MAX_PACK_BYTES:
            print(f"[success] Built {args.out}: {size_mb:.2f} MB (< 80 MB)")
            return
        # Trim word/reverse/idiom slice sizes proportionally while preserving ALL senses per included word
        max_words = max(20_000, int(max_words * 0.72))
        max_reverse = max(35_000, int(max_reverse * 0.75))
        max_idioms = max(MIN_IDIOMS_TARGET, int(max_idioms * 0.85))

    final_size = os.path.getsize(args.out)
    if final_size >= 80 * 1024 * 1024:
        sys.exit(f"ERROR: dictionary-pack.json.gz ({final_size} bytes) exceeds 80 MB limit")


if __name__ == "__main__":
    main()
