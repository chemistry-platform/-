import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import build_dictionary_pack as bdp


class _FakeArgosModel:
    def __init__(self, table):
        self.table = table

    def translate(self, text: str) -> str:
        return self.table.get(text, "")


class TestBuildDictionaryPack(unittest.TestCase):

    def test_resolve_inflected_phrasal_base_covers_all_leak_examples(self):
        cases = {
            "divided up": "divide up",
            "shared out": "share out",
            "taken up": "take up",
            "heated up": "heat up",
            "taken with": "take with",
            "taken for granted": "take for granted",
            "played out": "play out",
            "going away": "go away",
            "digging up": "dig up",
            "running away": "run away",
            "eats with": "eat with",
            "eats away": "eat away",
            "went off": "go off",
            "fell apart": "fall apart",
            "broke down": "break down",
        }
        known_bases = set(cases.values())
        for inflected, expected_base in cases.items():
            is_infl, resolved, _lbl = bdp.resolve_inflected_phrasal_base(
                inflected, known_base_phrases=known_bases
            )
            self.assertTrue(is_infl, f"Expected {inflected} to be detected as inflected")
            self.assertEqual(resolved, expected_base, f"Expected {inflected} -> {expected_base}, got {resolved}")

    def test_base_phrasal_verbs_are_not_marked_inflected(self):
        bases = ["divide up", "take up", "take for granted", "go away", "run away", "eat up", "put on"]
        known_bases = set(bases)
        for phrase in bases:
            is_infl, resolved, _lbl = bdp.resolve_inflected_phrasal_base(
                phrase, known_base_phrases=known_bases
            )
            self.assertFalse(is_infl, f"Base phrase {phrase} should not resolve as inflected ({resolved})")

    def test_selective_diacritizer_respects_ambiguous_skeletons(self):
        for skel in ("مر", "علم", "كتب", "ملك", "درس", "شعر", "كان", "فعل", "بيت", "ماء"):
            self.assertIn(skel, bdp.AMBIGUOUS_AR_SKELETONS)
            self.assertEqual(bdp.selective_diacritize_arabic(skel), skel)

        # No accidental ambiguous keys left inside UNAMBIGUOUS_AR_WORDS (aside from explicit hamza)
        for key in bdp.UNAMBIGUOUS_AR_WORDS:
            if key in bdp.EXPLICIT_HAMZA_UNAMBIGUOUS:
                continue
            nk = bdp.normalize_arabic_key(key)
            self.assertNotIn(nk, bdp.AMBIGUOUS_AR_SKELETONS, f"Overlap found for {key} -> {nk}")

        # Explicit-hamza disambiguation works safely while bare skeleton remains untouched
        self.assertEqual(bdp.selective_diacritize_arabic("كأن"), "كَأَنَّ")
        self.assertEqual(bdp.selective_diacritize_arabic("سؤال"), "سُؤَال")

        # Unambiguous words get vocalized safely; words ending in -ية without pattern do NOT get wrong shadda
        self.assertNotEqual(bdp.selective_diacritize_arabic("استخدام"), "استخدام")
        self.assertTrue(bdp.has_diacritics(bdp.selective_diacritize_arabic("استخدام")))
        self.assertTrue(bdp.has_diacritics(bdp.selective_diacritize_arabic("تطوير")))
        self.assertTrue(bdp.has_diacritics(bdp.selective_diacritize_arabic("مكتبة")))
        self.assertEqual(bdp.selective_diacritize_arabic("كراهية"), "كراهية")

    def test_extract_kaikki_ar_canonical_and_inflections(self):
        entry1 = {
            "word": "كتب",
            "pos": "verb",
            "forms": [
                {"form": "كَتَبَ", "tags": ["canonical"]},
                {"form": "يَكْتُبُ", "tags": ["imperfect"]},
                {"form": "اُكْتُبْ", "tags": ["imperative"]},
                {"form": "kataba", "tags": ["romanization"]},
            ],
        }
        canonical1, inflections1 = bdp._extract_kaikki_ar_canonical_and_inflections(entry1, "كتب")
        self.assertEqual(canonical1, "كَتَبَ")
        forms1 = [f for f, _ in inflections1]
        self.assertIn("يَكْتُبُ", forms1)
        self.assertIn("اُكْتُبْ", forms1)
        self.assertNotIn("kataba", forms1)

        entry2 = {
            "word": "مدرسة",
            "pos": "noun",
            "head_templates": [{"args": {"1": "مَدْرَسَة"}}],
            "forms": [{"form": "مَدَارِس", "tags": ["plural"]}],
        }
        canonical2, inflections2 = bdp._extract_kaikki_ar_canonical_and_inflections(entry2, "مدرسة")
        self.assertEqual(canonical2, "مَدْرَسَة")
        self.assertIn(("مَدَارِس", "plural"), inflections2)

    def test_extract_arabic_glosses_prefers_vocalized_alt_and_sense_translations(self):
        entry = {
            "word": "book",
            "translations": [
                {"code": "ar", "word": "كتاب", "alt": "كِتَاب", "sense": "bound pages"},
            ],
            "senses": [
                {
                    "glosses": ["To reserve in advance."],
                    "translations": [
                        {"code": "ar", "word": "يحجز"},
                        {"code": "ar", "word": "يَحْجِزُ"},
                    ],
                }
            ],
        }
        by_sense = bdp.extract_arabic_glosses(entry)
        self.assertIn("كِتَاب", by_sense["bound pages"])
        self.assertEqual(by_sense["to reserve in advance."], ["يَحْجِزُ"])

    def test_round_trip_translator_verification_rejects_bad_echo_and_accepts_good_pair(self):
        tr = bdp.LocalRoundTripTranslator(enable_mt=False)
        tr.available = True
        tr.en_to_ar = _FakeArgosModel({
            "A large fierce cat": "قطة كبيرة شرسة",
            "A small rodent": "شيء غير معروف",
            "To run fast": "To run fast",
        })
        tr.ar_to_en = _FakeArgosModel({
            "قطة كبيرة شرسة": "A big fierce cat",
            "شيء غير معروف": "unrelated text here",
            "To run fast": "To run fast",
        })

        self.assertEqual(tr.translate_definition_verified("A large fierce cat"), "قطة كبيرة شرسة")
        self.assertEqual(tr.translate_definition_verified("A small rodent"), "")
        self.assertEqual(tr.translate_definition_verified("To run fast"), "")

        self.assertTrue(bdp.LocalRoundTripTranslator.verify_round_trip(
            "A large fierce cat", "قطة كبيرة شرسة", "A big fierce cat"
        ))
        self.assertFalse(bdp.LocalRoundTripTranslator.verify_round_trip(
            "A small rodent", "شيء غير معروف", "unrelated text here"
        ))
        self.assertFalse(bdp.LocalRoundTripTranslator.verify_round_trip(
            "To run fast", "To run fast", "To run fast"
        ))

    def test_fixture_gate_and_plain_diagnostics_output(self):
        import contextlib
        import io

        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            report = bdp.run_fixture_verification()
        log_out = buf.getvalue()

        self.assertTrue(report["passed"], f"Fixture gate failed: {report}")
        self.assertGreaterEqual(report["senses_with_arabic_pct"], 90.0)
        self.assertEqual(report["top10k_first3_arabic_pct"], 100.0)
        self.assertEqual(report["idioms_complete_pct"], 100.0)
        self.assertEqual(report["noise_idiom_leaks"], 0)
        self.assertEqual(report["inflected_idiom_leaks"], 0)
        self.assertEqual(report["ambiguous_skeletons_diacritized_pct"], 100.0)
        self.assertGreaterEqual(report["diacritized_top10k_pct"], 80.0)
        self.assertGreaterEqual(report["diacritized_reverse_pct"], 60.0)
        self.assertEqual(report["missing_golden_idioms"], [])
        self.assertGreaterEqual(report["useful_phrases_count"], 4)

        for gate in report["gates"]:
            expected_status = "PASS" if gate["passed"] else "FAIL"
            expected_line = f"[gate] {gate['name']} | value={gate['value']} | threshold={gate['threshold']} | {expected_status}"
            self.assertIn(expected_line, log_out)

    def test_bidi_isolation_and_idiom_filters(self):
        isolated = bdp.isolate_bidi_latin("مسافات A, C, E, G بنسبة 50% في HTML")
        self.assertIn("\u2068A\u2069", isolated)
        self.assertIn("\u206850%\u2069", isolated)
        self.assertIn("\u2068HTML\u2069", isolated)
        # Idempotent
        self.assertEqual(bdp.isolate_bidi_latin(isolated), isolated)

        self.assertTrue(bdp.is_noise_or_mnemonic_idiom("all cows eat grass"))
        self.assertTrue(bdp.is_noise_or_mnemonic_idiom("Leopards Eating People's Faces Party"))
        self.assertFalse(bdp.is_noise_or_mnemonic_idiom("eat like a horse"))
        self.assertTrue(bdp.is_useful_conversational_phrase("I don't eat beef"))
        self.assertTrue(bdp.is_useful_conversational_phrase("I don't eat pork"))
        self.assertFalse(bdp.is_useful_conversational_phrase("eat one's words"))

        tr = bdp.LocalRoundTripTranslator(enable_mt=False)
        self.assertEqual(
            tr.translate_definition_verified("pitch", domain_hint="music"),
            bdp.DOMAIN_GLOSSARY["music"]["pitch"],
        )

    def test_ambiguous_gate_threshold_97_pass_and_fail(self):
        # Use fixture output pack baseline and vary synthetic ambiguous skeletons around 97.0%
        import tempfile
        with tempfile.NamedTemporaryFile(suffix=".json.gz", delete=False) as tf:
            pack_path = tf.name
        try:
            base_report = bdp.run_fixture_verification(out_pack_path=pack_path)
            self.assertTrue(base_report["passed"])
        finally:
            if os.path.exists(pack_path):
                os.remove(pack_path)

        # Evaluate directly with synthetic 100-form ambiguous distribution:
        # 97.0% passes gate; 96.0% fails gate without weakening threshold.
        def _eval_with_ambig_pct(voc_forms_ok: int, unvoc_forms_bad: int) -> dict:
            words_map = {
                v: {
                    "word": v, "lang": "en", "rank": i + 1,
                    "senses": [{"pos": "verb", "def": f"to {v}", "ar": "يَفْعَلُ", "examples": [f"I {v} well."]}],
                }
                for i, v in enumerate(bdp.GOLDEN_VERBS_30)
            }
            for gv in bdp.GOLDEN_18_VERBS:
                c_meta = bdp.CURATED_CORE_WORDS[gv]
                words_map[gv] = {
                    "word": gv,
                    "lang": "en",
                    "rank": words_map.get(gv, {}).get("rank", 40),
                    "forms": [dict(f) for f in (c_meta.get("forms") or [])],
                    "senses": [dict(s) for s in (c_meta.get("senses") or [])],
                }
            words_map["human"] = {
                "word": "human",
                "lang": "en",
                "rank": 120,
                "forms": [{"form": "humans", "label": "Plural"}],
                "senses": [dict(s) for s in bdp.CURATED_CORE_WORDS["human"]["senses"]],
                "relatedTerms": [dict(rt) for rt in bdp.CURATED_RELATED_TERMS["human"]],
            }
            words_map["because"] = {
                "word": "because", "lang": "en", "rank": 50,
                "senses": [{"pos": "conjunction", "def": "for the reason that", "ar": "لِأَنَّ"}],
                "colloquialArabic": [
                    {"dialect": "egyptian", "arabic": "عَلَشَان", "arabicNormalized": "علشان", "glossEn": "because", "msaEquivalent": "لِأَنَّ", "exampleAr": "", "exampleEn": "", "partOfSpeech": "conj", "source": "s"},
                ],
            }
            words_map["want"]["informalSlang"] = [
                {"term": "wanna", "arabicMeaning": "عَايِز", "registerLabel": "colloquial", "partOfSpeech": "verb", "exampleEn": "I wanna go", "exampleAr": "عَايِز أَرُوح"}
            ]
            idioms_map = {
                ph: {"phrase": ph, "def": "d", "defAr": "تَعْرِيفٌ وَاضِحٌ", "ar": "تَعْبِيرٌ شَائِعٌ", "ex": "This is a real sentence.", "exAr": "هَذِهِ جُمْلَةٌ حَقِيقِيَّةٌ.", "cat": "IDIOM", "rank": 10}
                for ph in bdp.GOLDEN_15_IDIOMS
            }
            from collections import defaultdict
            compounds_list = bdp.build_compounds_and_link_components(words_map, defaultdict(dict))
            rev = [
                {"ar": "مر", "voc": "مُرّ", "matches": [{"en": "bitter", "pos": "adj", "def": "bitter", "rank": 50, "src": "c"}]},
                {"ar": "مر", "voc": "مَرَّ", "matches": [{"en": "pass", "pos": "verb", "def": "pass", "rank": 60, "src": "c"}]},
                {"ar": "مر", "voc": "مَرّ", "matches": [{"en": "passage", "pos": "noun", "def": "passage", "rank": 70, "src": "c"}]},
                {"ar": "عشان", "voc": "عَشَان", "matches": [{"en": "because", "pos": "conj", "def": "because", "rank": 80, "src": "c"}]},
                {"ar": "دلوقتي", "voc": "دِلْوَقْتِي", "matches": [{"en": "now", "pos": "adv", "def": "now", "rank": 81, "src": "c"}]},
                {"ar": "ازيك", "voc": "إِزَّيَّك", "matches": [{"en": "how", "pos": "phr", "def": "how", "rank": 82, "src": "c"}]},
            ]
            # Construct ambiguous skeletons: remaining vocalized budget on top of "مر" (3 vocalized forms)
            rem_voc = voc_forms_ok - 3
            idx = 0
            for _ in range(unvoc_forms_bad):
                sk = f"تست{idx}"
                rev.append({"ar": sk, "voc": f"تَسْت{idx}", "matches": [{"en": f"w{idx}a", "pos": "noun", "def": "a", "rank": 900 + idx, "src": "w"}]})
                rev.append({
                    "ar": sk, "voc": sk, "status": "ambiguous_unresolved",
                    "candidates": [{"voc": f"تَسْت{idx}", "matches": [{"en": f"w{idx}a", "pos": "noun", "def": "a", "rank": 900 + idx, "src": "w"}]}],
                    "matches": [{"en": f"w{idx}b", "pos": "noun", "def": "b", "rank": 900 + idx, "src": "o"}],
                })
                rem_voc -= 1
                idx += 1
            if rem_voc % 2 == 1 and rem_voc >= 3:
                sk = f"تست{idx}"
                rev.append({"ar": sk, "voc": f"تَسْت{idx}", "matches": [{"en": f"w{idx}a", "pos": "noun", "def": "a", "rank": 900 + idx, "src": "w"}]})
                rev.append({"ar": sk, "voc": f"تُسْت{idx}", "matches": [{"en": f"w{idx}b", "pos": "verb", "def": "b", "rank": 900 + idx, "src": "w"}]})
                rev.append({"ar": sk, "voc": f"تِسْت{idx}", "matches": [{"en": f"w{idx}c", "pos": "adj", "def": "c", "rank": 900 + idx, "src": "w"}]})
                rem_voc -= 3
                idx += 1
            while rem_voc >= 2:
                sk = f"تست{idx}"
                rev.append({"ar": sk, "voc": f"تَسْت{idx}", "matches": [{"en": f"w{idx}a", "pos": "noun", "def": "a", "rank": 900 + idx, "src": "w"}]})
                rev.append({"ar": sk, "voc": f"تُسْت{idx}", "matches": [{"en": f"w{idx}b", "pos": "verb", "def": "b", "rank": 900 + idx, "src": "w"}]})
                rem_voc -= 2
                idx += 1
            return bdp.evaluate_pack_quality_gates(words_map, idioms_map, rev, compressed_bytes=1024, compounds_list=compounds_list)

        pass_rep = _eval_with_ambig_pct(voc_forms_ok=97, unvoc_forms_bad=3)  # 97/100 = 97.0%
        self.assertEqual(pass_rep["ambiguous_skeletons_diacritized_pct"], 97.0)
        self.assertTrue(pass_rep["passed"], f"Expected 97.0% to pass: {pass_rep}")

        fail_rep = _eval_with_ambig_pct(voc_forms_ok=96, unvoc_forms_bad=4)  # 96/100 = 96.0%
        self.assertEqual(fail_rep["ambiguous_skeletons_diacritized_pct"], 96.0)
        self.assertFalse(fail_rep["passed"])
        failed_names = [g["name"] for g in fail_rep["gates"] if not g["passed"]]
        self.assertIn("ambiguous_skeletons_diacritized_pct", failed_names)

    def test_ambiguous_unresolved_grouping_and_safe_disambiguation(self):
        from collections import defaultdict
        words_map = {}
        idioms_map = {}
        reverse_ar = defaultdict(dict)
        voc_gloss_profiles = defaultdict(lambda: {"pos": set(), "tokens": set(), "pairs": set()})

        # Ambiguous skeleton "علم" with two distinct vocalized forms: عِلْم (science) & عَلَم (flag)
        reverse_ar[("علم", "عِلْم")]["science"] = {
            "en": "science", "pos": "noun", "def": "systematic knowledge", "rank": 200, "src": "wiktionary"
        }
        reverse_ar[("علم", "عَلَم")]["flag"] = {
            "en": "flag", "pos": "noun", "def": "banner of a country", "rank": 250, "src": "wiktionary"
        }
        # 1) Unvocalized match with NO reliable source clue -> MUST become ambiguous_unresolved, NOT guessed
        reverse_ar[("علم", "علم")]["unmatched_concept"] = {
            "en": "unmatched_concept", "pos": "noun", "def": "unrelated enigmatic term", "rank": 410, "src": "omwn"
        }
        # 2) Unvocalized match with safe cross-POS + gloss clue ("adj" vs "adjective") -> MUST resolve safely
        reverse_ar[("بارد", "بَارِد")]["cool"] = {
            "en": "cool", "pos": "adj", "def": "moderately cold temperature", "rank": 300, "src": "wiktionary"
        }
        bdp._record_voc_profile(voc_gloss_profiles, "بَارِد", "adj", "moderately cold temperature", "cool")
        reverse_ar[("بارد", "بارد")]["chilly"] = {
            "en": "chilly", "pos": "adjective", "def": "moderately cold temperature in air", "rank": 310, "src": "omwn"
        }
        # 3) Non-ambiguous noun with nominal tanween duplicate (مَكْتَبَة vs مَكْتَبَةٌ) -> MUST collapse cleanly
        reverse_ar[("مكتبه", "مَكْتَبَة")]["bookstore"] = {
            "en": "bookstore", "pos": "noun", "def": "shop selling books", "rank": 500, "src": "colloquial_egyptian"
        }
        bdp._record_voc_profile(voc_gloss_profiles, "مَكْتَبَةٌ", "noun", "library or bookstore", "library")
        reverse_ar[("مكتبه", "مكتبة")]["library"] = {
            "en": "library", "pos": "noun", "def": "collection of books", "rank": 490, "src": "omwn"
        }

        unresolved_meta = bdp.vocalize_pack_and_reconcile_reverse(
            words_map, idioms_map, reverse_ar, voc_gloss_profiles=voc_gloss_profiles
        )
        rev_list = bdp.build_reverse_list_from_reconciled(reverse_ar, unresolved_meta)
        stats = bdp.analyze_arabic_collisions(rev_list)

        unresolved_items = [x for x in rev_list if x.get("ar") == "علم" and x.get("status") == "ambiguous_unresolved"]
        self.assertEqual(len(unresolved_items), 1)
        u_item = unresolved_items[0]
        self.assertEqual(u_item["voc"], "علم")
        self.assertEqual(u_item["matches"][0]["en"], "unmatched_concept")
        cand_vocs = [c["voc"] for c in u_item["candidates"]]
        self.assertIn("عِلْم", cand_vocs)
        self.assertIn("عَلَم", cand_vocs)
        self.assertTrue(all(c["matches"] for c in u_item["candidates"]))

        self.assertEqual(stats["ambiguous_unresolved_count"], 1)
        self.assertEqual(stats["unresolved_ambiguous_top30"][0]["ar"], "علم")
        self.assertEqual(stats["unresolved_ambiguous_top30"][0]["rank"], 410)

        # Safe disambiguation assertions: "بارد" and "مكتبه" both resolved cleanly
        self.assertFalse(any(x.get("ar") == "بارد" and not bdp.has_diacritics(x["voc"]) for x in rev_list))
        self.assertFalse(any(x.get("ar") == "مكتبه" and not bdp.has_diacritics(x["voc"]) for x in rev_list))
        self.assertTrue(any(bdp.has_diacritics(x.get("voc", "")) and any(m["en"] == "library" for m in x["matches"]) for x in rev_list))

    def test_kaikki_ar_scans_past_64_forms_and_diagnostics_block_order(self):
        # Verify >64 conjugation forms are harvested
        many_forms = [{"form": f"فعل{i}", "tags": ["romanization"]} for i in range(70)]
        many_forms.append({"form": "كَتَبْتُمْ", "tags": ["past", "second-person", "plural"]})
        entry = {
            "word": "كتب",
            "pos": "verb",
            "inflection_templates": [{"args": {"vn": "كِتَابَة"}}],
            "forms": many_forms,
        }
        _canon, infs = bdp._extract_kaikki_ar_canonical_and_inflections(entry, "كتب")
        inf_forms = [f for f, _ in infs]
        self.assertIn("كَتَبْتُمْ", inf_forms)
        self.assertIn("كِتَابَة", inf_forms)

        # Verify [gate] lines & Overall Gate Result sit at the very end after Top-30 diagnostics
        import contextlib
        import io
        import tempfile
        fake_report = {
            "total_words": 100, "en_words": 60, "ar_words": 40,
            "total_senses": 120, "senses_with_arabic_pct": 100.0,
            "top10k_first3_arabic_pct": 100.0, "top10k_first3_senses_with_ar": 10, "top10k_first3_senses_total": 10,
            "top10k_short_ar_verified_pct": 100.0,
            "total_idioms": 15, "idioms_complete_pct": 100.0, "idioms_complete": 15,
            "total_compounds": 20000, "compounds_with_arabic_pct": 100.0, "golden_compounds_passed": 20, "compound_variant_resolution_pct": 100.0,
            "useful_phrases_count": 2, "total_reverse_ar": 50,
            "ambiguous_skeletons": 10, "ambiguous_vocalized_forms": 19, "ambiguous_total_forms": 20,
            "ambiguous_unresolved_count": 1, "ambiguous_skeletons_diacritized_pct": 95.0,
            "unresolved_ambiguous_top30": [
                {"ar": "علم", "voc": "علم", "rank": 200, "unresolved_matches": 2, "candidate_count": 2, "candidates": ["عِلْم", "عَلَم"], "sample_en": ["unknown"]}
            ],
            "diacritized_top10k_pct": 90.0, "diacritized_reverse_pct": 85.0,
            "colloquial_variant_count": 5, "colloquial_word_count": 4, "egyptian_variant_count": 4, "slang_item_count": 1,
            "compressed_size_mb": 1.0,
            "removed_counts": {"untargeted_words": 1},
            "section_sizes": {},
            "gates": [{"name": "ambiguous_skeletons_diacritized_pct", "value": "95.0% (19/20)", "threshold": ">= 97.0%", "passed": False}],
            "passed": False,
        }
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            bdp.print_gate_diagnostics(fake_report)
        out = buf.getvalue().strip().splitlines()
        self.assertLess(out.index("=== AMBIGUOUS ARABIC DIAGNOSTICS ==="), out.index("=== QUALITY GATE SUMMARY ==="))
        self.assertTrue(out[-3].startswith("[gate] ambiguous_skeletons_diacritized_pct"))
        self.assertTrue(out[-2].startswith("Failed Gates:"))
        self.assertEqual(out[-1], "Overall Gate Result: FAIL")

        with tempfile.NamedTemporaryFile(suffix=".md", delete=False) as tf:
            md_path = tf.name
        try:
            bdp.write_markdown_report(fake_report, md_path, "test-pack")
            with open(md_path, "r", encoding="utf-8") as mf:
                md_text = mf.read()
            self.assertIn("ambiguous_unresolved`: `1`", md_text)
            self.assertIn("Top 30 Most Frequent Unresolved Ambiguous Skeletons", md_text)
            self.assertIn("علم", md_text)
            self.assertIn("95.0%", md_text)
        finally:
            if os.path.exists(md_path):
                os.remove(md_path)

    def test_entry_quality_filters_ipa_markers_examples_synonyms_and_compounds(self):
        # Part A1: reject MT garbage, repeats, unbalanced parens
        self.assertFalse(bdp.is_clean_arabic_gloss("لاستهلاك التحدي بنجاح وأنيق للحكم إلى ذبح في كل مكان"))
        self.assertFalse(bdp.is_clean_arabic_gloss("للقيام أو القيام"))
        self.assertFalse(bdp.is_clean_arabic_gloss("(العنوان) طعام"))
        self.assertTrue(bdp.is_clean_arabic_gloss("يَأْكُلُ"))

        # Part A2: strip (heading) / (sports) / (vulgar) markers and map canonical tags
        d1, t1 = bdp.strip_definition_markers("(heading) To consume food.")
        self.assertEqual(d1, "To consume food.")
        self.assertEqual(t1, [])
        d2, t2 = bdp.strip_definition_markers("(sports, slang) To score cleanly.")
        self.assertEqual(d2, "To score cleanly.")
        self.assertEqual(t2, ["sports", "slang"])

        # Part A5 & A7: template rejection, word matching, synonym cleaning
        self.assertTrue(bdp.is_template_example("I eat every day."))
        self.assertFalse(bdp.example_matches_word("The weather is sunny outside.", "eat"))
        self.assertTrue(bdp.example_matches_word("We ate dinner together yesterday.", "eat"))
        syns = bdp.clean_synonym_antonym_list(["Eat", "consume", "CONSUME", "eat away", "devour", "dine"], "eat")
        self.assertEqual(syns, ["consume", "devour", "dine"])

        # Part A12: IPA phonemic cleanup
        self.assertEqual(bdp.clean_ipa_phonemic("[iːtʰ]"), "/iːt/")
        self.assertEqual(bdp.clean_ipa_phonemic("[kʰɔːt]"), "/kɔːt/")

        # Part A9: contiguous POS ordering with vulgar strictly last within POS block
        wmap = {
            "eat": {
                "word": "eat",
                "lang": "en",
                "senses": [
                    {"pos": "verb", "def": "vulgar act", "ar": "فِعْلٌ بَذِيءٌ", "_tags": ["vulgar"]},
                    {"pos": "noun", "def": "food snack", "ar": "طَعَام"},
                    {"pos": "verb", "def": "To consume food", "ar": "يَأْكُلُ"},
                ],
            }
        }
        bdp.finalize_word_senses(wmap)
        senses = wmap["eat"]["senses"]
        self.assertEqual([s["pos"] for s in senses], ["verb", "verb", "noun"])
        self.assertEqual(senses[0]["def"], "To consume food.")
        self.assertEqual(senses[1]["tags"], ["vulgar"])

        # Part B2 & B3: compounds count, normalization & reverse Arabic
        from collections import defaultdict
        rev = defaultdict(dict)
        compounds = bdp.build_compounds_and_link_components(wmap, rev)
        self.assertGreaterEqual(len(compounds), 20_000)
        by_w = {c["word"]: c for c in compounds}
        for gk in ("hand-made", "human-made", "breathtaking", "well-known", "long-term", "eco-friendly"):
            self.assertIn(gk, by_w)
            self.assertTrue(bdp.has_arabic(by_w[gk]["ar"]))
        self.assertEqual(bdp.normalize_compound_key("hand–made"), "hand-made")
        self.assertIn("hand made", by_w["hand-made"]["variants"])
        self.assertIn("handmade", by_w["hand-made"]["variants"])

    def test_v4_lemma_protection_form_tags_related_terms_and_gloss_repair(self):
        self.assertEqual(bdp.PACK_SCHEMA_VERSION, 4)

        # 1) Dialectal / Scots / rarer-target form-of must be blocked ("run" vs "rin")
        self.assertTrue(bdp.is_dialectal_or_nonstandard_form_of("pa. pple. of rin", base_word="rin", form_rank=95, base_rank=999999))
        self.assertTrue(bdp.is_dialectal_or_nonstandard_form_of("(Scots) To run", entry_tags={"scots"}, base_word="rin"))
        self.assertFalse(bdp.is_dialectal_or_nonstandard_form_of("past participle of catch", base_word="catch", form_rank=900, base_rank=500))

        # 2) WordFormTagMapper rules (no raw dots, no Plural on verbs)
        self.assertEqual(bdp.map_word_form_tag("pl.", "verb"), "")
        self.assertEqual(bdp.map_word_form_tag("pl.", "noun"), "Plural")
        self.assertEqual(bdp.map_word_form_tag("pa. t.", "verb"), "Past simple")
        self.assertEqual(bdp.map_word_form_tag("pa. pple.", "verb"), "Past participle")
        self.assertEqual(bdp.map_word_form_tag("pres. pple.", "verb"), "Present participle")
        self.assertEqual(bdp.map_word_form_tag("3rd sg.", "verb"), "Third-person singular")

        # 3) Technical/noun multi-word terms vs true idioms
        self.assertEqual(
            bdp.classify_multiword_term_vs_idiom("human immunodeficiency virus", pos="noun", eng_def="A retrovirus affecting the immune system."),
            "related_term",
        )
        self.assertEqual(
            bdp.classify_multiword_term_vs_idiom("human flesh search engine", pos="noun", eng_def="Online crowdsourced search phenomenon."),
            "related_term",
        )
        self.assertEqual(
            bdp.classify_multiword_term_vs_idiom("European early modern human", pos="noun", eng_def="Early modern human population."),
            "related_term",
        )
        self.assertEqual(
            bdp.classify_multiword_term_vs_idiom("eat one's words", pos="verb", tags={"idiomatic"}, eng_def="To retract what one said."),
            "idiom",
        )

        # 4) Numbered duplicate headword folding & repeated-word gloss repair
        self.assertEqual(bdp.normalize_numbered_headword("virus 1"), "virus")
        self.assertEqual(bdp.normalize_numbered_headword("virus (2)"), "virus")
        repaired, changed = bdp.repair_arabic_gloss("للقيام أو القيام")
        self.assertTrue(changed)
        self.assertEqual(repaired, "للقيام")

    def test_ci_hard_gate_fixes_and_cached_mt_coverage(self):
        from collections import defaultdict

        # 1) Extended form-of detection (paren markers, "past of", bare "of <word>", p.t./pa.t.)
        self.assertEqual(bdp.extract_form_of_info("(archaic) past tense of cleave.", None)[0], True)
        self.assertEqual(bdp.extract_form_of_info("past of run.", None), (True, "pa. t.", "run"))
        self.assertEqual(bdp.extract_form_of_info("of walk", None), (True, "form", "walk"))
        self.assertEqual(bdp.extract_form_of_info("(dated) pa. t. of bind.", None), (True, "pa. t.", "bind"))
        self.assertFalse(bdp.extract_form_of_info("of course", None)[0])
        self.assertFalse(bdp.extract_form_of_info("of metal or wood", None)[0])

        # 2) Lemma hijack resolution on frequent words with own senses (rent->rend, bad->bide) vs legitimate irregulars
        words_map = {
            "rend": {"word": "rend", "lang": "en", "rank": 15000, "senses": [{"pos": "verb", "def": "tear apart", "ar": "يُمَزِّقُ"}]},
            "rent": {
                "word": "rent",
                "lang": "en",
                "rank": 700,
                "senses": [{"pos": "noun", "def": "payment for property", "ar": "إِيجَار"}],
                "inflectionOf": {"base": "rend", "label": "Past simple", "pos": "verb"},
            },
            "bad": {
                "word": "bad",
                "lang": "en",
                "rank": 150,
                "senses": [{"pos": "adjective", "def": "of poor quality", "ar": "سَيِّئ"}],
                "inflectionOf": {"base": "bide", "label": "Past simple", "pos": "verb"},
            },
            "catch": {"word": "catch", "lang": "en", "rank": 400, "senses": [{"pos": "verb", "def": "seize", "ar": "يُمْسِكُ"}]},
            "caught": {
                "word": "caught",
                "lang": "en",
                "rank": 600,
                "senses": [],
                "inflectionOf": {"base": "catch", "label": "Past participle", "pos": "verb"},
            },
        }
        rev = defaultdict(dict)
        bdp.resolve_inflection_links_and_inherit_base(words_map, rev, freq_ranks={"rent": 700, "rend": 15000, "bad": 150, "bide": 9000})
        self.assertNotIn("inflectionOf", words_map["rent"])
        self.assertNotIn("inflectionOf", words_map["bad"])
        self.assertEqual(words_map["caught"]["inflectionOf"]["base"], "catch")
        self.assertTrue(words_map["caught"]["senses"])

        # 3) "human" relatedTerms keeps golden 3 items even when >10 other terms pre-exist and removes from idioms_map
        words_map["human"] = {
            "word": "human",
            "lang": "en",
            "rank": 350,
            "senses": [{"pos": "noun", "def": "person", "ar": "إِنْسَان"}],
            "relatedTerms": [{"term": f"human term {i}", "ar": "مُصْطَلَح"} for i in range(12)],
        }
        idioms_map = {
            "human immunodeficiency virus": {
                "phrase": "human immunodeficiency virus",
                "def": "virus",
                "defAr": "فيروس",
                "ar": "فيروس",
                "ex": "HIV is human immunodeficiency virus.",
                "exAr": "مثال",
                "pos": "noun",
            },
            "dirty idiom": {
                "phrase": "dirty idiom",
                "def": "something odd",
                "defAr": "تَعْبِير تَعْبِير",
                "ar": "12345 bad",
                "ex": "This is a dirty idiom test.",
                "exAr": "هَذَا مِثَالٌ.",
                "cat": "PHRASE",
            },
        }
        bdp.apply_curated_core_words(words_map, rev, idioms_map=idioms_map)
        human_rts = {rt["term"].lower() for rt in words_map["human"]["relatedTerms"]}
        self.assertTrue({"human immunodeficiency virus", "human flesh search engine", "european early modern human"} <= human_rts)
        self.assertNotIn("human immunodeficiency virus", idioms_map)

        # 4) Unverified Arabic idiom is strictly removed in vocalize_pack_and_reconcile_reverse
        bdp.vocalize_pack_and_reconcile_reverse(words_map, idioms_map, rev)
        self.assertNotIn("dirty idiom", idioms_map)

        # 5) Concise Arabic gloss extractor & cached round-trip MT reuse
        self.assertEqual(bdp._extract_concise_arabic_gloss("يُسَافِرُ إِلَى"), "يُسَافِرُ")
        import tempfile
        with tempfile.NamedTemporaryFile(suffix=".json.gz", delete=False) as tf:
            cache_p = tf.name
        try:
            t1 = bdp.LocalRoundTripTranslator(enable_mt=False, cache_path=cache_p)
            t1.cache["|To travel by air."] = "يُسَافِرُ جَوّاً"
            t1._dirty_writes = 1
            t1.save_cache()
            t2 = bdp.LocalRoundTripTranslator(enable_mt=False, cache_path=cache_p)
            exp_ar, gloss_ar = t2.translate_definition_and_gloss_verified("To travel by air.")
            self.assertIn("يُسَافِرُ", exp_ar)
            self.assertEqual(gloss_ar, "يُسَافِرُ جَوّاً")
        finally:
            if os.path.exists(cache_p):
                os.remove(cache_p)

        # 6) First-50 diagnostics output on failed hard gates
        diag_rep = {
            "form_of_leaks": 1,
            "form_of_leak_samples": ["run: past of rin"],
            "lemma_hijack_cases": 1,
            "lemma_hijack_samples": ["rent->rend"],
            "idioms_with_unverified_arabic": 1,
            "idioms_with_unverified_arabic_samples": ["bad idiom | ar='' | defAr='' | exAr=''"],
            "golden_related_terms_ok": False,
            "golden_related_terms_details": {"missing_from_human": ["human flesh search engine"], "present_in_idioms": [], "human_related_terms": []},
            "gates": [{"name": "form_of_leaks", "value": "1", "threshold": "== 0", "passed": False, "hard": True}],
            "passed": False,
        }
        import contextlib
        import io
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            bdp.print_gate_diagnostics(diag_rep)
        out_txt = buf.getvalue()
        self.assertIn("FORM-OF LEAKS DIAGNOSTIC", out_txt)
        self.assertIn("LEMMA HIJACK DIAGNOSTIC", out_txt)
        self.assertIn("IDIOMS WITH UNVERIFIED ARABIC DIAGNOSTIC", out_txt)
        self.assertIn("GOLDEN RELATED TERMS DIAGNOSTIC", out_txt)


if __name__ == "__main__":
    unittest.main()
