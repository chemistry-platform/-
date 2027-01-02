"""
CI-only Gemini Arabic meanings enricher for Almakhzanji Dictionary Pack Builder.

Uses the GitHub Actions secret `GEMINI_API_KEY` (passed strictly via HTTP header
`x-goog-api-key`, never logged, never stored in the APK) to generate rich,
diacritized, deduplicated Arabic headword meanings (typically 5-20 for
polysemous words, most common first) grounded in each word's real English senses.

Results are:
- Strictly validated (Arabic only, no duplicates, no bare grammar labels,
  no ellipsis/noise, must match a real sense index or POS of the word)
- Cached permanently in `<cache_dir>/gemini_ar_meanings_v1.jsonl.gz` and flushed
  atomically after every batch so each run resumes where the last stopped
- Prioritized by frequency rank (most frequent words first)
- Rate-limited for the Gemini free tier with exponential backoff on 429/503
- Merged cleanly with Wiktionary, Arabic WordNet, and corpus translations
- Labeled explicitly (`shortArAi: true`, `shortArSource: "ai_merged" | "ai"`)

If `GEMINI_API_KEY` is missing, this module logs a clear warning, still merges
any previously cached entries, and returns cleanly so builds remain green.
"""

import gzip
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
from typing import Callable, Dict, List, Optional, Tuple

DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
CACHE_FILENAME = "gemini_ar_meanings_v1.jsonl.gz"
MAX_MERGED_MEANINGS = 20
MAX_AI_MEANINGS_PER_WORD = 20
MAX_SENSES_PER_WORD_PROMPT = 8
MAX_WORDS_PER_MEANING = 5
MAX_CHARS_PER_MEANING = 48

