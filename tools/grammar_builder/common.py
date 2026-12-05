"""Shared schema builders and validators for Almakhzanji 1000+ Grammar Curriculum."""

from typing import List, Dict, Any, Tuple, Optional


def rule(num: int, en: str, ar: str) -> Dict[str, Any]:
    return {"number": num, "descriptionEn": en, "descriptionAr": ar}


def ex(
    en: str,
    ar: str,
    highlight: str = "",
    is_correct: bool = True,
) -> Dict[str, Any]:
    return {
        "sentenceEn": en,
        "sentenceAr": ar,
        "translationEn": en,
        "translationAr": ar,
        "highlightWord": highlight or None,
        "audioUrl": None,
        "isCorrect": is_correct,
    }


def wp(
    word_en: str,
    word_ar: str,
    pattern_en: str,
    pattern_ar: str,
    ex_en: str,
    ex_ar: str,
) -> Dict[str, Any]:
    return {
        "wordEn": word_en,
        "wordAr": word_ar,
        "patternEn": pattern_en,
        "patternAr": pattern_ar,
        "exampleEn": ex_en,
        "exampleAr": ex_ar,
    }


def make_q(
    qid: str,
    lesson_id: str,
    qtype: str,
    prompt_en: str,
    prompt_ar: str,
    options: List[str],
    correct: str,
    exp_en: str,
    exp_ar: str,
    tag: str = "General",
) -> Dict[str, Any]:
    if options:
        if correct not in options:
            raise ValueError(f"Question {qid}: correct answer {correct!r} not in options {options!r}")
        if len(set(options)) != len(options):
            raise ValueError(f"Question {qid}: duplicate options in {options!r}")
    return {
        "id": qid,
        "lessonId": lesson_id,
        "questionType": qtype,
        "promptEn": prompt_en,
        "promptAr": prompt_ar,
        "options": options,
        "correctAnswer": correct,
        "explanationEn": exp_en,
        "explanationAr": exp_ar,
        "curriculumTag": tag,
    }


def make_lesson(
    lid: str,
    title_en: str,
    title_ar: str,
    category: str,
    level: str,
    curriculum: str,
    overview_en: str,
    overview_ar: str,
    form_en: str,
    form_ar: str,
    rules: List[Dict[str, Any]],
    examples: List[Dict[str, Any]],
    mistakes_en: List[str],
    mistakes_ar: List[str],
    watch_en: str = "",
    watch_ar: str = "",
    comp_en: str = "",
    comp_ar: str = "",
    ar_vs_en_en: str = "",
    ar_vs_en_ar: str = "",
    word_list: Optional[List[Dict[str, Any]]] = None,
    aliases_en: Optional[List[str]] = None,
    aliases_ar: Optional[List[str]] = None,
) -> Dict[str, Any]:
    return {
        "id": lid,
        "titleEn": title_en,
        "titleAr": title_ar,
        "category": category,
        "level": level,
        "curriculum": curriculum,
        "overviewEn": overview_en,
        "overviewAr": overview_ar,
        "formEn": form_en,
        "formAr": form_ar,
        "rules": rules,
        "examples": examples,
        "comparisonNotesEn": comp_en,
        "comparisonNotesAr": comp_ar,
        "commonMistakesEn": mistakes_en,
        "commonMistakesAr": mistakes_ar,
        "watchOutEn": watch_en,
        "watchOutAr": watch_ar,
        "arabicVsEnglishEn": ar_vs_en_en,
        "arabicVsEnglishAr": ar_vs_en_ar,
        "wordList": word_list or [],
        "aliasesEn": aliases_en or [title_en.lower()],
        "aliasesAr": aliases_ar or [title_ar],
    }


def _dedup_options(opts: List[str], correct: str) -> List[str]:
    out: List[str] = []
    for o in opts:
        s = o.strip()
        if s and s not in out:
            out.append(s)
    if correct not in out:
        out.insert(0, correct)
    return out


