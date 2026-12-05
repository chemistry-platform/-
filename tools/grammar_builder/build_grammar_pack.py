"""Master generator and strict validator for Almakhzanji 1000+ Grammar Curriculum."""

import gzip
import json
import os
import sys
from collections import Counter, defaultdict
from typing import Any, Dict, List, Tuple

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from pack_structural_1a import build_structural_1a
from pack_structural_1b import build_structural_1b
from pack_structural_1c_tenses import build_structural_1c_tenses
from pack_structural_1c_modals import build_structural_1c_modals
from pack_verb_patterns import build_verb_patterns
from pack_phrasal_verbs import build_phrasal_verbs
from pack_structural_2a_passive_cond import build_structural_2a_passive_cond
from pack_structural_2a_speech_q import build_structural_2a_speech_q
from pack_structural_2b import build_structural_2b
from pack_structural_2c import build_structural_2c
from pack_word_formation_linkers import build_word_formation_and_linkers
from pack_prepositions_collocations import build_prepositions_collocations
from pack_structural_2d_spell_style import build_structural_2d_spell_style
from pack_confusing_errors import build_confusing_errors
from pack_structural_2d_hist_exam import build_structural_2d_hist_exam


EXPECTED_CATEGORIES: List[str] = [
    "Foundations",
    "Nouns",
    "Pronouns",
    "Articles, determiners and quantifiers",
    "Adjectives including compound adjectives",
    "Adverbs",
    "Verb forms and all tenses and aspects",
    "Modals including past modals and deduction",
    "Verb patterns (gerunds, infinitives, take-objects)",
    "Phrasal verbs (common per verb)",
    "Passive and causative",
    "Conditionals and wishes",
    "Direct and indirect speech",
    "Questions, negation and tags",
    "Clauses and sentence structure",
    "Linking words and discourse markers",
    "Prepositions and collocations",
    "Inversion, cleft sentences and emphasis",
    "Comparison and correlatives",
    "Gerunds, infinitives and participles in depth",
    "Word formation",
    "Spelling and punctuation",
    "Style, register, spoken vs written, slang",
    "Common errors and confusing word pairs",
    "History of English grammar",
    "Exam skills (Egyptian Secondary & British)",
]

FORBIDDEN_MARKERS = ("TODO", "TBD", "FIXME", "lorem ipsum", "placeholder", "dummy text")


BANNED_OPTION_PREFIXES = (
    "Valid form:",
    "Valid usage:",
    "Unchanged:",
    "Incorrect:",
    "Incorrect form:",
    "Still wrong:",
    "Avoid:",
    "Wrong pair:",
    "Wrong choice:",
    "Wrong form:",
    "Wrong usage:",
    "Wrong pattern:",
    "Non-standard:",
    "Natural usage:",
    "Accepted usage:",
    "Accepted form:",
    "Correct example:",
    "Invalid:",
    "Invalid form:",
    "Unnatural:",
    "Standard:",
    "Keep error:",
    "Repeat error:",
)