_AR_DIACRITICS_RE = re.compile(r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
_AR_LETTER_RE = re.compile(r"[\u0621-\u064A]")
_LATIN_RE = re.compile(r"[A-Za-z]")
_DIGIT_RE = re.compile(r"[0-9\u0660-\u0669]")
_URL_RE = re.compile(r"(?:https?://|www\.)", re.IGNORECASE)
_DISALLOWED_CHARS_RE = re.compile(r"[<>{}\[\]|\\/*_~`^@#=+;؛:!?.،,\"'()]")
_MULTISPACE_RE = re.compile(r"\s+")

_BARE_GRAMMAR_LABELS_NORM = {
    "لازم", "متعد", "متعدي", "اسم", "فعل", "صفه", "حال", "ظرف", "ضمير",
    "حرف", "حرف جر", "اداه", "مفرد", "جمع", "مثني", "مذكر", "مونث", "مصدر",
    "مبني للمجهول", "مبني للمعلوم", "قديم", "عاميه", "مجازي", "رسمي",
    "غير رسمي", "نادر", "اصطلاح", "عباره",
}

_POS_ALIAS_MAP = {
    "n": "noun",
    "noun": "noun",
    "v": "verb",
    "verb": "verb",
    "adj": "adjective",
    "adjective": "adjective",
    "adv": "adverb",
    "adverb": "adverb",
    "prep": "preposition",
    "preposition": "preposition",
    "conj": "conjunction",
    "conjunction": "conjunction",
    "pron": "pronoun",
    "pronoun": "pronoun",
    "interj": "interjection",
    "intj": "interjection",
    "interjection": "interjection",
    "det": "determiner",
    "determiner": "determiner",
    "num": "numeral",
    "numeral": "numeral",
    "part": "particle",
    "particle": "particle",
    "phr": "phrase",
    "phrase": "phrase",
    "idiom": "idiom",
}


def strip_arabic_diacritics(text: str) -> str:
    return _AR_DIACRITICS_RE.sub("", text or "")


def has_arabic_diacritics(text: str) -> bool:
    return bool(_AR_DIACRITICS_RE.search(text or ""))


def normalize_arabic_key(text: str) -> str:
    s = strip_arabic_diacritics(text or "")
    s = s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ٱ", "ا")
    s = s.replace("ى", "ي").replace("ؤ", "و").replace("ئ", "ي").replace("ة", "ه")
    s = _MULTISPACE_RE.sub(" ", s).strip()
    return s


def _canonical_pos(raw: str) -> str:
    k = (raw or "").strip().lower()
    return _POS_ALIAS_MAP.get(k, k)


def _redact_secret(msg: str, api_key: str) -> str:
    out = str(msg or "")
    if api_key:
        out = out.replace(api_key, "[REDACTED]")
    # Extra defense in case a key-like token appears in a diagnostic string
    out = re.sub(r"AIza[0-9A-Za-z\-_]{16,}", "[REDACTED]", out)
    return out


def _is_bare_grammar_label(text: str, is_bare_fn: Optional[Callable[[str], bool]] = None) -> bool:
    norm = normalize_arabic_key(text)
    if norm in _BARE_GRAMMAR_LABELS_NORM:
        return True
    if is_bare_fn is not None and is_bare_fn(text):
        return True
    return False


def validate_arabic_meaning(
    raw_text: str,
    headword: str = "",
    bad_tokens_by_word: Optional[Dict[str, set]] = None,
    is_bare_grammar_fn: Optional[Callable[[str], bool]] = None,
    has_ellipsis_fn: Optional[Callable[[str], bool]] = None,
) -> Optional[str]:
    """Validate a single Arabic headword meaning; returns cleaned text or None."""
    if not isinstance(raw_text, str):
        return None
    s = _MULTISPACE_RE.sub(" ", raw_text).strip()
    if not s:
        return None
    if len(s) > MAX_CHARS_PER_MEANING:
        return None
    if not _AR_LETTER_RE.search(s):
        return None
    if _LATIN_RE.search(s) or _DIGIT_RE.search(s) or _URL_RE.search(s):
        return None
    if "..." in s or "…" in s:
        return None
    if has_ellipsis_fn is not None and has_ellipsis_fn(s):
        return None
    if _DISALLOWED_CHARS_RE.search(s):
        return None
    words = s.split(" ")
    if not (1 <= len(words) <= MAX_WORDS_PER_MEANING):
        return None
    if _is_bare_grammar_label(s, is_bare_grammar_fn):
        return None
    if bad_tokens_by_word and headword:
        bad_set = bad_tokens_by_word.get(headword.strip().lower()) or set()
        if bad_set:
            norm_s = normalize_arabic_key(s)
            for b in bad_set:
                if normalize_arabic_key(b) == norm_s:
                    return None
    return s


def _extract_word_prompt_payload(entry: dict) -> Optional[dict]:
    word = (entry.get("word") or "").strip().lower()
    if not word or (entry.get("lang") or "en") != "en":
        return None
    if entry.get("inflectionOf"):
        return None
    raw_senses = entry.get("senses") or []
    senses_out = []
    pos_set = []
    seen_pos = set()
    for s in raw_senses:
        if not isinstance(s, dict):
            continue
        pos = _canonical_pos(s.get("pos") or "")
        gloss = _MULTISPACE_RE.sub(" ", (s.get("def") or "").strip())
        if not gloss:
            continue
        if pos and pos not in seen_pos:
            seen_pos.add(pos)
            pos_set.append(pos)
        if len(senses_out) < MAX_SENSES_PER_WORD_PROMPT:
            senses_out.append({
                "i": len(senses_out),
                "pos": pos or "other",
                "def": gloss[:140],
            })
    if not senses_out:
        return None
    return {
        "w": word,
        "pos": pos_set[:6],
        "senses": senses_out,
    }


def _dedupe_prefer_diacritics(items: List[str], max_items: int = MAX_MERGED_MEANINGS) -> List[str]:
    result: List[str] = []
    key_to_idx: Dict[str, int] = {}
    for item in items:
        clean = _MULTISPACE_RE.sub(" ", (item or "")).strip()
        if not clean:
            continue
        key = normalize_arabic_key(clean)
        if not key:
            continue
        if key in key_to_idx:
            idx = key_to_idx[key]
            # Keep the diacritized version whenever available
            if not has_arabic_diacritics(result[idx]) and has_arabic_diacritics(clean):
                result[idx] = clean
            continue
        if len(result) >= max_items:
            continue
        key_to_idx[key] = len(result)
        result.append(clean)
    return result


def collect_dictionary_meanings(
    entry: dict,
    bad_tokens_by_word: Optional[Dict[str, set]] = None,
    is_bare_grammar_fn: Optional[Callable[[str], bool]] = None,
    has_ellipsis_fn: Optional[Callable[[str], bool]] = None,
) -> List[str]:
    """Gather existing dictionary/corpus Arabic meanings (Wiktionary, OMWN, overrides, expressions)."""
    headword = (entry.get("word") or "").strip().lower()
    raw_candidates: List[str] = []

    short_ar = entry.get("shortAr") or []
    if isinstance(short_ar, str):
        raw_candidates.extend(re.split(r"[؛;]", short_ar))
    elif isinstance(short_ar, list):
        for item in short_ar:
            if isinstance(item, str):
                raw_candidates.extend(re.split(r"[؛;]", item))

    # Add per-sense Arabic translations (human/verified first, then non-verified/MT)
    senses = entry.get("senses") or []
    ordered_senses = sorted(
        (s for s in senses if isinstance(s, dict)),
        key=lambda s: (0 if s.get("verified", True) and not s.get("arIsMachine") else 1),
    )
    for s in ordered_senses:
        ar_txt = (s.get("ar") or "").strip()
        if ar_txt:
            raw_candidates.extend(re.split(r"[؛;]", ar_txt))

    validated: List[str] = []
    for cand in raw_candidates:
        v = validate_arabic_meaning(
            cand,
            headword=headword,
            bad_tokens_by_word=bad_tokens_by_word,
            is_bare_grammar_fn=is_bare_grammar_fn,
            has_ellipsis_fn=has_ellipsis_fn,
        )
        if v:
            validated.append(v)

    return _dedupe_prefer_diacritics(validated, max_items=MAX_MERGED_MEANINGS)


def validate_gemini_word_response(
    word_payload: dict,
    ai_items: list,
    bad_tokens_by_word: Optional[Dict[str, set]] = None,
    is_bare_grammar_fn: Optional[Callable[[str], bool]] = None,
    has_ellipsis_fn: Optional[Callable[[str], bool]] = None,
) -> List[str]:
    """
    Validate a single word's Gemini meaning objects against its real senses/POS.
    Expected item shape: `{"ar": "حَاسِم", "pos": "adjective", "sIdx": 0}`
    (also accepts plain strings ONLY if they pass strict Arabic checks and the
    word has at least one sense, though objects with `sIdx`/`pos` are requested).
    """
    if not isinstance(ai_items, list):
        return []
    headword = word_payload["w"]
    senses = word_payload.get("senses") or []
    max_s_idx = len(senses) - 1
    valid_pos = {_canonical_pos(p) for p in (word_payload.get("pos") or []) if p}
    for s in senses:
        valid_pos.add(_canonical_pos(s.get("pos") or ""))
    valid_pos.discard("")

    accepted: List[str] = []
    for item in ai_items:
        ar_raw = ""
        pos_raw = ""
        s_idx = None
        if isinstance(item, dict):
            ar_raw = item.get("ar") or item.get("meaning") or ""
            pos_raw = _canonical_pos(item.get("pos") or "")
            raw_idx = item.get("sIdx")
            if raw_idx is None:
                raw_idx = item.get("s")
            if isinstance(raw_idx, int) and not isinstance(raw_idx, bool):
                s_idx = raw_idx
            # Must align with a real sense index OR valid POS of this word
            idx_ok = s_idx is not None and 0 <= s_idx <= max_s_idx
            pos_ok = bool(pos_raw) and (pos_raw in valid_pos)
            if not (idx_ok or pos_ok):
                continue
        else:
            # Strict mode: ignore untagged raw strings so every AI meaning is sense/POS-grounded
            continue

        cleaned = validate_arabic_meaning(
            ar_raw,
            headword=headword,
            bad_tokens_by_word=bad_tokens_by_word,
            is_bare_grammar_fn=is_bare_grammar_fn,
            has_ellipsis_fn=has_ellipsis_fn,
        )
        if cleaned:
            accepted.append(cleaned)

    return _dedupe_prefer_diacritics(accepted, max_items=MAX_AI_MEANINGS_PER_WORD)


def load_gemini_cache(cache_path: str) -> Dict[str, dict]:
    """Load permanent JSONL.gz cache of `{word: {m: [...], model: ..., ts: ...}}`."""
    cache: Dict[str, dict] = {}
    if not cache_path or not os.path.exists(cache_path):
        return cache
    try:
        with gzip.open(cache_path, "rt", encoding="utf-8") as gz:
            for line in gz:
                line = line.strip()
                if not line:
                    continue
                try:
                    rec = json.loads(line)
                except ValueError:
                    continue
                if not isinstance(rec, dict):
                    continue
                w = (rec.get("w") or "").strip().lower()
                meanings = rec.get("m")
                if w and isinstance(meanings, list) and meanings:
                    cache[w] = {
                        "m": [str(x) for x in meanings if isinstance(x, str) and x.strip()],
                        "model": str(rec.get("model") or DEFAULT_GEMINI_MODEL),
                        "ts": int(rec.get("ts") or 0),
                    }
    except Exception as exc:
        print(f"[gemini-meanings] Warning: could not read cache ({exc}); starting fresh.", file=sys.stderr)
    return cache


def save_gemini_cache(cache_path: str, cache: Dict[str, dict]) -> None:
    """Atomically persist the permanent JSONL.gz cache."""
    if not cache_path:
        return
    os.makedirs(os.path.dirname(os.path.abspath(cache_path)), exist_ok=True)
    tmp_path = cache_path + ".tmp"
    with gzip.open(tmp_path, "wt", encoding="utf-8", compresslevel=6) as gz:
        for w in sorted(cache.keys()):
            rec = cache[w]
            gz.write(json.dumps({
                "w": w,
                "m": rec.get("m") or [],
                "model": rec.get("model") or DEFAULT_GEMINI_MODEL,
                "ts": int(rec.get("ts") or 0),
            }, ensure_ascii=False, separators=(",", ":")) + "\n")
    os.replace(tmp_path, cache_path)


def _build_batch_prompt(batch_payloads: List[dict]) -> str:
    compact_items = json.dumps(batch_payloads, ensure_ascii=False, separators=(",", ":"))
    return (
        "You are an expert English-to-Arabic lexicographer.\n"
        "For EACH English entry in the input JSON array, list its accurate Modern Standard Arabic "
        "equivalents WITH FULL OR CLEAR DIACRITICS (tashkeel), ordered MOST COMMON FIRST.\n"
        "Rules:\n"
        "- For polysemous words, provide 5 to 20 distinct, natural Arabic equivalents (words or very short 2-3 word phrases).\n"
        "- For narrow/monosemous words, provide all genuine distinct Arabic equivalents (at least 2-5 if they exist).\n"
        "- NO duplicates, NO transliterations, NO Latin letters, NO digits, NO ellipses, NO bare grammar labels (like لازم/متعدٍّ/اسم/فعل).\n"
        "- Every meaning MUST correspond to a real sense in that word's input `senses` list.\n"
        "- Return ONLY valid JSON mapping each lowercase headword `w` to an array of objects:\n"
        '  {"<word>": [{"ar": "<diacritized Arabic>", "pos": "<pos>", "sIdx": <int sense index>}]}\n'
        "Input entries:\n"
        f"{compact_items}"
    )


def _parse_gemini_json_text(raw_text: str) -> Optional[dict]:
    txt = (raw_text or "").strip()
    if txt.startswith("```"):
        txt = re.sub(r"^```(?:json)?\s*", "", txt, flags=re.IGNORECASE)
        txt = re.sub(r"\s*```$", "", txt)
    try:
        parsed = json.loads(txt)
        return parsed if isinstance(parsed, dict) else None
    except ValueError:
        m = re.search(r"\{.*\}", txt, flags=re.DOTALL)
        if not m:
            return None
        try:
            parsed = json.loads(m.group(0))
            return parsed if isinstance(parsed, dict) else None
        except ValueError:
            return None


def _call_gemini_batch(
    batch_payloads: List[dict],
    api_key: str,
    model: str,
    timeout_seconds: float = 60.0,
) -> Tuple[Optional[dict], Optional[int], Optional[float], str]:
    """
    Calls Gemini generateContent REST API using `x-goog-api-key` header.
    Returns `(parsed_json_or_none, http_status_or_none, retry_after_or_none, safe_error_msg)`.
    """
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
    body = {
        "contents": [{"role": "user", "parts": [{"text": _build_batch_prompt(batch_payloads)}]}],
        "generationConfig": {
            "temperature": 0.2,
            "responseMimeType": "application/json",
            "maxOutputTokens": 8192,
        },
    }
    req = urllib.request.Request(
        url,
        data=json.dumps(body, ensure_ascii=False).encode("utf-8"),
        headers={
            "Content-Type": "application/json; charset=utf-8",
            "x-goog-api-key": api_key,
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout_seconds) as resp:
            raw_body = resp.read().decode("utf-8", errors="replace")
    except urllib.error.HTTPError as exc:
        retry_after = None
        try:
            ra = exc.headers.get("Retry-After") if exc.headers else None
            if ra is not None:
                retry_after = float(ra)
        except ValueError:
            retry_after = None
        detail = ""
        try:
            err_body = exc.read().decode("utf-8", errors="replace")
            detail = _redact_secret(err_body[:300], api_key)
        except Exception:
            detail = ""
        return None, int(exc.code), retry_after, f"HTTP {exc.code}: {detail}"
    except Exception as exc:
        return None, None, None, _redact_secret(str(exc)[:300], api_key)

    try:
        envelope = json.loads(raw_body)
        candidates = envelope.get("candidates") or []
        parts = ((candidates[0].get("content") or {}).get("parts") or []) if candidates else []
        text_out = "".join(p.get("text", "") for p in parts if isinstance(p, dict))
    except (ValueError, IndexError, KeyError, TypeError) as exc:
        return None, 200, None, _redact_secret(f"Bad API envelope: {exc}", api_key)

    parsed = _parse_gemini_json_text(text_out)
    if parsed is None:
        return None, 200, None, "Response was not valid JSON object"
    return parsed, 200, None, ""


def merge_meanings_into_words(
    words_map: dict,
    cache: Dict[str, dict],
    bad_tokens_by_word: Optional[Dict[str, set]] = None,
    is_bare_grammar_fn: Optional[Callable[[str], bool]] = None,
    has_ellipsis_fn: Optional[Callable[[str], bool]] = None,
) -> Tuple[int, int]:
    """
    Merge existing dictionary/corpus Arabic meanings with cached Gemini AI meanings
    for every English word in `words_map`.
    Returns `(words_with_ai_in_pack, words_with_multi_meanings)`.
    """
    words_with_ai = 0
    words_with_multi = 0
    for entry in words_map.values():
        if not isinstance(entry, dict) or (entry.get("lang") or "en") != "en":
            continue
        word = (entry.get("word") or "").strip().lower()
        dict_meanings = collect_dictionary_meanings(
            entry,
            bad_tokens_by_word=bad_tokens_by_word,
            is_bare_grammar_fn=is_bare_grammar_fn,
            has_ellipsis_fn=has_ellipsis_fn,
        )
        cached_rec = cache.get(word)
        ai_raw = (cached_rec.get("m") if cached_rec else None) or []
        ai_valid = []
        for cand in ai_raw:
            v = validate_arabic_meaning(
                cand,
                headword=word,
                bad_tokens_by_word=bad_tokens_by_word,
                is_bare_grammar_fn=is_bare_grammar_fn,
                has_ellipsis_fn=has_ellipsis_fn,
            )
            if v:
                ai_valid.append(v)

        if ai_valid:
            # Put AI's frequency-ordered diacritized list first (or merged cleanly with dict meanings),
            # deduping by skeleton and preferring diacritized forms.
            merged = _dedupe_prefer_diacritics(ai_valid + dict_meanings, max_items=MAX_MERGED_MEANINGS)
            entry["shortAr"] = merged
            entry["shortArAi"] = True
            entry["shortArSource"] = "ai_merged" if dict_meanings else "ai"
            words_with_ai += 1
        elif dict_meanings:
            entry["shortAr"] = dict_meanings
            entry["shortArAi"] = False
            entry["shortArSource"] = "dict"
        else:
            entry.pop("shortArAi", None)
            entry.pop("shortArSource", None)

        if len(entry.get("shortAr") or []) >= 2:
            words_with_multi += 1

    return words_with_ai, words_with_multi


def enrich_words_with_gemini_meanings(
    words_map: dict,
    cache_dir: str,
    enable_gemini: bool = True,
    api_key: Optional[str] = None,
    model: str = "",
    batch_size: int = 20,
    min_interval_seconds: float = 4.5,
    wall_budget_seconds: float = 1200.0,
    max_words_per_run: int = 0,
    bad_tokens_by_word: Optional[Dict[str, set]] = None,
    is_bare_grammar_fn: Optional[Callable[[str], bool]] = None,
    has_ellipsis_fn: Optional[Callable[[str], bool]] = None,
    request_fn: Optional[Callable] = None,
    sleep_fn: Callable[[float], None] = time.sleep,
) -> dict:
    """
    Incrementally generate & cache diacritized Arabic meanings in CI via Gemini API
    (most frequent words first), then merge dictionary + cached AI meanings into
    `words_map`. Never fails the build if the API key is missing or quota runs out.
    """
    resolved_key = (os.environ.get("GEMINI_API_KEY", "") if api_key is None else api_key).strip()
    resolved_model = (model or os.environ.get("GEMINI_MODEL", "") or DEFAULT_GEMINI_MODEL).strip()
    cache_path = os.path.join(cache_dir, CACHE_FILENAME) if cache_dir else ""
    cache = load_gemini_cache(cache_path)

    # Sort eligible English entries by frequency rank (most frequent first)
    eligible_entries = sorted(
        (
            e for e in words_map.values()
            if isinstance(e, dict) and (e.get("lang") or "en") == "en" and not e.get("inflectionOf")
        ),
        key=lambda e: (e.get("rank", 999999), (e.get("word") or "").lower()),
    )
    eligible_payloads = []
    for entry in eligible_entries:
        p = _extract_word_prompt_payload(entry)
        if p is not None:
            eligible_payloads.append(p)

    eligible_words_set = {p["w"] for p in eligible_payloads}
    completed_before = sum(1 for w in eligible_words_set if w in cache)
    pending_payloads = [p for p in eligible_payloads if p["w"] not in cache]
    if max_words_per_run > 0:
        pending_payloads = pending_payloads[:max_words_per_run]

    stats = {
        "enabled": bool(enable_gemini),
        "key_present": bool(resolved_key),
        "model": resolved_model,
        "elapsed_seconds": 0.0,
        "wall_budget_seconds": float(wall_budget_seconds),
        "budget_exhausted": False,
        "rate_limited_stop": False,
        "words_total_eligible": len(eligible_payloads),
        "words_completed_before": completed_before,
        "words_completed_this_run": 0,
        "words_completed_total": len(cache),
        "words_eligible_completed_total": completed_before,
        "words_with_ai_in_pack": 0,
        "words_with_multi_meanings": 0,
        "meanings_added_this_run": 0,
        "batches_ok": 0,
        "batches_failed": 0,
    }

    if not enable_gemini:
        print("[gemini-meanings] Disabled via flag; merging any cached entries only.")
    elif not resolved_key:
        print(
            "[gemini-meanings] WARNING: GEMINI_API_KEY secret is not set; "
            "building without new Gemini API generation (merging any cached/open dictionary meanings only).",
            file=sys.stderr,
        )
    elif not pending_payloads:
        print(f"[gemini-meanings] All {len(eligible_payloads):,} eligible words already cached.")
    else:
        call_fn = request_fn or _call_gemini_batch
        safe_batch_size = max(1, min(int(batch_size), 40))
        t0 = time.monotonic()
        last_req_ts = 0.0
        consecutive_rate_limits = 0
        now_epoch = int(time.time())

        try:
            for start in range(0, len(pending_payloads), safe_batch_size):
                elapsed = time.monotonic() - t0
                if elapsed >= wall_budget_seconds:
                    stats["budget_exhausted"] = True
                    print(
                        f"[gemini-meanings] Reached wall budget ({wall_budget_seconds:.0f}s); "
                        "saving partial progress and resuming next run."
                    )
                    break

                batch = pending_payloads[start:start + safe_batch_size]
                payload_by_word = {p["w"]: p for p in batch}

                # Respect free-tier minimum request interval
                wait_needed = min_interval_seconds - (time.monotonic() - last_req_ts)
                if last_req_ts > 0.0 and wait_needed > 0.0:
                    sleep_fn(wait_needed)

                parsed = None
                last_err = ""
                for attempt in range(3):
                    last_req_ts = time.monotonic()
                    parsed, status, retry_after, err_msg = call_fn(batch, resolved_key, resolved_model)
                    if parsed is not None:
                        consecutive_rate_limits = 0
                        break
                    last_err = _redact_secret(err_msg, resolved_key)
                    if status in (429, 503):
                        consecutive_rate_limits += 1
                        if status == 429 and ("quota" in last_err.lower() or "per day" in last_err.lower() or "daily" in last_err.lower()):
                            stats["rate_limited_stop"] = True
                            print(
                                f"[gemini-meanings] Daily/quota limit reached ({last_err[:120]}); "
                                "saving partial progress and resuming next run."
                            )
                            break
                        backoff = retry_after if (retry_after and retry_after > 0) else (min_interval_seconds * (2 ** (attempt + 1)))
                        backoff = min(backoff, 60.0)
                        if (time.monotonic() - t0) + backoff >= wall_budget_seconds:
                            stats["budget_exhausted"] = True
                            break
                        sleep_fn(backoff)
                    elif status in (401, 403):
                        stats["rate_limited_stop"] = True
                        print(
                            f"[gemini-meanings] WARNING: API authentication/permission error ({status}); "
                            "stopping Gemini enrichment cleanly without failing build.",
                            file=sys.stderr,
                        )
                        break
                    else:
                        break

                if stats["rate_limited_stop"] or stats["budget_exhausted"]:
                    break

                if parsed is None:
                    stats["batches_failed"] += 1
                    print(f"[gemini-meanings] Batch at offset {start} failed: {last_err[:160]}", file=sys.stderr)
                    if consecutive_rate_limits >= 4:
                        stats["rate_limited_stop"] = True
                        break
                    continue

                batch_added_words = 0
                batch_added_meanings = 0
                # Lowercase keys safely for resilient matching
                parsed_ci = {str(k).strip().lower(): v for k, v in parsed.items() if isinstance(k, str)}
                for w, w_payload in payload_by_word.items():
                    ai_items = parsed_ci.get(w)
                    if not ai_items:
                        continue
                    valid_list = validate_gemini_word_response(
                        w_payload,
                        ai_items,
                        bad_tokens_by_word=bad_tokens_by_word,
                        is_bare_grammar_fn=is_bare_grammar_fn,
                        has_ellipsis_fn=has_ellipsis_fn,
                    )
                    if valid_list:
                        cache[w] = {
                            "m": valid_list,
                            "model": resolved_model,
                            "ts": now_epoch,
                        }
                        batch_added_words += 1
                        batch_added_meanings += len(valid_list)

                stats["batches_ok"] += 1
                stats["words_completed_this_run"] += batch_added_words
                stats["meanings_added_this_run"] += batch_added_meanings
                save_gemini_cache(cache_path, cache)
                if stats["batches_ok"] % 10 == 0 or start + safe_batch_size >= len(pending_payloads):
                    print(
                        f"[gemini-meanings] progress: +{stats['words_completed_this_run']:,} words this run | "
                        f"cache_total={len(cache):,} | batches_ok={stats['batches_ok']}"
                    )
        finally:
            stats["elapsed_seconds"] = round(time.monotonic() - t0, 1)
            save_gemini_cache(cache_path, cache)

    words_with_ai, words_with_multi = merge_meanings_into_words(
        words_map=words_map,
        cache=cache,
        bad_tokens_by_word=bad_tokens_by_word,
        is_bare_grammar_fn=is_bare_grammar_fn,
        has_ellipsis_fn=has_ellipsis_fn,
    )
    stats["words_completed_total"] = len(cache)
    stats["words_eligible_completed_total"] = sum(1 for w in eligible_words_set if w in cache)
    stats["words_with_ai_in_pack"] = words_with_ai
    stats["words_with_multi_meanings"] = words_with_multi
    print(f"[gemini-stats] {json.dumps(stats, ensure_ascii=False)}")
    return stats
