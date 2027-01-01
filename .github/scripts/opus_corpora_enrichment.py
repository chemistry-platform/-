"""
Open-licensed OPUS parallel corpora enrichment & alignment helpers for
Almakhzanji Dictionary Pack Builder.

Sources & verified licenses (zero commercial scraping):
- Tatoeba (https://tatoeba.org/) — CC BY 2.0 FR
- Global Voices (https://opus.nlpl.eu/GlobalVoices.php) — CC BY 3.0 (media)
- EMEA / European Medicines Agency (https://opus.nlpl.eu/EMEA.php) — EU Public Sector Reuse / CC BY 4.0-compatible (medical)
- UNPC / UN Parallel Corpus (https://opus.nlpl.eu/UNPC.php) — United Nations Official Records / Public Reuse (political; legal when legal terms match)
- WikiMatrix (https://opus.nlpl.eu/WikiMatrix.php) — CC BY-SA 3.0 (general)
- OpenSubtitles (https://opus.nlpl.eu/OpenSubtitles.php) — ODC-BY 1.0, attribution to OpenSubtitles.org (general)

All filtering, deduplication, domain tagging, and target-word highlight
alignment are strictly deterministic and conservative: we never invent
meanings, domains, or unverified word alignments.
"""

from collections import defaultdict
import gzip
import io
import json
import os
import re
import time
import urllib.request
import zipfile

CANONICAL_DOMAINS = ("general", "medical", "legal", "political", "media", "psychology")

OPUS_CORPORA_META = [
    {
        "id": "globalvoices",
        "label": "Global Voices",
        "url": "https://object.pouta.csc.fi/OPUS-GlobalVoices/v2018q4/moses/ar-en.txt.zip",
        "license": "CC BY 3.0",
        "default_domain": "media",
        "priority": 2,
        "max_pairs": 18_000,
    },
    {
        "id": "emea",
        "label": "OPUS EMEA",
        "url": "https://object.pouta.csc.fi/OPUS-EMEA/v3/moses/ar-en.txt.zip",
        "license": "EU Public Sector Reuse / CC BY 4.0-compatible",
        "default_domain": "medical",
        "priority": 3,
        "max_pairs": 18_000,
    },
    {
        "id": "unpc",
        "label": "OPUS UN",
        "url": "https://object.pouta.csc.fi/OPUS-UNPC/v1.0/moses/ar-en.txt.zip",
        "license": "United Nations Official Records (Public Reuse)",
        "default_domain": "political",
        "priority": 4,
        "max_pairs": 25_000,
    },
    {
        "id": "wikimatrix",
        "label": "WikiMatrix",
        "url": "https://object.pouta.csc.fi/OPUS-WikiMatrix/v1/moses/ar-en.txt.zip",
        "license": "CC BY-SA 3.0",
        "default_domain": "",
        "priority": 5,
        "max_pairs": 25_000,
    },
    {
        "id": "opensubtitles",
        "label": "OpenSubtitles",
        "url": "https://object.pouta.csc.fi/OPUS-OpenSubtitles/v2018/moses/ar-en.txt.zip",
        "license": "ODC-BY 1.0 (OpenSubtitles.org)",
        "default_domain": "",
        "priority": 6,
        "max_pairs": 15_000,
    },
]

SOURCE_PRIORITY = {
    "Tatoeba": 1,
    "Wiktionary": 1,
    "Global Voices": 2,
    "OPUS EMEA": 3,
    "OPUS UN": 4,
    "WikiMatrix": 5,
    "OpenSubtitles": 6,
}

DOMAIN_TAG_TO_CANONICAL = {
    "medical": "medical",
    "medicine": "medical",
    "anatomy": "medical",
    "pharmacology": "medical",
    "pathology": "medical",
    "surgery": "medical",
    "clinical": "medical",
    "physiology": "medical",
    "cardiology": "medical",
    "neurology": "medical",
    "health": "medical",
    "medical term": "medical",
    "legal": "legal",
    "law": "legal",
    "jurisprudence": "legal",
    "court": "legal",
    "constitutional": "legal",
    "contract": "legal",
    "politics": "political",
    "political": "political",
    "diplomacy": "political",
    "government": "political",
    "parliament": "political",
    "election": "political",
    "military": "political",
    "media": "media",
    "journalism": "media",
    "press": "media",
    "broadcasting": "media",
    "news": "media",
    "television": "media",
    "psychology": "psychology",
    "psychiatry": "psychology",
    "cognitive": "psychology",
    "mental health": "psychology",
    "behavioral": "psychology",
    "general": "general",
    "common": "general",
}