def validate_pack(lessons: List[Dict[str, Any]], questions: List[Dict[str, Any]]) -> None:
    if len(lessons) < 1000:
        raise AssertionError(f"Expected >= 1000 lessons, found {len(lessons)}")

    lesson_ids = [ls["id"] for ls in lessons]
    dup_ids = [k for k, v in Counter(lesson_ids).items() if v > 1]
    if dup_ids:
        raise AssertionError(f"Duplicate lesson IDs: {dup_ids}")

    dup_en = [k for k, v in Counter(ls["titleEn"] for ls in lessons).items() if v > 1]
    if dup_en:
        raise AssertionError(f"Duplicate lesson titleEn: {dup_en}")

    dup_ar = [k for k, v in Counter(ls["titleAr"] for ls in lessons).items() if v > 1]
    if dup_ar:
        raise AssertionError(f"Duplicate lesson titleAr: {dup_ar}")

    cats_present = {ls["category"] for ls in lessons}
    missing_cats = [c for c in EXPECTED_CATEGORIES if c not in cats_present]
    extra_cats = [c for c in cats_present if c not in EXPECTED_CATEGORIES]
    if missing_cats:
        raise AssertionError(f"Missing expected categories: {missing_cats}")
    if extra_cats:
        raise AssertionError(f"Unexpected categories found: {extra_cats}")

    q_by_lesson: Dict[str, List[Dict[str, Any]]] = defaultdict(list)
    q_ids = []
    lesson_id_set = set(lesson_ids)

    for q in questions:
        q_ids.append(q["id"])
        lid = q["lessonId"]
        if lid not in lesson_id_set:
            raise AssertionError(f"Orphan question {q['id']} references missing lesson {lid}")
        if not q["promptEn"].strip() or not q["promptAr"].strip():
            raise AssertionError(f"Empty prompt in question {q['id']}")
        if not q["explanationEn"].strip() or not q["explanationAr"].strip():
            raise AssertionError(f"Empty explanation in question {q['id']}")
        opts = q.get("options", [])
        corr = q["correctAnswer"]
        if opts:
            if len(opts) < 3:
                raise AssertionError(f"Question {q['id']} has < 3 options: {opts}")
            if len(set(opts)) != len(opts):
                raise AssertionError(f"Question {q['id']} has duplicate options: {opts}")
            if corr not in opts:
                raise AssertionError(f"Question {q['id']} answer {corr!r} missing from {opts}")
            for opt in opts:
                if (
                    any(opt.startswith(prefix) for prefix in BANNED_OPTION_PREFIXES)
                    or (opt.startswith("Wrong:") and "Right:" not in opt)
                    or "(unchanged)" in opt
                    or "keep as is" in opt
                ):
                    raise AssertionError(f"Question {q['id']} has placeholder distractor: {opt!r}")
        q_by_lesson[lid].append(q)

    dup_qids = [k for k, v in Counter(q_ids).items() if v > 1]
    if dup_qids:
        raise AssertionError(f"Duplicate question IDs: {dup_qids[:10]}")

    for ls in lessons:
        lid = ls["id"]
        for field in ("titleEn", "titleAr", "overviewEn", "overviewAr", "formEn", "formAr"):
            val = ls.get(field, "").strip()
            if not val:
                raise AssertionError(f"Lesson {lid} missing {field}")
            low = val.lower()
            for bad in FORBIDDEN_MARKERS:
                if bad.lower() in low:
                    raise AssertionError(f"Forbidden marker {bad!r} in {lid}.{field}")
        if len(ls.get("rules", [])) < 2:
            raise AssertionError(f"Lesson {lid} has < 2 rules")
        if len(ls.get("examples", [])) < 2:
            raise AssertionError(f"Lesson {lid} has < 2 examples")
        if len(ls.get("commonMistakesEn", [])) < 1 or len(ls.get("commonMistakesAr", [])) < 1:
            raise AssertionError(f"Lesson {lid} missing common mistakes")
        if len(q_by_lesson[lid]) < 5:
            raise AssertionError(f"Lesson {lid} has only {len(q_by_lesson[lid])} questions (< 5)")


def main() -> None:
    builders = [
        build_structural_1a,
        build_structural_1b,
        build_structural_1c_tenses,
        build_structural_1c_modals,
        build_verb_patterns,
        build_phrasal_verbs,
        build_structural_2a_passive_cond,
        build_structural_2a_speech_q,
        build_structural_2b,
        build_structural_2c,
        build_word_formation_and_linkers,
        build_prepositions_collocations,
        build_structural_2d_spell_style,
        build_confusing_errors,
        build_structural_2d_hist_exam,
    ]

    all_lessons: List[Dict[str, Any]] = []
    all_questions: List[Dict[str, Any]] = []

    for fn in builders:
        ls, qs = fn()
        all_lessons.extend(ls)
        all_questions.extend(qs)

    cat_order = {name: idx for idx, name in enumerate(EXPECTED_CATEGORIES)}
    all_lessons.sort(key=lambda x: cat_order.get(x["category"], 999))

    lesson_order = {ls["id"]: idx for idx, ls in enumerate(all_lessons)}
    all_questions.sort(key=lambda q: lesson_order.get(q["lessonId"], 999999))

    validate_pack(all_lessons, all_questions)

    root_dir = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    assets_dir = os.path.join(root_dir, "app", "src", "main", "assets")
    os.makedirs(assets_dir, exist_ok=True)

    lessons_path = os.path.join(assets_dir, "grammar_lessons.json.gz")
    questions_path = os.path.join(assets_dir, "grammar_questions.json.gz")

    lessons_bytes = json.dumps(all_lessons, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    questions_bytes = json.dumps(all_questions, ensure_ascii=False, separators=(",", ":")).encode("utf-8")

    with gzip.open(lessons_path, "wb", compresslevel=9) as f:
        f.write(lessons_bytes)
    with gzip.open(questions_path, "wb", compresslevel=9) as f:
        f.write(questions_bytes)

    cat_l_counts = Counter(ls["category"] for ls in all_lessons)
    cat_by_lid = {ls["id"]: ls["category"] for ls in all_lessons}
    cat_q_counts = Counter(cat_by_lid[q["lessonId"]] for q in all_questions)

    print(f"TOTAL LESSONS: {len(all_lessons)}")
    print(f"TOTAL QUESTIONS: {len(all_questions)}")
    print(f"lessons.json.gz: {os.path.getsize(lessons_path) / 1024:.1f} KB (raw {len(lessons_bytes) / 1024:.1f} KB)")
    print(f"questions.json.gz: {os.path.getsize(questions_path) / 1024:.1f} KB (raw {len(questions_bytes) / 1024:.1f} KB)")
    print("-" * 72)
    for idx, cat in enumerate(EXPECTED_CATEGORIES, start=1):
        print(f"{idx:2d}. {cat}: {cat_l_counts[cat]} lessons | {cat_q_counts[cat]} questions")


if __name__ == "__main__":
    main()