def make_topic(
    lid: str,
    category: str,
    level: str,
    curriculum: str,
    title_en: str,
    title_ar: str,
    overview_en: str,
    overview_ar: str,
    form_en: str,
    form_ar: str,
    rules_list: List[Tuple[str, str]],
    examples_list: List[Tuple[str, str, str]],
    wrong_ex: str,
    right_ex: str,
    mistake_note_en: str,
    mistake_note_ar: str,
    ar_vs_en_en: str,
    ar_vs_en_ar: str,
    q_specs: List[Tuple[str, str, str, List[str], str, str, str]],
    # q_specs items: (qtype, prompt_en, prompt_ar, options, correct, exp_en, exp_ar)
    comp_en: str = "",
    comp_ar: str = "",
    watch_en: str = "",
    watch_ar: str = "",
    word_list: Optional[List[Dict[str, Any]]] = None,
    aliases_en: Optional[List[str]] = None,
    aliases_ar: Optional[List[str]] = None,
) -> Tuple[Dict[str, Any], List[Dict[str, Any]]]:
    rules = [rule(i + 1, r_en, r_ar) for i, (r_en, r_ar) in enumerate(rules_list)]
    examples = [ex(e_en, e_ar, hl) for e_en, e_ar, hl in examples_list]
    lesson = make_lesson(
        lid=lid,
        title_en=title_en,
        title_ar=title_ar,
        category=category,
        level=level,
        curriculum=curriculum,
        overview_en=overview_en,
        overview_ar=overview_ar,
        form_en=form_en,
        form_ar=form_ar,
        rules=rules,
        examples=examples,
        mistakes_en=[f"Wrong: {wrong_ex} -> Correct: {right_ex} ({mistake_note_en})"],
        mistakes_ar=[f"خطأ: {wrong_ex} -> الصحيح: {right_ex} ({mistake_note_ar})"],
        watch_en=watch_en or mistake_note_en,
        watch_ar=watch_ar or mistake_note_ar,
        comp_en=comp_en,
        comp_ar=comp_ar,
        ar_vs_en_en=ar_vs_en_en,
        ar_vs_en_ar=ar_vs_en_ar,
        word_list=word_list or [],
        aliases_en=aliases_en or [title_en.lower()],
        aliases_ar=aliases_ar or [title_ar],
    )
    qs: List[Dict[str, Any]] = []
    for idx, (qtype, pe, pa, opts, corr, ee, ea) in enumerate(q_specs, start=1):
        clean_opts = _dedup_options(opts, corr) if opts else []
        qs.append(
            make_q(
                qid=f"q_{lid}_{idx}",
                lesson_id=lid,
                qtype=qtype,
                prompt_en=pe,
                prompt_ar=pa,
                options=clean_opts,
                correct=corr,
                exp_en=ee,
                exp_ar=ea,
                tag=curriculum,
            )
        )
    return lesson, qs


