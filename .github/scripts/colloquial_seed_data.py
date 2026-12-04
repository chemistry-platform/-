#!/usr/bin/env python3
"""
Builds and merges curated Egyptian Arabic colloquial (+ Levantine & Gulf secondary group)
and English informal/slang entries into:
  1) data/egyptian_colloquial_seed.json
  2) app/src/main/assets/egyptian_colloquial.json.gz
  3) dictionary-pack.json.gz (via apply_colloquial_seed_to_pack)
"""

import gzip
import json
import os
import re
import sys

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
if SCRIPT_DIR not in sys.path:
    sys.path.insert(0, SCRIPT_DIR)

from colloquial_data_part1 import EGYPTIAN_ENTRIES_PART1
from colloquial_data_part2 import EGYPTIAN_ENTRIES_PART2
from colloquial_data_part3 import EGYPTIAN_ENTRIES_PART3, ENGLISH_SLANG_ITEMS
from colloquial_data_part4 import EGYPTIAN_ENTRIES_PART4

ARABIC_NORM_RE = re.compile(r"[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")


def normalize_arabic_key(text: str) -> str:
    if not text:
        return ""
    cleaned = ARABIC_NORM_RE.sub("", text.strip())
    cleaned = (
        cleaned.replace("أ", "ا")
        .replace("إ", "ا")
        .replace("آ", "ا")
        .replace("ٱ", "ا")
        .replace("ى", "ي")
        .replace("ة", "ه")
    )
    return re.sub(r"\s+", " ", cleaned).strip()


def build_seed_payload() -> dict:
    raw_colloquial = (
        EGYPTIAN_ENTRIES_PART1
        + EGYPTIAN_ENTRIES_PART2
        + EGYPTIAN_ENTRIES_PART3
        + EGYPTIAN_ENTRIES_PART4
    )

    colloquial_entries = []
    seen_colloq = set()
    for keys_csv, dialect, ar_voc, gloss_en, msa_eq, pos, ex_ar, ex_en in raw_colloquial:
        ar_clean = ar_voc.strip()
        norm_ar = normalize_arabic_key(ar_clean)
        dedup_key = (dialect, norm_ar, gloss_en.lower())
        if dedup_key in seen_colloq:
            continue
        seen_colloq.add(dedup_key)
        en_keys = [k.strip().lower() for k in keys_csv.split(",") if k.strip()]
        colloquial_entries.append({
            "enKeys": en_keys,
            "dialect": dialect,
            "arabic": ar_clean,
            "arabicNormalized": norm_ar,
            "glossEn": gloss_en.strip(),
            "msaEquivalent": msa_eq.strip(),
            "partOfSpeech": pos.strip(),
            "exampleAr": ex_ar.strip(),
            "exampleEn": ex_en.strip(),
            "source": "curated_egyptian_seed",
        })

    slang_entries = []
    seen_slang = set()
    for keys_csv, term, ar_meaning, reg_label, pos, ex_en, ex_ar in ENGLISH_SLANG_ITEMS:
        t_clean = term.strip()
        if t_clean.lower() in seen_slang:
            continue
        seen_slang.add(t_clean.lower())
        en_keys = [k.strip().lower() for k in keys_csv.split(",") if k.strip()]
        if t_clean.lower() not in en_keys:
            en_keys.append(t_clean.lower())
        slang_entries.append({
            "enKeys": en_keys,
            "term": t_clean,
            "arabicMeaning": ar_meaning.strip(),
            "registerLabel": reg_label.strip(),
            "partOfSpeech": pos.strip(),
            "exampleEn": ex_en.strip(),
            "exampleAr": ex_ar.strip(),
        })

    return {
        "version": 1,
        "egyptian_count": sum(1 for x in colloquial_entries if x["dialect"] == "egyptian"),
        "other_dialects_count": sum(1 for x in colloquial_entries if x["dialect"] != "egyptian"),
        "slang_count": len(slang_entries),
        "colloquial": colloquial_entries,
        "slang": slang_entries,
    }