_AR_DIACRITICS_RE = re.compile(r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
_AR_CHAR_RE = re.compile(r"[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]")
_EASTERN_DIGITS = str.maketrans("٠١٢٣٤٥٦٧٨٩", "0123456789")
_SUBTITLE_NOISE_RE = re.compile(
    r"(?:♪|♫|<\/?i>|<\/?b>|<\/?u>|https?://|www\.|opensubtitles|\[music\]|\[applause\]|\(applause\)|\(laughter\)|(?:subtitles?|sync(?:ed|hronized)?|translated|caption(?:s|ed)?)\s+by)",
    re.IGNORECASE,
)
_UN_LEGAL_SIGNAL_RE = re.compile(
    r"\b(?:treaty|convention|jurisdiction|statute|tribunal|court|plaintiff|defendant|arbitration|legislation|protocol|charter|article\s+\d+|liability|prosecution)\b",
    re.IGNORECASE,
)
_EN_TOKEN_RE = re.compile(r"[A-Za-z]+(?:'[A-Za-z]+)?")
_AR_WORD_SPAN_RE = re.compile(r"[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]+")

VALIDATION_20_COMMON_WORDS = (
    "crucial", "run", "spring", "make", "take",
    "give", "go", "time", "water", "health",
    "law", "policy", "news", "mind", "light",
    "book", "house", "write", "work", "important",
)


def normalize_arabic_plain(text: str) -> str:
    if not text:
        return ""
    s = _AR_DIACRITICS_RE.sub("", text)
    s = (
        s.replace("أ", "ا")
        .replace("إ", "ا")
        .replace("آ", "ا")
        .replace("ٱ", "ا")
        .replace("ى", "ي")
        .replace("ة", "ه")
        .replace("ؤ", "و")
        .replace("ئ", "ي")
    )
    return re.sub(r"\s+", " ", s).strip()


def _has_arabic(text: str) -> bool:
    return bool(_AR_CHAR_RE.search(text or ""))


def _extract_digits(text: str) -> set:
    normalized = (text or "").translate(_EASTERN_DIGITS)
    return set(re.findall(r"\d+", normalized))


def canonical_domain_from_tag(tag: str) -> str:
    low = (tag or "").strip().lower().lstrip("#")
    if low in DOMAIN_TAG_TO_CANONICAL:
        return DOMAIN_TAG_TO_CANONICAL[low]
    return ""


def infer_domains_for_sense(tags: list) -> list:
    out = []
    for tg in (tags or []):
        dom = canonical_domain_from_tag(str(tg))
        if dom and dom not in out:
            out.append(dom)
    return out


def is_clean_parallel_pair(
    en: str,
    ar: str,
    has_ellipsis_fn=None,
    has_embedded_latin_fn=None,
) -> bool:
    """
    Strict deterministic misalignment filter for Tatoeba and OPUS pairs.
    """
    en_s = (en or "").strip()
    ar_s = (ar or "").strip()
    if not en_s or not ar_s:
        return False
    if len(en_s) < 6 or len(en_s) > 220 or len(ar_s) < 4 or len(ar_s) > 260:
        return False
    if not _has_arabic(ar_s) or _has_arabic(en_s):
        return False
    if _SUBTITLE_NOISE_RE.search(en_s) or _SUBTITLE_NOISE_RE.search(ar_s):
        return False
    # Reject mismatched dialogue dashes
    if en_s.startswith("- ") != ar_s.startswith("- "):
        return False
    # Length ratio guard
    ratio = len(ar_s) / max(1, len(en_s))
    if ratio < 0.35 or ratio > 2.6:
        return False
    # Require Arabic letters to dominate target side
    ar_letters = len(_AR_CHAR_RE.findall(ar_s))
    en_letters_in_ar = len(re.findall(r"[A-Za-z]", ar_s))
    if ar_letters < 3 or en_letters_in_ar > max(3, int(ar_letters * 0.2)):
        return False
    # Digits must agree if either side contains numbers (year/count alignment)
    en_digits = _extract_digits(en_s)
    ar_digits = _extract_digits(ar_s)
    if en_digits and ar_digits and en_digits != ar_digits:
        return False
    if bool(en_digits) != bool(ar_digits) and (len(en_digits) >= 2 or len(ar_digits) >= 2):
        return False
    if has_ellipsis_fn is not None:
        if has_ellipsis_fn(en_s) or has_ellipsis_fn(ar_s):
            return False
    if has_embedded_latin_fn is not None:
        if has_embedded_latin_fn(ar_s):
            return False
    return True


def is_clean_short_expression_pair(
    en: str,
    ar: str,
    has_ellipsis_fn=None,
    has_embedded_latin_fn=None,
) -> bool:
    """
    Accepts clean 2–5 word phrases (for the 2-column expressions table).
    """
    en_s = (en or "").strip().rstrip(".,;:!?")
    ar_s = (ar or "").strip().rstrip(".,؛:!?")
    if not en_s or not ar_s:
        return False
    en_tokens = _EN_TOKEN_RE.findall(en_s)
    if not (2 <= len(en_tokens) <= 5):
        return False
    if len(en_s) > 48 or len(ar_s) > 64:
        return False
    if not _has_arabic(ar_s) or _has_arabic(en_s):
        return False
    if _SUBTITLE_NOISE_RE.search(en_s) or _SUBTITLE_NOISE_RE.search(ar_s):
        return False
    if re.search(r"[0-9]", en_s):
        return False
    if has_ellipsis_fn is not None and (has_ellipsis_fn(en_s) or has_ellipsis_fn(ar_s)):
        return False
    if has_embedded_latin_fn is not None and has_embedded_latin_fn(ar_s):
        return False
    return True


def find_reliable_target_highlight(ar_text: str, known_ar_glosses: list) -> str:
    """
    Highlights the Arabic equivalent in `ar_text` ONLY when a verified Arabic
    gloss of the headword matches a whole token (normalized, stripping leading 'ال')
    reliably. Minimum stem length is 3 Arabic letters to avoid false positives.
    Never guesses.
    """
    if not ar_text or not known_ar_glosses:
        return ""
    norm_candidates = set()
    for g in known_ar_glosses:
        for part in re.split(r"[;؛,/]+", str(g or "")):
            n = normalize_arabic_plain(part)
            if n.startswith("ال") and len(n) >= 5:
                n_bare = n[2:]
            else:
                n_bare = n
            if " " not in n_bare and len(n_bare) >= 3:
                norm_candidates.add(n_bare)
    if not norm_candidates:
        return ""
    matches = []
    for m in _AR_WORD_SPAN_RE.finditer(ar_text):
        tok_raw = m.group(0)
        tok_norm = normalize_arabic_plain(tok_raw)
        if not tok_norm:
            continue
        bare = tok_norm[2:] if tok_norm.startswith("ال") and len(tok_norm) >= 5 else tok_norm
        # Also allow common single-letter clitic prefix (و/ف/ب/ك/ل) only on exact match
        stripped_clitic = bare[1:] if len(bare) >= 4 and bare[0] in ("و", "ف", "ب", "ك", "ل") else bare
        if bare in norm_candidates or stripped_clitic in norm_candidates:
            matches.append(tok_raw)
    if len(matches) == 1:
        return matches[0]
    # If repeated exact same token matches, still reliable
    if matches and len({normalize_arabic_plain(x) for x in matches}) == 1:
        return matches[0]
    return ""


def _resolve_opus_domain(corpus_meta: dict, en_text: str) -> str:
    cid = corpus_meta["id"]
    if cid == "unpc":
        return "legal" if _UN_LEGAL_SIGNAL_RE.search(en_text) else "political"
    return corpus_meta.get("default_domain", "")


def _download_to_temp(url: str, dest_path: str, timeout_s: int = 45) -> bool:
    try:
        req = urllib.request.Request(
            url,
            headers={"User-Agent": "AlMakhzanjiDictionaryBuilder/1.0 (open-corpus)"},
        )
        with urllib.request.urlopen(req, timeout=timeout_s) as resp, open(dest_path, "wb") as out:
            while True:
                chunk = resp.read(65536)
                if not chunk:
                    break
                out.write(chunk)
        return os.path.exists(dest_path) and os.path.getsize(dest_path) > 0
    except Exception as exc:
        print(f"[opus] Skip {url}: {exc}")
        try:
            if os.path.exists(dest_path):
                os.remove(dest_path)
        except OSError:
            pass
        return False


def load_and_cache_opus_pairs(
    cache_dir: str,
    target_words: set = None,
    wall_budget_seconds: float = 180.0,
    has_ellipsis_fn=None,
    has_embedded_latin_fn=None,
    enabled_corpora: list = None,
) -> tuple:
    """
    Loads filtered EN-AR pairs from open-licensed OPUS corpora (Global Voices,
    EMEA, UNPC, WikiMatrix, OpenSubtitles), caching filtered rows into
    `opus_filtered_v1.jsonl.gz` for fast persistent CI reuse and immediately
    deleting raw zip archives to stay within GitHub Actions disk limits.

    Returns (opus_word_examples: dict[str, list[dict]], corpus_stats: dict[str, int]).
    """
    os.makedirs(cache_dir, exist_ok=True)
    filtered_cache = os.path.join(cache_dir, "opus_filtered_v1.jsonl.gz")
    word_examples = defaultdict(list)
    corpus_stats = {}

    if os.path.exists(filtered_cache) and os.path.getsize(filtered_cache) > 64:
        try:
            with gzip.open(filtered_cache, "rt", encoding="utf-8", errors="ignore") as gz:
                for line in gz:
                    row = json.loads(line)
                    en_s = row.get("en", "")
                    ar_s = row.get("ar", "")
                    src = row.get("src", "")
                    dom = row.get("domain", "")
                    if not en_s or not ar_s:
                        continue
                    corpus_stats[src] = corpus_stats.get(src, 0) + 1
                    toks = {t.lower() for t in _EN_TOKEN_RE.findall(en_s) if len(t) >= 2}
                    for tok in toks:
                        if target_words is not None and tok not in target_words:
                            continue
                        if len(word_examples[tok]) < 15:
                            word_examples[tok].append({
                                "en": en_s,
                                "ar": ar_s,
                                "src": src,
                                "domain": dom,
                                "mt": False,
                            })
            print(f"[opus] Loaded cached filtered OPUS corpus: {sum(corpus_stats.values()):,} pairs ({corpus_stats})")
            return word_examples, corpus_stats
        except Exception as exc:
            print(f"[opus] Ignoring unreadable cache ({exc}); rebuilding filtered cache.")
            word_examples.clear()
            corpus_stats.clear()

    start = time.monotonic()
    allowed = set(enabled_corpora) if enabled_corpora else None
    seen_en_norm = set()
    kept_rows = []

    for meta in OPUS_CORPORA_META:
        if allowed is not None and meta["id"] not in allowed:
            continue
        if time.monotonic() - start > wall_budget_seconds:
            print(f"[opus] Wall budget reached ({wall_budget_seconds:.0f}s); stopping before {meta['label']}")
            break
        zip_path = os.path.join(cache_dir, f"_tmp_opus_{meta['id']}.zip")
        if not _download_to_temp(meta["url"], zip_path):
            continue
        kept_here = 0
        try:
            with zipfile.ZipFile(zip_path, "r") as zf:
                names = zf.namelist()
                en_name = next((n for n in names if n.endswith(".en")), None)
                ar_name = next((n for n in names if n.endswith(".ar")), None)
                if not en_name or not ar_name:
                    continue
                with zf.open(en_name, "r") as f_en, zf.open(ar_name, "r") as f_ar:
                    en_stream = io.TextIOWrapper(f_en, encoding="utf-8", errors="ignore")
                    ar_stream = io.TextIOWrapper(f_ar, encoding="utf-8", errors="ignore")
                    for en_line, ar_line in zip(en_stream, ar_stream):
                        if kept_here >= meta["max_pairs"]:
                            break
                        if time.monotonic() - start > wall_budget_seconds:
                            break
                        en_s = re.sub(r"\s+", " ", en_line).strip()
                        ar_s = re.sub(r"\s+", " ", ar_line).strip()
                        if not is_clean_parallel_pair(
                            en_s, ar_s,
                            has_ellipsis_fn=has_ellipsis_fn,
                            has_embedded_latin_fn=has_embedded_latin_fn,
                        ):
                            continue
                        norm_key = re.sub(r"[^a-z0-9]+", " ", en_s.lower()).strip()
                        if not norm_key or norm_key in seen_en_norm:
                            continue
                        seen_en_norm.add(norm_key)
                        dom = _resolve_opus_domain(meta, en_s)
                        row = {
                            "en": en_s,
                            "ar": ar_s,
                            "src": meta["label"],
                            "domain": dom,
                            "mt": False,
                        }
                        kept_rows.append(row)
                        kept_here += 1
                        toks = {t.lower() for t in _EN_TOKEN_RE.findall(en_s) if len(t) >= 2}
                        for tok in toks:
                            if target_words is not None and tok not in target_words:
                                continue
                            if len(word_examples[tok]) < 15:
                                word_examples[tok].append(row)
            corpus_stats[meta["label"]] = kept_here
            print(f"[opus] {meta['label']} ({meta['license']}): kept {kept_here:,} clean deduplicated pairs")
        except Exception as exc:
            print(f"[opus] Failed reading {meta['label']}: {exc}")
        finally:
            try:
                if os.path.exists(zip_path):
                    os.remove(zip_path)
            except OSError:
                pass

    if kept_rows:
        tmp_out = filtered_cache + ".tmp"
        with gzip.open(tmp_out, "wt", encoding="utf-8", compresslevel=6) as gz:
            for row in kept_rows:
                gz.write(json.dumps(row, ensure_ascii=False, separators=(",", ":")) + "\n")
        os.replace(tmp_out, filtered_cache)
        print(f"[opus] Cached {len(kept_rows):,} filtered OPUS pairs -> {filtered_cache}")

    return word_examples, corpus_stats


def _collect_verified_ar_glosses(entry: dict) -> list:
    glosses = []
    for s in (entry.get("senses") or []):
        ar_val = (s.get("ar") or "").strip()
        if ar_val and not s.get("arIsMachine", False):
            glosses.append(ar_val)
    return glosses


def attach_rich_corpus_data(
    words_map: dict,
    tatoeba_examples: dict = None,
    opus_word_examples: dict = None,
    has_ellipsis_fn=None,
    has_embedded_latin_fn=None,
    max_examples_per_word: int = 20,
    max_expressions_per_word: int = 30,
) -> dict:
    """
    Merges and deduplicates Tatoeba + OPUS examples and short bilingual
    expressions onto English entries, computes conservative target highlights
    only when reliably aligned, and tags canonical domains ONLY from explicit
    sense tags or corpus provenance.
    """
    tatoeba_examples = tatoeba_examples or {}
    opus_word_examples = opus_word_examples or {}
    stats = {"entries_enriched": 0, "examples_added": 0, "expressions_added": 0}

    for _, entry in words_map.items():
        if (entry.get("lang") or "en") != "en":
            continue
        word_low = (entry.get("word") or "").strip().lower()
        if not word_low:
            continue
        verified_ar_glosses = _collect_verified_ar_glosses(entry)

        # Annotate explicit domain list per sense from real tags (never invent)
        for s in (entry.get("senses") or []):
            doms = infer_domains_for_sense(s.get("tags") or [])
            if doms:
                s["domains"] = doms

        # Gather candidate pairs with provenance
        seen_ex = set()
        merged_ex = []
        existing_rich = entry.get("examplesRich") or []
        for row in existing_rich:
            en_s = (row.get("en") or "").strip()
            ar_s = (row.get("ar") or "").strip()
            if not is_clean_parallel_pair(en_s, ar_s, has_ellipsis_fn, has_embedded_latin_fn):
                continue
            key = re.sub(r"[^a-z0-9]+", " ", en_s.lower()).strip()
            if key in seen_ex:
                continue
            seen_ex.add(key)
            item = dict(row)
            if not item.get("hlAr"):
                hl = find_reliable_target_highlight(ar_s, verified_ar_glosses)
                if hl:
                    item["hlAr"] = hl
            merged_ex.append(item)

        # From Tatoeba
        for tex, tar in (tatoeba_examples.get(word_low) or []):
            if not is_clean_parallel_pair(tex, tar, has_ellipsis_fn, has_embedded_latin_fn):
                continue
            key = re.sub(r"[^a-z0-9]+", " ", tex.lower()).strip()
            if key in seen_ex:
                continue
            seen_ex.add(key)
            row = {"en": tex.strip(), "ar": tar.strip(), "src": "Tatoeba", "domain": "", "mt": False}
            hl = find_reliable_target_highlight(tar, verified_ar_glosses)
            if hl:
                row["hlAr"] = hl
            merged_ex.append(row)

        # From OPUS
        for cand in (opus_word_examples.get(word_low) or []):
            en_s = (cand.get("en") or "").strip()
            ar_s = (cand.get("ar") or "").strip()
            if not is_clean_parallel_pair(en_s, ar_s, has_ellipsis_fn, has_embedded_latin_fn):
                continue
            key = re.sub(r"[^a-z0-9]+", " ", en_s.lower()).strip()
            if key in seen_ex:
                continue
            seen_ex.add(key)
            row = {
                "en": en_s,
                "ar": ar_s,
                "src": cand.get("src", "OPUS"),
                "domain": cand.get("domain", ""),
                "mt": bool(cand.get("mt", False)),
            }
            hl = find_reliable_target_highlight(ar_s, verified_ar_glosses)
            if hl:
                row["hlAr"] = hl
            merged_ex.append(row)

        # Also extract short expressions (2-5 words) from existing examples/expressions/OPUS/Tatoeba
        seen_expr = set()
        merged_expr = []
        for ex_row in (entry.get("expressions") or []):
            src_e = (ex_row.get("src") or "").strip()
            ar_e = (ex_row.get("ar") or "").strip()
            if not is_clean_short_expression_pair(src_e, ar_e, has_ellipsis_fn, has_embedded_latin_fn):
                continue
            ek = re.sub(r"\s+", " ", src_e.lower()).strip()
            if ek in seen_expr:
                continue
            seen_expr.add(ek)
            merged_expr.append(dict(ex_row))

        for pair in merged_ex:
            if len(merged_expr) >= max_expressions_per_word:
                break
            en_s = pair["en"]
            ar_s = pair["ar"]
            if is_clean_short_expression_pair(en_s, ar_s, has_ellipsis_fn, has_embedded_latin_fn):
                clean_en = en_s.rstrip(".,;:!?")
                ek = re.sub(r"\s+", " ", clean_en.lower()).strip()
                if ek not in seen_expr:
                    seen_expr.add(ek)
                    merged_expr.append({
                        "src": clean_en,
                        "ar": ar_s.rstrip(".,؛:!?"),
                        "domain": pair.get("domain", ""),
                        "source": pair.get("src", ""),
                        "mt": bool(pair.get("mt", False)),
                    })

        # Sort examples by source priority and keep up to max_examples_per_word
        merged_ex.sort(key=lambda r: (SOURCE_PRIORITY.get(r.get("src", ""), 9), len(r.get("en", ""))))
        final_ex = merged_ex[:max_examples_per_word]
        if final_ex:
            entry["examplesRich"] = final_ex
            stats["examples_added"] += len(final_ex)
        if merged_expr:
            entry["expressions"] = merged_expr[:max_expressions_per_word]
            stats["expressions_added"] += len(entry["expressions"])
        if final_ex or merged_expr:
            stats["entries_enriched"] += 1

    return stats


def validate_20_common_words(words_map: dict) -> dict:
    """
    Validates pack richness and cleanliness on the 20 benchmark common words.
    """
    results = {}
    for w in VALIDATION_20_COMMON_WORDS:
        entry = words_map.get(w) or words_map.get(f"en:{w}")
        if not entry:
            results[w] = {"present": False}
            continue
        senses = entry.get("senses") or []
        ar_senses = [s for s in senses if (s.get("ar") or "").strip()]
        distinct_ar = len({(s.get("ar") or "").strip() for s in ar_senses})
        exprs = entry.get("expressions") or []
        ex_rich = entry.get("examplesRich") or []
        domains = set()
        for s in senses:
            domains.update(s.get("domains") or [])
        for r in exprs:
            if r.get("domain"):
                domains.add(r["domain"])
        for r in ex_rich:
            if r.get("domain"):
                domains.add(r["domain"])
        results[w] = {
            "present": True,
            "senses": len(senses),
            "senses_with_ar": len(ar_senses),
            "distinct_ar": distinct_ar,
            "expressions": len(exprs),
            "examples_rich": len(ex_rich),
            "domains": sorted(domains),
        }
    return results