def make_verb_pattern_pack(
    verb: str,
    ar_meaning: str,
    pattern_type: str,
    level: str,
    curriculum: str,
    form_en: str,
    form_ar: str,
    ex1: Tuple[str, str],
    ex2: Tuple[str, str],
    ex3: Tuple[str, str],
    wrong_ex: str,
    right_ex: str,
    q_prompts: List[Tuple[str, str, List[str], str, str, str]],
    extra_note_en: str = "",
    extra_note_ar: str = "",
) -> Tuple[Dict[str, Any], List[Dict[str, Any]]]:
    lid = f"vp_{verb.replace(' ', '_').replace('/', '_')}"
    cat = "Verb patterns (gerunds, infinitives, take-objects)"
    if pattern_type == "gerund":
        title_en = f"Verb Pattern: {verb} + -ing"
        title_ar = f"نمط الفعل: {verb} ({ar_meaning}) + فعل ينتهي بـ ing"
        ov_en = f"The verb '{verb}' ({ar_meaning}) is followed directly by a gerund (-ing form), never by a to-infinitive."
        ov_ar = f"يتبع الفعل '{verb}' بمعنى ({ar_meaning}) مصدر ينتهي بـ ing مباشرة، ولا يتبعه أبداً (to + المصدر)."
        rules = [
            rule(1, f"Use '{verb} + verb-ing' for the action that follows.", f"استخدم '{verb}' متبوعاً بـ (verb-ing) دائماً."),
            rule(2, f"Negate the gerund with 'not' before -ing: '{verb} + not + verb-ing'.", f"لنفي الفعل التالي نضع not قبل الـ ing مباشرة: {verb} not ...ing."),
        ]
        ar_en = f"Arabic often uses 'أن + المضارع' after {ar_meaning}, whereas English requires a gerund (-ing) after '{verb}'."
        ar_ar = f"في العربية نستخدم غالباً 'أن + الفعل' بعد ({ar_meaning})، أما في الإنجليزية فيلزم استخدام (-ing) بعد '{verb}'."
    elif pattern_type == "to_inf":
        title_en = f"Verb Pattern: {verb} + to-infinitive"
        title_ar = f"نمط الفعل: {verb} ({ar_meaning}) + to والمصدر"
        ov_en = f"The verb '{verb}' ({ar_meaning}) takes a to-infinitive (to + base verb) rather than a gerund."
        ov_ar = f"يتبع الفعل '{verb}' بمعنى ({ar_meaning}) صيغة (to + الفعل المجرد) وليس صيغة (ing)."
        rules = [
            rule(1, f"Always use '{verb} + to + V1'.", f"استخدم دائماً '{verb} + to + المصدر'."),
            rule(2, f"Negative form: '{verb} + not to + V1'.", f"صيغة النفي: '{verb} + not to + المصدر'."),
        ]
        ar_en = f"Matches Arabic 'أن + المضارع' cleanly: '{verb} to' corresponds to ({ar_meaning} أن)."
        ar_ar = f"يتطابق مع التركيب العربي 'أن + المضارع' حيث يقابل '{verb} to' عبارة ({ar_meaning} أن)."
    elif pattern_type == "obj_to_inf":
        title_en = f"Verb Pattern: {verb} + object + to-infinitive"
        title_ar = f"نمط الفعل: {verb} ({ar_meaning}) + مفعول + to والمصدر"
        ov_en = f"'{verb}' ({ar_meaning}) requires an object (person/thing) before the to-infinitive in active sentences."
        ov_ar = f"يتطلب الفعل '{verb}' بمعنى ({ar_meaning}) وجود مفعول به قبل (to + المصدر) في صيغة المبني للمعلوم."
        rules = [
            rule(1, f"Active structure: {verb} + someone/something + to + V1.", f"المبني للمعلوم: {verb} + مفعول + to + المصدر."),
            rule(2, f"Passive structure: someone is {verb}ed/past-participle + to + V1.", f"في المبني للمجهول يُتبع نائب الفاعل بـ (to + المصدر) مباشرة."),
        ]
        ar_en = f"Do not drop the object after '{verb}' or insert 'that' with a bare verb when telling someone to act."
        ar_ar = f"لا تحذف المفعول بعد '{verb}' ولا تضع جملة كاملة إذا أردت التعبير عن توجيه شخص لفعل ما."
    elif pattern_type == "prep_gerund":
        title_en = f"Verb Pattern: {verb} + -ing (Preposition + Gerund)"
        title_ar = f"نمط الفعل بحرف الجر: {verb} ({ar_meaning}) + ing"
        ov_en = f"The verb expression '{verb}' ({ar_meaning}) ends with a preposition, so any following verb must take -ing."
        ov_ar = f"ينتهي التعبير '{verb}' بمعنى ({ar_meaning}) بحرف جر، لذا يجب أن يأتي الفعل بعده بصيغة (-ing) أو اسم."
        rules = [
            rule(1, f"After any preposition in '{verb}', use a noun or verb-ing.", f"بعد حرف الجر في '{verb}' نستخدم اسماً أو فعلاً ينتهي بـ ing."),
            rule(2, "Even when ending in 'to', it is a preposition here, not an infinitive marker.", "حتى لو انتهى التركيب بـ to هنا، فهي حرف جر وليست أداة مصدر."),
        ]
        ar_en = f"Arabic speakers frequently write V1 after 'to' by mistake; remember '{verb}' treats the preposition like any noun slot."
        ar_ar = f"يخطئ كثير من المتعلمين بوضع المصدر المجرد بعد to، لكن في '{verb}' تُعامل كحرف جر يتبعه ing."
    else:
        title_en = f"Verb Pattern: {verb} + -ing vs to-infinitive"
        title_ar = f"الفرق في المعنى: {verb} ({ar_meaning}) مع ing و مع to"
        ov_en = f"'{verb}' ({ar_meaning}) can take either -ing or to + V1, with a clear shift in meaning."
        ov_ar = f"يقبل الفعل '{verb}' بمعنى ({ar_meaning}) كلاً من (-ing) و(to + المصدر) ولكن باختلاف واضح في المعنى."
        rules = [
            rule(1, f"'{verb} + -ing' refers to an existing experience, habit, or past event.", f"'{verb} + -ing' يشير غالباً لتجربة قائمة أو حدث سابق."),
            rule(2, f"'{verb} + to + V1' refers to an intention, duty, attempt, or subsequent purpose.", f"'{verb} + to + المصدر' يشير لنية أو مهمة أو هدف لاحق."),
        ]
        ar_en = extra_note_en or f"Pay close attention to context before choosing between -ing and to-infinitive with '{verb}'."
        ar_ar = extra_note_ar or f"انتبه للسياق الزمني والغرضي قبل اختيار (-ing) أو (to) مع '{verb}'."

    lesson = make_lesson(
        lid=lid,
        title_en=title_en,
        title_ar=title_ar,
        category=cat,
        level=level,
        curriculum=curriculum,
        overview_en=ov_en,
        overview_ar=ov_ar,
        form_en=form_en,
        form_ar=form_ar,
        rules=rules,
        examples=[
            ex(ex1[0], ex1[1], verb),
            ex(ex2[0], ex2[1], verb),
            ex(ex3[0], ex3[1], verb),
        ],
        mistakes_en=[f"Wrong: {wrong_ex} -> Correct: {right_ex}"],
        mistakes_ar=[f"خطأ: {wrong_ex} -> الصحيح: {right_ex}"],
        watch_en=extra_note_en,
        watch_ar=extra_note_ar,
        ar_vs_en_en=ar_en,
        ar_vs_en_ar=ar_ar,
        word_list=[wp(verb, ar_meaning, form_en, form_ar, ex1[0], ex1[1])],
        aliases_en=[verb, title_en.lower(), f"{verb} pattern"],
        aliases_ar=[ar_meaning, title_ar, f"نمط {verb}"],
    )
    questions = []
    for idx, (pe, pa, opts, corr, ee, ea) in enumerate(q_prompts, start=1):
        qtype = "ErrorSpotting" if "incorrect" in pe.lower() or "error" in pe.lower() else ("MCQ" if opts else "FillIn")
        questions.append(make_q(f"q_{lid}_{idx}", lid, qtype, pe, pa, opts, corr, ee, ea, curriculum))
    return lesson, questions