def apply_colloquial_seed_to_pack(words_map: dict, reverse_ar: dict):
    """
    Merges curated Egyptian/Levantine/Gulf colloquial variants and English informal/slang
    items directly into dictionary-pack structures so offline packs also carry them.
    """
    payload = build_seed_payload()
    dialect_priority = {"egyptian": 0, "levantine": 1, "gulf": 2}

    for item in payload["colloquial"]:
        ar_voc = item["arabic"]
        norm_ar = item["arabicNormalized"]
        gloss_en = item["glossEn"]
        pos = item["partOfSpeech"]
        dialect = item["dialect"]

        # Reverse Arabic lookup entry (e.g. searching علشان, عشان, دلوقتي)
        if norm_ar:
            bucket = reverse_ar.setdefault((norm_ar, ar_voc), {})
            for en_k in item["enKeys"][:3]:
                bucket.setdefault(
                    en_k,
                    {
                        "en": en_k,
                        "pos": pos,
                        "def": f"[{dialect}] {gloss_en}",
                        "rank": 180 if dialect == "egyptian" else 320,
                        "src": f"colloquial_{dialect}",
                    },
                )

        # Ensure standalone Arabic word entry exists with colloquial metadata + senses
        ar_entry_key = f"ar:{ar_voc}"
        ar_entry = words_map.get(ar_entry_key)
        if ar_entry is None:
            ar_entry = {
                "word": ar_voc,
                "lang": "ar",
                "rank": 180 if dialect == "egyptian" else 340,
                "senses": [],
            }
            words_map[ar_entry_key] = ar_entry
        ar_senses = ar_entry.setdefault("senses", [])
        sense_tag = "colloquial" if dialect == "egyptian" else "dialectal"
        if not any(s.get("def") == gloss_en for s in ar_senses):
            s_obj = {
                "pos": pos,
                "def": gloss_en,
                "ar": ar_voc,
                "tags": [sense_tag, dialect],
            }
            if item["exampleAr"]:
                s_obj["examples"] = [item["exampleAr"]]
            ar_senses.append(s_obj)
        col_list = ar_entry.setdefault("colloquialArabic", [])
        if not any(c.get("arabic") == ar_voc and c.get("dialect") == dialect for c in col_list):
            col_list.append({
                "dialect": dialect,
                "arabic": ar_voc,
                "arabicNormalized": norm_ar,
                "glossEn": gloss_en,
                "msaEquivalent": item["msaEquivalent"],
                "exampleAr": item["exampleAr"],
                "exampleEn": item["exampleEn"],
                "partOfSpeech": pos,
                "source": item["source"],
            })

        # Attach to matching English headwords
        for en_k in item["enKeys"]:
            if " " in en_k:
                continue
            w_entry = words_map.setdefault(
                en_k,
                {"word": en_k, "lang": "en", "rank": 250, "senses": []},
            )
            w_col = w_entry.setdefault("colloquialArabic", [])
            if not any(c.get("arabic") == ar_voc and c.get("dialect") == dialect for c in w_col):
                w_col.append({
                    "dialect": dialect,
                    "arabic": ar_voc,
                    "arabicNormalized": norm_ar,
                    "glossEn": gloss_en,
                    "msaEquivalent": item["msaEquivalent"],
                    "exampleAr": item["exampleAr"],
                    "exampleEn": item["exampleEn"],
                    "partOfSpeech": pos,
                    "source": item["source"],
                })
                w_col.sort(key=lambda c: (dialect_priority.get(c.get("dialect", ""), 9), c.get("arabic", "")))

    for sl in payload["slang"]:
        for en_k in sl["enKeys"]:
            if " " in en_k:
                continue
            w_entry = words_map.setdefault(
                en_k,
                {"word": en_k, "lang": "en", "rank": 250, "senses": []},
            )
            w_slang = w_entry.setdefault("informalSlang", [])
            if not any(x.get("term", "").lower() == sl["term"].lower() for x in w_slang):
                w_slang.append({
                    "term": sl["term"],
                    "arabicMeaning": sl["arabicMeaning"],
                    "registerLabel": sl["registerLabel"],
                    "partOfSpeech": sl["partOfSpeech"],
                    "exampleEn": sl["exampleEn"],
                    "exampleAr": sl["exampleAr"],
                })


def write_outputs(repo_root: str):
    payload = build_seed_payload()
    data_dir = os.path.join(repo_root, "data")
    assets_dir = os.path.join(repo_root, "app", "src", "main", "assets")
    os.makedirs(data_dir, exist_ok=True)
    os.makedirs(assets_dir, exist_ok=True)

    json_out = os.path.join(data_dir, "egyptian_colloquial_seed.json")
    with open(json_out, "w", encoding="utf-8") as f:
        json.dump(payload, f, ensure_ascii=False, indent=2)

    gz_out = os.path.join(assets_dir, "egyptian_colloquial.json.gz")
    with gzip.open(gz_out, "wt", encoding="utf-8", compresslevel=9) as gz:
        json.dump(payload, gz, ensure_ascii=False, separators=(",", ":"))

    return json_out, gz_out, payload


if __name__ == "__main__":
    root = os.path.abspath(os.path.join(SCRIPT_DIR, "..", ".."))
    json_p, gz_p, data = write_outputs(root)
    print(
        f"Generated seed: colloquial={len(data['colloquial'])} "
        f"(egyptian={data['egyptian_count']}, other={data['other_dialects_count']}), "
        f"slang={data['slang_count']} -> {json_p} & {gz_p} ({os.path.getsize(gz_p)} bytes)"
    )