_CLEAN_CORRECT_SENTENCES = [
    "She completed her assignment before the deadline.",
    "They reviewed the grammar rules carefully together.",
    "The students practiced accurate sentence structure in class.",
]

_SYNTACTIC_CORRUPTIONS = [
    (" is ", " are "),
    (" are ", " is "),
    (" was ", " were "),
    (" were ", " was "),
    (" has ", " have "),
    (" have ", " has "),
    (" does ", " do "),
    (" doesn't ", " don't "),
    (" don't ", " doesn't "),
    (" to ", " for "),
    (" in ", " on "),
    (" on ", " at "),
    (" at ", " in "),
    (" for ", " since "),
    (" will ", " would "),
    (" a ", " an "),
    (" an ", " a "),
    (" who ", " which "),
    (" which ", " who "),
    (" much ", " many "),
    (" many ", " much "),
]

_FALLBACK_GRAMMAR_DISTRACTORS = [
    "Always omit the auxiliary verb before the subject",
    "Place plural endings on uncountable abstract nouns",
    "Combine 'did' directly with a past tense verb form",
    "Insert a redundant object pronoun at the end of relative clauses",
]


def _fill_blank_variant(blank_s: str, token: str) -> str:
    if not blank_s or not token:
        return ""
    for marker in ("____", "___"):
        if marker in blank_s:
            return blank_s.replace(marker, token, 1).strip()
    return ""


def build_correct_err_options(w_ex: str, e1: str, e2: str, r_ex: str) -> List[str]:
    err_opts: List[str] = []
    for c in (w_ex, e1, e2, r_ex):
        s = (c or "").strip()
        if s and s not in err_opts:
            err_opts.append(s)
    for filler in _CLEAN_CORRECT_SENTENCES:
        if len(err_opts) >= 4:
            break
        if filler not in err_opts:
            err_opts.append(filler)
    return err_opts[:4]


def build_wrong_distractor_options(
    correct_s: str,
    w_ex: str,
    blank_s: str = "",
    wrong_choices: Optional[List[str]] = None,
) -> List[str]:
    out: List[str] = []
    for base in (correct_s, w_ex):
        s = (base or "").strip()
        if s and s not in out:
            out.append(s)

    if blank_s and wrong_choices:
        for ch in wrong_choices:
            if len(out) >= 4:
                break
            filled = _fill_blank_variant(blank_s, (ch or "").strip())
            if filled and filled != correct_s and filled not in out:
                out.append(filled)

    seed = (w_ex or correct_s or "").strip()
    for src, dst in _SYNTACTIC_CORRUPTIONS:
        if len(out) >= 4:
            break
        if src in seed:
            mutated = seed.replace(src, dst, 1).strip()
            if mutated and mutated != correct_s and mutated not in out:
                out.append(mutated)

    for seed_alt in (correct_s, w_ex):
        if len(out) >= 4:
            break
        text = (seed_alt or "").strip()
        for src, dst in _SYNTACTIC_CORRUPTIONS:
            if len(out) >= 4:
                break
            if src in text:
                mutated = text.replace(src, dst, 1).strip()
                if mutated and mutated != correct_s and mutated not in out:
                    out.append(mutated)

    for fb in _FALLBACK_GRAMMAR_DISTRACTORS:
        if len(out) >= 4:
            break
        if fb != correct_s and fb not in out:
            out.append(fb)

    return out[:4]


def build_from_compact_specs(
    specs: List[Tuple],
    ar_note_en_default: str,
    ar_note_ar_default: str,
    extra_alias_ar: str,
) -> Tuple[List[Dict[str, Any]], List[Dict[str, Any]]]:
    """
    Each tuple in specs has 21 items:
    (lid, cat, lvl, curr, t_en, t_ar, f_en, f_ar, e1, e1a, e2, e2a, w_ex, r_ex, note_en, note_ar, blank_s, ans, d1, d2, d3)
    """
    lessons: List[Dict[str, Any]] = []
    questions: List[Dict[str, Any]] = []
    for spec in specs:
        (lid, cat, lvl, curr, t_en, t_ar, f_en, f_ar, e1, e1a, e2, e2a, w_ex, r_ex, n_en, n_ar, blank_s, ans, d1, d2, d3) = spec
        ov_en = f"{t_en}: {f_en}."
        ov_ar = f"{t_ar}: {f_ar}"
        rules_l = [
            (f"Structure & rule: {f_en}.", f"القاعدة والتركيب: {f_ar}"),
            (f"Key note: {n_en}", f"ملاحظة هامة: {n_ar}"),
        ]
        err_opts = build_correct_err_options(w_ex, e1, e2, r_ex)
        q3_opts = build_wrong_distractor_options(e1, w_ex, blank_s, [d1, d2, d3])
        q5_opts = build_wrong_distractor_options(r_ex, w_ex, blank_s, [d2, d3, d1])
        q_specs = [
            ("FillIn", f"Choose the correct option: {blank_s}", f"اختر الإجابة الصحيحة لإكمال الجملة ({t_ar}):",
             [ans, d1, d2, d3], ans,
             f"'{ans}' fits the rule: {f_en}.",
             f"الإجابة الصحيحة هي '{ans}': {f_ar}"),
            ("ErrorSpotting", "Which sentence contains a grammatical error?", "أي جملة تحتوي على خطأ نحوي؟",
             err_opts, w_ex,
             f"Correction: '{r_ex}'. {n_en}",
             f"التصحيح: '{r_ex}'. {n_ar}"),
            ("MCQ", f"Which sentence correctly applies '{t_en}'?", f"أي جملة تطبق '{t_ar}' بدقة؟",
             q3_opts, e1, ov_en, ov_ar),
            ("MCQ", f"Identify the accurate grammar formula for {t_en}:", f"اختر الصيغة النحوية الصحيحة لـ ({t_ar}):",
             [f_en, "Omit main verbs after subjects", "Always mix past and future forms randomly", "Ignore singular/plural agreement"],
             f_en, ov_en, ov_ar),
            ("MCQ", f"Select the corrected version of '{w_ex}':", f"اختر التصحيح السليم للجملة '{w_ex}':",
             q5_opts, r_ex, n_en, n_ar),
        ]
        ls_item, qs_item = make_topic(
            lid=lid, category=cat, level=lvl, curriculum=curr,
            title_en=t_en, title_ar=t_ar, overview_en=ov_en, overview_ar=ov_ar,
            form_en=f_en, form_ar=f_ar, rules_list=rules_l,
            examples_list=[(e1, e1a, ans.split()[0] if ans else ""), (e2, e2a, ans.split()[0] if ans else "")],
            wrong_ex=w_ex, right_ex=r_ex, mistake_note_en=n_en, mistake_note_ar=n_ar,
            ar_vs_en_en=ar_note_en_default, ar_vs_en_ar=ar_note_ar_default,
            q_specs=q_specs,
            word_list=[wp(t_en, t_ar, f_en, f_ar, e1, e1a)],
            aliases_en=[t_en.lower(), ans.lower()],
            aliases_ar=[t_ar, extra_alias_ar],
        )
        lessons.append(ls_item)
        questions.extend(qs_item)
    return lessons, questions
