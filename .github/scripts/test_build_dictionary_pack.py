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
        self.assertGreaterEqual(report["idioms_complete_pct"], 90.0)
        self.assertGreaterEqual(report["idioms_kept"], 2300)
        self.assertGreaterEqual(report["phrasal_verbs_kept"], 800)
        self.assertEqual(report["top100_verbs_8_phrasals"], 100)
        self.assertEqual(report["corrupt_idiom_arabic"], 0)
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
            from collections import defaultdict
            words_map = {}
            rev = defaultdict(dict)
            for i, v in enumerate(bdp.GOLDEN_VERBS_30):
                ar_g = "يَأْكُلُ" if v == "eat" else "يَفْعَلُ"
                words_map[v] = {
                    "word": v, "lang": "en", "rank": i + 1,
                    "senses": [{"pos": "verb", "def": f"to {v}", "ar": ar_g, "examples": [f"I {v} well."]}],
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
            words_map["eat"]["senses"] = [{"pos": "verb", "def": "To ingest food.", "ar": "يَأْكُلُ", "examples": ["We eat food daily."]}]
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
            bdp.apply_curated_arabic_verbs(words_map, rev)
            idioms_map = {
                ph: {"phrase": ph, "def": "d", "defAr": "تَعْرِيفٌ وَاضِحٌ", "ar": "تَعْبِيرٌ شَائِعٌ", "ex": "This is a real sentence.", "exAr": "هَذِهِ جُمْلَةٌ حَقِيقِيَّةٌ.", "cat": "IDIOM", "rank": 10}
                for ph in bdp.GOLDEN_15_IDIOMS
            }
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
            "gates": [{"name": "ambiguous_skeletons_diacritized_pct", "gate_class": "integrity", "value": "95.0% (19/20)", "threshold": ">= 97.0%", "passed": False, "hard": True, "samples": ["علم (علم) rank=200 sample=unknown"]}],
            "pack_build_id": "v2-20261211T190000Z",
            "integrity_passed": False,
            "quality_passed": True,
            "passed": False,
        }
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            bdp.print_gate_diagnostics(fake_report)
        out = buf.getvalue().strip().splitlines()
        self.assertLess(out.index("=== AMBIGUOUS ARABIC DIAGNOSTICS ==="), out.index("=== QUALITY GATE SUMMARY ==="))
        self.assertLess(out.index("=== QUALITY GATE SUMMARY ==="), out.index("=== BLOCKING INTEGRITY FAILURES (RELEASE-BLOCKING; FIRST 50 SAMPLES EACH) ==="))
        self.assertIn("[gate] ambiguous_skeletons_diacritized_pct | value=95.0% (19/20) | threshold=>= 97.0% | FAIL", out)
        self.assertIn("Overall Gate Result: FAIL", out)
        self.assertIn("Blocking Integrity Failures: ambiguous_skeletons_diacritized_pct", out)

        with tempfile.NamedTemporaryFile(suffix=".md", delete=False) as tf:
            md_path = tf.name
        try:
            bdp.write_markdown_report(fake_report, md_path, "test-pack")
            with open(md_path, "r", encoding="utf-8") as mf:
                md_text = mf.read()
            self.assertIn("v2-20261211T190000Z", md_text)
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
        self.assertEqual(bdp.PACK_SCHEMA_VERSION, 6)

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

        # 4) Corrupt/unverified Arabic idiom is cleaned of dirty Arabic and retained with arabic_unverified status
        bdp.vocalize_pack_and_reconcile_reverse(words_map, idioms_map, rev)
        self.assertIn("dirty idiom", idioms_map)
        self.assertEqual(idioms_map["dirty idiom"]["ar"], "")
        self.assertEqual(idioms_map["dirty idiom"]["defAr"], "")
        self.assertEqual(idioms_map["dirty idiom"]["arStatus"], "arabic_unverified")
        self.assertFalse(idioms_map["dirty idiom"]["arabicVerified"])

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

    def test_strict_example_matches_sense_golden_30_pairs_and_negative_run_cases(self):
        # Negative assertions requested for "run" (screenshots a/b):
        # 1) "Better run." under computing sense -> REJECTED
        self.assertFalse(bdp.strict_example_matches_sense(
            example_en="Better run.",
            example_ar="من الأفضل أن تجري.",
            headword="run",
            part_of_speech="verb",
            eng_def="To execute a computer program or command.",
            ar_gloss="يُشَغِّلُ بَرْنَامَجاً",
        ))
        # 2) "Run away." under liquid flow sense -> REJECTED
        self.assertFalse(bdp.strict_example_matches_sense(
            example_en="Run away.",
            example_ar="اهربوا.",
            headword="run",
            part_of_speech="verb",
            eng_def="To flow smoothly as a liquid or water.",
            ar_gloss="يَجْرِي المَاءُ",
        ))
        # 3) "He runs." under election candidate sense -> REJECTED
        self.assertFalse(bdp.strict_example_matches_sense(
            example_en="He runs.",
            example_ar="هو يجري.",
            headword="run",
            part_of_speech="verb",
            eng_def="To compete as a candidate in an election.",
            ar_gloss="يَتَرَشَّحُ لِمَنْصِبٍ",
        ))

        # 30 golden sense-example pairs across 15 core verbs (2 distinct senses each)
        golden_30_pairs = [
            ("run", "verb", "To move swiftly on foot across distance.", "يَجْرِي؛ يَرْكُضُ", "She runs quickly every distance at dawn.", "تَرْكُضُ سَرِيعاً كُلَّ مَسَافَةٍ عِنْدَ الفَجْرِ."),
            ("run", "verb", "To execute a computer program or script.", "يُشَغِّلُ بَرْنَامَجاً", "Please run the computer program now.", "مِنْ فَضْلِكَ شَغِّلِ البَرْنَامَجَ الآنَ."),
            ("play", "verb", "To take part in a sport or game.", "يَلْعَبُ", "The children play that sport after school.", "يَلْعَبُ الأَطْفَالُ تِلْكَ الرِّيَاضَةَ بَعْدَ المَدْرَسَةِ."),
            ("play", "verb", "To perform music on an instrument.", "يَعْزِفُ", "He plays violin music every evening.", "يَعْزِفُ مُوسِيقَى الكَمَانِ كُلَّ مَسَاءٍ."),
            ("go", "verb", "To travel or move to another place.", "يَذْهَبُ", "We go to another city by train.", "نَذْهَبُ إِلَى مَدِينَةٍ أُخْرَى بِالقِطَارِ."),
            ("go", "verb", "To function or work smoothly.", "يَعْمَلُ", "Does your watch still work smoothly and go accurately?", "هَلْ سَاعَتُكَ مَا زَالَتْ تَعْمَلُ بِدِقَّةٍ؟"),
            ("take", "verb", "To seize or carry something in hand.", "يَأْخُذُ", "Always take your passport in your hand.", "خُذْ جَوَازَ سَفَرِكَ فِي يَدِكَ دَائِماً."),
            ("take", "verb", "To swallow medicine or pills daily.", "يَتَنَاوَلُ", "Remember to take this medicine before dinner.", "تَذَكَّرْ أَنْ تَتَنَاوَلَ هَذَا الدَّوَاءَ قَبْلَ العَشَاءِ."),
            ("get", "verb", "To receive or obtain an award or letter.", "يَحْصُلُ", "Did you get the award letter yesterday?", "هَلْ حَصَلْتَ عَلَى رِسَالَةِ الجَائِزَةِ أَمْسِ؟"),
            ("get", "verb", "To arrive at the airport station early.", "يَصِلُ", "When will they get to the airport station?", "مَتَى سَيَصِلُونَ إِلَى مَحَطَّةِ المَطَارِ؟"),
            ("make", "verb", "To create or build bread and food.", "يَصْنَعُ", "They make fresh bread at home.", "يَصْنَعُونَ الخُبْزَ الطَّازَجَ فِي البَيْتِ."),
            ("make", "verb", "To earn money or profit at work.", "يَكْسِبُ", "Hard work helps people make steady profit.", "العَمَلُ الجَادُّ يُسَاعِدُ النَّاسَ عَلَى كَسْبِ رِبْحٍ ثَابِتٍ."),
            ("set", "verb", "To place plates carefully on the table.", "يَضَعُ", "Please set the plates gently on the table.", "ضَعِ الأَطْبَاقَ بِلُطْفٍ عَلَى الطَّاوِلَةِ."),
            ("set", "verb", "To adjust or configure the alarm clock.", "يَضْبِطُ", "She will set the alarm clock for six.", "سَتَضْبِطُ سَاعَةَ المُنَبِّهِ عَلَى السَّادِسَةِ."),
            ("put", "verb", "To move books onto the wooden shelf.", "يَضَعُ", "Put the heavy books on the shelf.", "ضَعِ الكُتُبَ الثَّقِيلَةَ عَلَى الرَّفِّ."),
            ("put", "verb", "To express an idea in simple words.", "يُعَبِّرُ", "He can put every complex idea clearly.", "يَسْتَطِيعُ أَنْ يُعَبِّرَ عَنْ كُلِّ فِكْرَةٍ بِوُضُوحٍ."),
            ("turn", "verb", "To rotate a key inside the lock.", "يُدِيرُ", "Turn the metal key inside the door lock.", "أَدِرِ المِفْتَاحَ المَعْدِنِيَّ دَاخِلَ قُفْلِ البَابِ."),
            ("turn", "verb", "To change into green or bright gold.", "يَتَحَوَّلُ", "In autumn the leaves turn bright gold.", "تَتَحَوَّلُ الأَوْرَاقُ فِي الخَرِيفِ إِلَى الذَّهَبِيِّ."),
            ("look", "verb", "To direct your eyes toward the bright sky.", "يَنْظُرُ", "Look toward the bright night sky.", "اُنْظُرْ نَحْوَ السَّمَاءِ المُضِيئَةِ لَيْلاً."),
            ("look", "verb", "To search carefully for missing house keys.", "يَبْحَثُ", "We must look for the missing keys together.", "يَجِبُ أَنْ نَبْحَثَ عَنِ المَفَاتِيحِ المَفْقُودَةِ مَعاً."),
            ("call", "verb", "To telephone your mother on Sunday evening.", "يَتَّصِلُ", "Please call your mother every Sunday evening.", "اِتَّصِلْ بِوَالِدَتِكَ كُلَّ مَسَاءِ أَحَدٍ."),
            ("call", "verb", "To name a newborn daughter Layla.", "يُسَمِّي", "They decided to call their daughter Layla.", "قَرَّرُوا أَنْ يُسَمُّوا ابْنَتَهُمْ لَيْلَى."),
            ("break", "verb", "To smash a fragile glass window.", "يَكْسِرُ", "Do not break that fragile glass bottle.", "لا تَكْسِرْ تِلْكَ الزُّجَاجَةَ الهَشَّةَ."),
            ("break", "verb", "To interrupt or pause a long workday.", "يَسْتَرِيحُ", "Let us break from work for twenty minutes.", "لِنَسْتَرِحْ مِنَ العَمَلِ عِشْرِينَ دَقِيقَةً."),
            ("hold", "verb", "To grasp a warm cup tightly.", "يُمْسِكُ", "Hold the warm tea cup carefully.", "أَمْسِكْ كُوبَ الشَّايِ الدَّافِئَ بِحَذَرٍ."),
            ("hold", "verb", "To host an international summit meeting.", "يَعْقِدُ", "The committee will hold a summit meeting tomorrow.", "سَتَعْقِدُ اللَّجْنَةُ اجْتِمَاعَ قِمَّةٍ غَداً."),
            ("bring", "verb", "To carry fresh fruit to your neighbor.", "يُحْضِرُ", "Always bring fresh water and fruit.", "أَحْضِرْ دَائِماً المَاءَ وَالفَاكِهَةَ الطَّازَجَةَ."),
            ("bring", "verb", "To cause positive change across neighborhoods.", "يَجْلِبُ", "These reforms will bring positive change quickly.", "سَتَجْلِبُ هَذِهِ الإِصْلاحَاتُ تَغْيِيراً إِيجَابِيّاً."),
            ("keep", "verb", "To retain a paper receipt safely.", "يَحْتَفِظُ", "Keep your paper receipt for two weeks.", "اِحْتَفِظْ بِالإِيصَالِ الوَرَقِيِّ لِمُدَّةِ أُسْبُوعَيْنِ."),
            ("keep", "verb", "To continue walking steadily down the road.", "يُوَاصِلُ", "Keep walking straight down the quiet road.", "وَاصِلِ المَشْيَ مُبَاشَرَةً فِي الطَّرِيقِ الهَادِئِ."),
        ]
        self.assertEqual(len(golden_30_pairs), 30)
        for hw, pos, eng_def, ar_gloss, ex_en, ex_ar in golden_30_pairs:
            ok = bdp.strict_example_matches_sense(
                example_en=ex_en,
                example_ar=ex_ar,
                headword=hw,
                part_of_speech=pos,
                eng_def=eng_def,
                ar_gloss=ar_gloss,
            )
            self.assertTrue(ok, f"Expected golden sense-example pair to match: {hw} | {eng_def} | {ex_en}")

    def test_everyday_first_sense_ordering_for_run_and_golden_verbs(self):
        wmap = {
            "run": {
                "word": "run",
                "lang": "en",
                "rank": 80,
                "senses": [
                    {"pos": "verb", "def": "(computing) To execute a computer program.", "ar": "يُشَغِّلُ بَرْنَامَجاً", "_tags": ["computing"], "_src_idx": 5},
                    {"pos": "verb", "def": "(politics) To compete as a candidate in an election.", "ar": "يَتَرَشَّحُ لِمَنْصِبٍ", "_tags": ["politics"], "_src_idx": 6},
                    {"pos": "verb", "def": "To move swiftly on foot so both feet leave the ground.", "ar": "يَجْرِي؛ يَرْكُضُ", "examples": ["Children run in the park."], "_tags": [], "_src_idx": 0},
                ],
            }
        }
        bdp.finalize_word_senses(wmap)
        run_verbs = [s for s in wmap["run"]["senses"] if s["pos"] == "verb"]
        self.assertEqual(run_verbs[0]["def"], "To move swiftly on foot so both feet leave the ground.")
        self.assertFalse(bdp.is_specialized_domain_sense(run_verbs[0]))
        self.assertTrue(bdp.is_specialized_domain_sense(run_verbs[1]))
        self.assertNotIn("_src_idx", run_verbs[0])

    def test_arabic_inflections_and_curated_verbs_clean_meanings_and_verb_forms(self):
        # Ensure parse of raw Wiktionary Arabic inflection strings never leaks raw text or IPA/romanization
        is_infl, base_lemma, voc_form, lbl_en, lbl_ar = bdp.extract_arabic_form_of_info(
            "inflection of أَكَلَ (ʔakala): يَأْكُلُ (yaʔkulu) /jaʔ.ku.lu/: third-person masculine singular non-past active indicative"
        )
        self.assertTrue(is_infl)
        self.assertEqual(base_lemma, "أَكَلَ")
        self.assertEqual(voc_form, "يَأْكُلُ")
        self.assertEqual(lbl_en, "Present, third person masculine singular")
        self.assertEqual(lbl_ar, "المضارع للمفرد الغائب")

        from collections import defaultdict
        words_map = {}
        rev = defaultdict(dict)
        bdp.apply_curated_arabic_verbs(words_map, rev)

        # Verify all 8 required Arabic inflections resolve cleanly to base lemmas with clean glosses & verbForms
        expected_forms = {
            "ياكل": "أَكَلَ",
            "يأكل": "أَكَلَ",
            "أكلت": "أَكَلَ",
            "اكلوا": "أَكَلَ",
            "يكتب": "كَتَبَ",
            "كتبوا": "كَتَبَ",
            "يذهب": "ذَهَبَ",
            "ذهبوا": "ذَهَبَ",
        }
        for q, expected_lemma in expected_forms.items():
            matched = [e for e in words_map.values() if e.get("lang") == "ar" and bdp.normalize_arabic_key(e.get("word")) == bdp.normalize_arabic_key(q)]
            self.assertTrue(matched, f"Expected entry for Arabic form {q}")
            entry = matched[0]
            inf = entry.get("inflectionOf") or {}
            self.assertEqual(inf.get("base"), expected_lemma)
            self.assertTrue(inf.get("labelAr"))
            self.assertGreaterEqual(len(entry.get("shortEn") or []), 4)
            self.assertLessEqual(len(entry.get("shortEn") or []), 6)
            lemma_entry = words_map.get(f"ar:{expected_lemma}")
            self.assertIsNotNone(lemma_entry, f"Expected base lemma entry {expected_lemma}")
            self.assertGreaterEqual(len(lemma_entry.get("verbForms") or []), 5)
            # No raw "inflection of", IPA slashes, or romanization "(ʔakala)" anywhere
            for s in entry.get("senses") or []:
                self.assertNotIn("inflection of", (s.get("def") or "").lower())
                self.assertNotIn("ʔ", (s.get("def") or ""))
                self.assertNotIn("/", (s.get("def") or ""))

    def test_curated_idioms_1500_phrasals_800_and_top100_verbs_8_each(self):
        self.assertGreaterEqual(len(bdp.CURATED_IDIOMS_1500), 1500)
        self.assertGreaterEqual(len(bdp.CURATED_PHRASAL_VERBS_800), 800)
        self.assertGreaterEqual(len(bdp.TOP_100_PHRASAL_VERBS), 100)
        for bv, rows in bdp.TOP_100_PHRASAL_VERBS.items():
            self.assertGreaterEqual(len(rows), 8, f"Expected >= 8 phrasals for {bv}, got {len(rows)}")
        for k, meta in bdp.ALL_CURATED_IDIOMS_MAP.items():
            self.assertTrue(bdp.is_clean_arabic_gloss(meta["ar"], max_words=10), f"Bad curated ar for {k}: {meta['ar']!r}")
            self.assertFalse(bdp._has_repeated_arabic_words(meta["ar"]), f"Repeated curated ar for {k}")
            self.assertFalse(bdp._has_repeated_arabic_words(meta["defAr"]), f"Repeated curated defAr for {k}")

    def test_unverified_real_idiom_and_proverb_retained_and_failed_gate_samples_logged(self):
        from collections import defaultdict
        import contextlib
        import io

        words_map = {
            "horse": {"word": "horse", "lang": "en", "rank": 500, "senses": [{"pos": "noun", "def": "an animal", "ar": "حِصَان"}]},
        }
        idioms_map = {
            "dance on a painted tightrope": {
                "phrase": "dance on a painted tightrope",
                "def": "To handle a delicate situation without margin for error.",
                "defAr": "",
                "ar": "",
                "ex": "",
                "exAr": "",
                "cat": "IDIOM",
                "pos": "phrase",
                "rank": 1200,
            },
            "actions speak louder than words even if delayed long": {
                "phrase": "actions speak louder than words even if delayed long",
                "def": "What you do matters more than what you say.",
                "defAr": "تَكْرَار تَكْرَار",
                "ar": "123 invalid",
                "ex": "",
                "exAr": "",
                "cat": "IDIOM",
                "pos": "proverb",
                "rank": 1500,
            },
        }
        bdp.apply_curated_idioms(idioms_map)
        counters = defaultdict(int)
        bdp.enrich_and_prune_coverage(
            words_map,
            idioms_map,
            bdp.LocalRoundTripTranslator(enable_mt=False),
            {},
            counters,
        )
        bdp.vocalize_pack_and_reconcile_reverse(words_map, idioms_map, defaultdict(dict))
        self.assertIn("dance on a painted tightrope", idioms_map)
        self.assertEqual(idioms_map["dance on a painted tightrope"]["arStatus"], "arabic_unverified")
        self.assertFalse(idioms_map["dance on a painted tightrope"]["arabicVerified"])
        # Proverb with >9 words must NOT be dropped as noise, and dirty Arabic must be wiped cleanly
        self.assertIn("actions speak louder than words even if delayed long", idioms_map)
        self.assertEqual(idioms_map["actions speak louder than words even if delayed long"]["ar"], "")
        self.assertEqual(idioms_map["actions speak louder than words even if delayed long"]["defAr"], "")

        # Verify failed gate single-line Failed Gates + 30 offending entries block
        sample_entries = [f"bad_entry_{i}" for i in range(40)]
        fake_report = {
            "total_words": 100, "en_words": 60, "ar_words": 40,
            "total_senses": 120, "total_idioms": 10, "total_compounds": 20000,
            "gates": [
                {
                    "name": "corrupt_idiom_arabic",
                    "value": "40",
                    "threshold": "== 0",
                    "passed": False,
                    "hard": True,
                    "samples": sample_entries[:30],
                }
            ],
            "failed_gate_samples": {"corrupt_idiom_arabic": sample_entries[:30]},
            "passed": False,
        }
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            bdp.print_gate_diagnostics(fake_report)
        txt = buf.getvalue()
        self.assertIn("BLOCKING INTEGRITY FAILURES", txt)
        self.assertIn("[BLOCKING FAIL] corrupt_idiom_arabic | value=40 | threshold=== 0", txt)
        self.assertIn("30. bad_entry_29", txt)
        self.assertNotIn("bad_entry_30", txt)
        self.assertIn("Blocking Integrity Failures: corrupt_idiom_arabic", txt)
        self.assertIn("Non-Blocking Coverage Warnings: none", txt)

    def test_integrity_vs_quality_gate_split_and_release_notes(self):
        from collections import defaultdict
        import contextlib
        import io
        import tempfile

        words_map = {}
        rev = defaultdict(dict)
        for i, v in enumerate(bdp.GOLDEN_VERBS_30):
            ar_g = "يَأْكُلُ" if v == "eat" else "يَفْعَلُ"
            words_map[v] = {
                "word": v, "lang": "en", "rank": i + 1,
                "senses": [{"pos": "verb", "def": f"to {v}", "ar": ar_g, "examples": [f"We {v} together carefully."]}],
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
        # Inject Quality-only issues: template example, mismatched example, extra senses without Arabic
        words_map["eat"]["senses"] = [
            {"pos": "verb", "def": "To ingest food.", "ar": "يَأْكُلُ", "examples": ["I eat every day.", "The sky is blue."]},
            {"pos": "verb", "def": "Unverified extra sense lacking Arabic", "ar": ""},
        ]
        words_map["extraquality"] = {
            "word": "extraquality",
            "lang": "en",
            "rank": 15000,
            "senses": [{"pos": "noun", "def": f"Extra sense {k} without Arabic", "ar": ""} for k in range(80)],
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
        bdp.apply_curated_arabic_verbs(words_map, rev)
        idioms_map = {
            ph: {"phrase": ph, "def": "d", "defAr": "تَعْرِيفٌ وَاضِحٌ", "ar": "تَعْبِيرٌ شَائِعٌ", "ex": "This is a real sentence.", "exAr": "هَذِهِ جُمْلَةٌ حَقِيقِيَّةٌ.", "cat": "IDIOM", "rank": 10}
            for ph in bdp.GOLDEN_15_IDIOMS
        }
        compounds_list = bdp.build_compounds_and_link_components(words_map, defaultdict(dict))
        rev_list = [
            {"ar": "مر", "voc": "مُرّ", "matches": [{"en": "bitter", "pos": "adj", "def": "bitter", "rank": 50, "src": "c"}]},
            {"ar": "مر", "voc": "مَرَّ", "matches": [{"en": "pass", "pos": "verb", "def": "pass", "rank": 60, "src": "c"}]},
            {"ar": "مر", "voc": "مَرّ", "matches": [{"en": "passage", "pos": "noun", "def": "passage", "rank": 70, "src": "c"}]},
            {"ar": "عشان", "voc": "عَشَان", "matches": [{"en": "because", "pos": "conj", "def": "because", "rank": 80, "src": "c"}]},
            {"ar": "دلوقتي", "voc": "دِلْوَقْتِي", "matches": [{"en": "now", "pos": "adv", "def": "now", "rank": 81, "src": "c"}]},
            {"ar": "ازيك", "voc": "إِزَّيَّك", "matches": [{"en": "how", "pos": "phr", "def": "how", "rank": 82, "src": "c"}]},
        ]

        report = bdp.evaluate_pack_quality_gates(
            words_map, idioms_map, rev_list, compressed_bytes=1024, compounds_list=compounds_list, pack_build_id="v2-test-build-001"
        )
        # Quality gates fail, Integrity gates STILL PASS -> publishing allowed
        self.assertTrue(report["integrity_passed"], f"Integrity should pass: {report['failed_integrity_gates']}")
        self.assertTrue(report["passed"])
        self.assertFalse(report["quality_passed"])
        self.assertEqual(report["failed_integrity_gates"], [])
        self.assertIn("template_examples", report["failed_quality_gates"])
        self.assertIn("example_sense_mismatches", report["failed_quality_gates"])
        self.assertIn("senses_with_arabic_pct", report["failed_quality_gates"])
        self.assertIn("template_examples", report["failed_gate_samples"])
        self.assertIn("senses_with_arabic_pct", report["failed_gate_samples"])

        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            bdp.print_failed_gates_summary(report)
        summary_out = buf.getvalue()
        self.assertIn("NON-BLOCKING COVERAGE / QUALITY WARNINGS", summary_out)
        self.assertIn("Non-Blocking Coverage Warnings:", summary_out)
        self.assertIn("Blocking Integrity Failures: none", summary_out)
        self.assertIn("template_examples", summary_out)

        with tempfile.NamedTemporaryFile(suffix=".md", delete=False) as tf:
            md_path = tf.name
        try:
            bdp.write_markdown_report(report, md_path, "dictionary-pack.json.gz")
            with open(md_path, "r", encoding="utf-8") as mf:
                md = mf.read()
            self.assertIn("v2-test-build-001", md)
            self.assertIn("Integrity Gates (Release-Blocking)", md)
            self.assertIn("Quality Gates (Non-Blocking Warnings)", md)
            self.assertIn("Words Kept", md)
            self.assertIn("Senses Kept", md)
            self.assertIn("Idioms & Phrasal Verbs Kept", md)
        finally:
            if os.path.exists(md_path):
                os.remove(md_path)

        # Now add an INTEGRITY leak (form-of) -> blocks publishing
        words_map["badform"] = {
            "word": "badform", "lang": "en", "rank": 999,
            "senses": [{"pos": "noun", "def": "plural of eat", "ar": "أكل"}],
        }
        bad_report = bdp.evaluate_pack_quality_gates(
            words_map, idioms_map, rev_list, compressed_bytes=1024, compounds_list=compounds_list, pack_build_id="v2-test-build-002"
        )
        self.assertFalse(bad_report["integrity_passed"])
        self.assertFalse(bad_report["passed"])
        self.assertIn("form_of_leaks", bad_report["failed_integrity_gates"])

    def test_v5_no_ellipsis_clean_gloss_and_schema_headers(self):
        # 1) clean_text preserves full long definitions & examples without ellipsis truncation
        long_def = (
            "To move swiftly on foot so that both feet leave the ground during each stride, "
            "faster than walking, especially in a competitive race or urgent flight from danger."
        )
        cleaned = bdp.clean_text(long_def, 120)
        self.assertEqual(cleaned, long_def)
        self.assertNotIn("…", cleaned)

        # 2) Arabic->English gloss sanitizer preserves genuine English qualifiers while stripping IPA/romanization
        self.assertEqual(
            bdp.sanitize_arabic_entry_english_gloss("to eat (transitive) كَتَبَ (kataba)"),
            "to eat (transitive) كَتَبَ",
        )
        self.assertEqual(
            bdp.sanitize_arabic_entry_english_gloss("heart (anatomy) /qalb/ (qalb)"),
            "heart (anatomy) (qalb)",
        )
        self.assertEqual(
            bdp.sanitize_arabic_entry_english_gloss("to run (figurative) /dʒa.raː/ (ʔakala)"),
            "to run (figurative)",
        )
        # Sibling inflection lines without "inflection of" prefix must be rejected
        self.assertEqual(
            bdp.sanitize_arabic_entry_english_gloss(
                "يَأْكُلَ (yaʔkula) /jaʔ.ku.la/: third-person masculine singular non-past active subjunctive"
            ),
            "",
        )
        self.assertEqual(
            bdp.sanitize_arabic_entry_english_gloss(
                "inflection of أَكَلَ (ʔakala): يَأْكُلُ (yaʔkulu) /jaʔ.ku.lu/: third-person masculine singular non-past active indicative"
            ),
            "",
        )
        self.assertTrue(
            bdp._RAW_INFLECTION_LEAK_RE.search(
                "يَأْكُلَ (yaʔkula) /jaʔ.ku.la/: third-person masculine singular non-past active subjunctive"
            )
        )

        # 3) Exported pack JSON headers report schema v5 cleanly
        import gzip
        import json
        import tempfile

        with tempfile.NamedTemporaryFile(suffix=".json.gz", delete=False) as tf:
            out_gz = tf.name
        try:
            bdp.serialize_pack(
                words_list=[{"word": "eat", "lang": "en", "rank": 100, "senses": [{"pos": "verb", "def": long_def, "ar": "أَكَلَ"}]}],
                idioms_list=[],
                reverse_list=[],
                out_path=out_gz,
                compounds_list=[],
                build_id="v5-unit-test",
            )
            with gzip.open(out_gz, "rt", encoding="utf-8") as gz:
                payload = json.load(gz)
            self.assertEqual(payload["version"], 6)
            self.assertEqual(payload["packSchemaVersion"], 6)
            self.assertEqual(payload["meta"]["packSchemaVersion"], 6)
            self.assertEqual(payload["words"][0]["senses"][0]["def"], long_def)
        finally:
            if os.path.exists(out_gz):
                os.remove(out_gz)

    def test_big_quality_fix_items_1_to_8_and_new_integrity_gates(self):
        # 1) spring curated entry: distinct per-sense Arabic, no sprung sense, custody sense fixed, exAr present
        spring_senses = bdp.CURATED_CORE_WORDS["spring"]["senses"]
        self.assertGreaterEqual(len(spring_senses), 10)
        ar_list = [s["ar"] for s in spring_senses]
        self.assertEqual(len(set(ar_list)), len(ar_list), "spring senses must not share identical Arabic list")
        self.assertFalse(any(s["def"].strip().lower() == "sprung" for s in spring_senses))
        custody = [s for s in spring_senses if "custody" in s["def"].lower()]
        self.assertTrue(custody and "يُفْرِجُ" in custody[0]["ar"] and "أشتم" not in custody[0]["ar"])
        self.assertTrue(all(s.get("exAr") for s in spring_senses), "Every spring sense should have exAr")

        # 2) run curated entry: includes all 4 adjective senses + exAr
        run_senses = bdp.CURATED_CORE_WORDS["run"]["senses"]
        run_adj_defs = [s["def"].lower() for s in run_senses if s["pos"] == "adjective"]
        self.assertGreaterEqual(len(run_adj_defs), 4)
        self.assertTrue(any("liquid" in d for d in run_adj_defs))
        self.assertTrue(any("smuggled" in d for d in run_adj_defs))
        self.assertTrue(any("mould" in d or "mold" in d for d in run_adj_defs))
        self.assertTrue(any("exhausted" in d for d in run_adj_defs))
        self.assertTrue(all(s.get("exAr") for s in run_senses if s.get("examples")))

        # 3) Idioms in the long/short/on the run have non-template defAr and matching exAr
        for phrase in ("in the long run", "in the short run", "on the run"):
            meta = bdp.ALL_CURATED_IDIOMS_MAP[phrase]
            self.assertTrue(meta["defAr"])
            self.assertFalse(meta["defAr"].startswith("تعبير اصطلاحي"))
            self.assertTrue(meta["exAr"])

        # 4) Definition normalization fixes (of a zoology) and stray period space
        self.assertEqual(bdp.strip_definition_markers("(of a zoology) A genus animal ."), ("A genus animal.", ["zoology"]))
        self.assertEqual(bdp.strip_definition_markers("A genus (of a zoology) animal .")[0], "A genus (zoology) animal.")
        cleaned, labels = bdp.strip_definition_markers("(of a zoology) Exhausted; depleted .")
        self.assertEqual(cleaned, "Exhausted; depleted.")
        self.assertIn("zoology", labels)

        # 5) Ellipsis, embedded Latin alibi, and short fragment rejection
        self.assertFalse(bdp.is_clean_arabic_example("... من ر ..."))
        self.assertFalse(bdp.is_clean_arabic_example("قدم alibi كدليل في المحكمة."))
        self.assertTrue(bdp.is_clean_arabic_example("تقرير AI دقيق"))
        self.assertFalse(bdp.is_clean_arabic_gloss("تقرير alibi"))
        self.assertTrue(bdp.is_clean_arabic_gloss("عَرْضٌ تَقْدِيمِيٌّ"))
        self.assertTrue(bdp.is_template_example("Run away."))
        self.assertTrue(bdp.is_template_example("He runs."))
        self.assertTrue(bdp.is_template_example("Run!"))
        self.assertTrue(bdp.is_template_example("Truncated example ..."))

        # 6) Symbol POS rejection and bare inflected gloss check
        self.assertIn("symbol", bdp.SYMBOL_OR_JUNK_POS)
        self.assertTrue(bdp.is_bare_inflected_sense_gloss("sprung", "spring"))
        self.assertFalse(bdp.is_bare_inflected_sense_gloss("To leap upward suddenly.", "spring"))

        # 7) New integrity gates trip cleanly on synthetic defects
        from collections import defaultdict
        words_map = {}
        rev = defaultdict(dict)
        for i, v in enumerate(bdp.GOLDEN_VERBS_30):
            ar_g = "يَأْكُلُ" if v == "eat" else "يَفْعَلُ"
            words_map[v] = {"word": v, "lang": "en", "rank": i + 1, "senses": [{"pos": "verb", "def": f"to {v}", "ar": ar_g}]}
        for gv in bdp.GOLDEN_18_VERBS:
            c_meta = bdp.CURATED_CORE_WORDS[gv]
            words_map[gv] = {
                "word": gv, "lang": "en", "rank": words_map.get(gv, {}).get("rank", 40),
                "forms": [dict(f) for f in (c_meta.get("forms") or [])],
                "senses": [dict(s) for s in (c_meta.get("senses") or [])],
            }
        words_map["human"] = {
            "word": "human", "lang": "en", "rank": 120,
            "forms": [{"form": "humans", "label": "Plural"}],
            "senses": [dict(s) for s in bdp.CURATED_CORE_WORDS["human"]["senses"]],
            "relatedTerms": [dict(rt) for rt in bdp.CURATED_RELATED_TERMS["human"]],
        }
        words_map["because"] = {
            "word": "because", "lang": "en", "rank": 50,
            "senses": [{"pos": "conjunction", "def": "for the reason that", "ar": "لِأَنَّ"}],
            "colloquialArabic": [{"dialect": "egyptian", "arabic": "عَلَشَان", "arabicNormalized": "علشان", "glossEn": "because", "msaEquivalent": "لِأَنَّ", "exampleAr": "", "exampleEn": "", "partOfSpeech": "conj", "source": "s"}],
        }
        words_map["want"]["informalSlang"] = [{"term": "wanna", "arabicMeaning": "عَايِز", "registerLabel": "colloquial", "partOfSpeech": "verb", "exampleEn": "I wanna go", "exampleAr": "عَايِز أَرُوح"}]
        bdp.apply_curated_arabic_verbs(words_map, rev)
        words_map["badword"] = {
            "word": "badword",
            "lang": "en",
            "rank": 500,
            "senses": [
                {"pos": "verb", "def": "First verb sense copied.", "ar": "نَفْسُ الْمَعْنَى؛ مَعْنًى ثَانٍ؛ مَعْنًى ثَالِثٌ", "examples": ["Example with ..."], "exAr": ["مثال alibi ..."]},
                {"pos": "verb", "def": "Second sense copied.", "ar": "نَفْسُ الْمَعْنَى؛ مَعْنًى ثَانٍ؛ مَعْنًى ثَالِثٌ"},
                {"pos": "verb", "def": "Third sense copied.", "ar": "نَفْسُ الْمَعْنَى؛ مَعْنًى ثَانٍ؛ مَعْنًى ثَالِثٌ"},
                {"pos": "verb", "def": "badworded", "ar": "يَقْفِزُ"},
                {"pos": "symbol", "def": "ISO code for test .", "ar": "رَمْزٌ"},
            ],
        }
        idioms_map = {
            ph: {"phrase": ph, "def": "d", "defAr": "تَعْرِيفٌ وَاضِحٌ", "ar": "تَعْبِيرٌ شَائِعٌ", "ex": "This is a real sentence.", "exAr": "هَذِهِ جُمْلَةٌ حَقِيقِيَّةٌ.", "cat": "IDIOM", "rank": 10}
            for ph in bdp.GOLDEN_15_IDIOMS
        }
        compounds_list = bdp.build_compounds_and_link_components(words_map, defaultdict(dict))
        rev_list = [
            {"ar": "مر", "voc": "مُرّ", "matches": [{"en": "bitter", "pos": "adj", "def": "bitter", "rank": 50, "src": "c"}]},
            {"ar": "مر", "voc": "مَرَّ", "matches": [{"en": "pass", "pos": "verb", "def": "pass", "rank": 60, "src": "c"}]},
            {"ar": "مر", "voc": "مَرّ", "matches": [{"en": "passage", "pos": "noun", "def": "passage", "rank": 70, "src": "c"}]},
        ]
        rep = bdp.evaluate_pack_quality_gates(words_map, idioms_map, rev_list, compressed_bytes=1024, compounds_list=compounds_list)
        for gate_name in (
            "symbol_pos_leaks",
            "ellipsis_truncation_leaks",
            "latin_word_in_arabic_leaks",
            "def_stray_space_leaks",
            "duplicated_sense_gloss_leaks",
            "bare_inflected_sense_leaks",
        ):
            self.assertIn(gate_name, rep["failed_integrity_gates"], f"Expected {gate_name} in failed_integrity_gates")

    def test_run_excludes_scots_rin_and_inflections_from_variants_and_leads_with_yajri(self):
        from collections import defaultdict
        words_map = {
            "run": {
                "word": "run",
                "lang": "en",
                "rank": 15,
                "forms": [
                    {"form": "runs", "label": "Third-person singular"},
                    {"form": "ran", "label": "Past simple"},
                    {"form": "running", "label": "Present participle"},
                ],
                "variants": [
                    {"word": "rin", "labelEn": "Scots", "labelAr": "لهجة اسكتلندية"},
                    {"word": "ran", "labelEn": "Nonstandard form", "labelAr": "صيغة غير قياسية"},
                ],
                "senses": [
                    {"pos": "verb", "def": "To move swiftly on foot faster than a walk.", "ar": "يَرْكُضُ"},
                ],
            }
        }
        idioms_map = {}
        rev = defaultdict(dict)
        bdp.apply_curated_core_words(words_map, rev, idioms_map=idioms_map)
        bdp.vocalize_pack_and_reconcile_reverse(words_map, idioms_map, rev)
        run_variants = {v["word"].lower() for v in (words_map["run"].get("variants") or [])}
        self.assertNotIn("rin", run_variants)
        self.assertNotIn("ran", run_variants)
        self.assertTrue(bdp.normalize_arabic_key(words_map["run"]["senses"][0]["ar"]).startswith("يجري"))

    def test_spring_quality_overrides_variants_idioms_and_function_words(self):
        from collections import defaultdict
        words_map = {
            "spring": {
                "word": "spring",
                "lang": "en",
                "rank": 400,
                "variants": [
                    {"word": "strain", "labelEn": "Alt. form", "labelAr": "صيغة بديلة"},
                    {"word": "sprain", "labelEn": "Dialectal", "labelAr": "لهجة"},
                ],
                "senses": [
                    {"pos": "verb", "def": "Release from custody", "ar": "وَثَبَ؛ قَفَزَ؛ أَشْتَمَ؛ أَطْلَقَ سَرَاحَ"},
                    {"pos": "verb", "def": "Sense A copied", "ar": "وَثَبَ؛ قَفَزَ؛ أَحَاطَ؛ أَطْلَقَ سَرَاحَ"},
                    {"pos": "verb", "def": "Sense B copied", "ar": "وَثَبَ؛ قَفَزَ؛ أَحَاطَ؛ أَطْلَقَ سَرَاحَ"},
                    {"pos": "verb", "def": "Sense C copied", "ar": "وَثَبَ؛ قَفَزَ؛ أَحَاطَ؛ أَطْلَقَ سَرَاحَ"},
                ],
            }
        }
        rev = defaultdict(dict)
        idioms_map = {}
        bdp.apply_curated_core_words(words_map, rev, idioms_map=idioms_map)
        bdp.apply_curated_idioms(idioms_map)
        bdp.finalize_word_senses(words_map)

        sp = words_map["spring"]
        # C1: false variants strain/sprain removed
        self.assertFalse(sp.get("variants"))
        # A1: wrong token أشتم stripped and duplicated multi-item gloss cleared
        for s in sp["senses"]:
            ar_norm = bdp.normalize_arabic_key(s.get("ar") or "")
            self.assertNotIn("اشتم", ar_norm)
        self.assertIn("shortAr", sp)
        # A3: essential function words populated with Arabic
        for fw in ("the", "to", "of", "and", "in"):
            self.assertIn(fw, words_map)
            self.assertTrue(bdp.has_arabic(words_map[fw]["senses"][0]["ar"]))
        # C3: spring idioms/phrasal verbs present with Arabic, definition, and example
        for sp_id in ("spring up", "spring on", "spring chicken", "spring cleaning", "spring a leak"):
            self.assertIn(sp_id, idioms_map)
            self.assertTrue(bdp.has_arabic(idioms_map[sp_id]["ar"]))
            self.assertTrue(idioms_map[sp_id]["ex"])
        # A2: manual override fixes known bad MT sentences
        tr = bdp.LocalRoundTripTranslator(enable_mt=False)
        self.assertIn("الإِطَارُ", tr.translate_definition_verified("The tire sprang a leak."))
        self.assertFalse(tr.last_used_mt)
        self.assertIn("يَرْتَدُّ", tr.translate_definition_verified("Spring back; spring away from an impact."))

    def test_correlative_ellipsis_proverbs_grammar_labels_and_unverified_idiom_counting(self):
        # A7: correlative ellipsis legitimate; leading/trailing/garbled truncated rejected
        self.assertFalse(bdp.has_ellipsis_truncation("Used in either ... or constructions."))
        self.assertFalse(bdp.has_ellipsis_truncation("neither ... nor"))
        self.assertTrue(bdp.has_ellipsis_truncation("...من ر ..."))
        self.assertTrue(bdp.has_ellipsis_truncation("Incomplete example..."))

        # A6: real proverbs are classified as proverbs and not dropped as noise
        proverb = "a journey of a thousand miles begins with a single step"
        self.assertTrue(bdp.is_proverb_phrase(proverb))
        self.assertFalse(bdp.is_noise_or_mnemonic_idiom(proverb, "Every great undertaking starts with a small action."))

        # C2: bare grammar label is rejected as standalone Arabic gloss
        self.assertTrue(bdp.is_bare_grammar_label_ar("لازم"))
        self.assertFalse(bdp.is_clean_arabic_gloss("لازم"))
        self.assertFalse(bdp.is_clean_arabic_gloss("متعدٍّ"))

        # A5: Arabic alternative spelling / plural of redirect detected
        is_fo, base, *_ = bdp.extract_arabic_form_of_info("alternative spelling of كِتَاب")
        self.assertTrue(is_fo)
        self.assertEqual(base, "كِتَاب")
        is_fo2, base2, *_ = bdp.extract_arabic_form_of_info("(dated) plural of بَيْت")
        self.assertTrue(is_fo2)
        self.assertEqual(base2, "بَيْت")

        # A4: empty ar='' idioms counted in idioms_missing_arabic, NOT idioms_with_unverified_arabic
        idioms_map = {
            "empty idiom": {"phrase": "empty idiom", "def": "missing ar", "ar": "", "arStatus": "missing_arabic", "arabicVerified": False, "cat": "IDIOM"},
            "unv idiom": {"phrase": "unv idiom", "def": "unverified non-empty", "ar": "تَعْبِير", "arStatus": "arabic_unverified", "arabicVerified": False, "cat": "IDIOM"},
        }
        rep = bdp.evaluate_pack_quality_gates({}, idioms_map, [], compressed_bytes=1024, compounds_list=[])
        self.assertEqual(rep["idioms_missing_arabic"], 1)
        self.assertEqual(rep["idioms_with_unverified_arabic"], 1)

    def test_part_a_gate_false_positive_fixes_and_opus_mt_model(self):
        # 1) Legitimate pronoun definitions are NOT raw inflection leaks; real verb form-of dumps ARE
        self.assertFalse(bdp.is_raw_inflection_leak("second-person singular masculine pronoun"))
        self.assertFalse(bdp.is_raw_inflection_leak("first-person plural possessive determiner"))
        self.assertTrue(bdp.is_raw_inflection_leak("inflection of أَكَلَ: third-person masculine singular non-past active indicative"))
        self.assertTrue(bdp.is_raw_inflection_leak("masculine singular active indicative"))
        self.assertTrue(bdp.is_raw_inflection_leak("second-person singular non-past"))
        # Preserved by sanitizer
        self.assertEqual(
            bdp.sanitize_arabic_entry_english_gloss("second-person singular masculine pronoun"),
            "second-person singular masculine pronoun",
        )

        # 2) Rhetorical trailing ellipsis like 'I wonder...' is allowed; real truncation is rejected
        self.assertFalse(bdp.has_ellipsis_truncation("I wonder..."))
        self.assertFalse(bdp.has_ellipsis_truncation("Speak of the devil..."))
        self.assertTrue(bdp.has_ellipsis_truncation("...من ر ..."))
        self.assertTrue(bdp.has_ellipsis_truncation("He went to the..."))
        self.assertTrue(bdp.has_ellipsis_truncation("a..."))
        self.assertTrue(bdp.has_ellipsis_truncation("word..."))

        # 3) Long proverbs (> 12 words) are NOT flagged as noise_idiom_leaks
        long_proverb = "you can lead a horse to water but you cannot make him drink"
        self.assertTrue(bdp.is_proverb_phrase(long_proverb))
        self.assertFalse(bdp.is_noise_or_mnemonic_idiom(long_proverb, "You can offer help, not force action."))
        self.assertFalse(
            bdp.is_noise_or_mnemonic_idiom(
                "even when the path is long and hard every small step still brings you closer",
                "Encouraging saying about steady effort.",
                tags={"proverb"},
                pos="proverb",
            )
        )

        # 4) top_100_verbs_and_nouns_with_10_senses_pct excludes closed-class function words
        rich_senses = [{"pos": "verb", "def": f"Sense {i}", "ar": f"معنى{i}"} for i in range(10)]
        words_map = {
            "the": {"word": "the", "lang": "en", "rank": 1, "senses": [{"pos": "noun", "def": "article use", "ar": "ال"}]},
            "it": {"word": "it", "lang": "en", "rank": 2, "senses": [{"pos": "noun", "def": "pronoun use", "ar": "هو"}]},
            "run": {"word": "run", "lang": "en", "rank": 20, "senses": rich_senses},
        }
        rep = bdp.evaluate_pack_quality_gates(words_map, {}, [], compressed_bytes=1024, compounds_list=[])
        self.assertEqual(rep["top_100_verbs_and_nouns_with_10_senses_pct"], 100.0)

        # 5) Helsinki-NLP/opus-mt-en-ar is configured as primary free open EN->AR MT model
        self.assertEqual(bdp.LocalRoundTripTranslator.HF_EN_AR_MODEL, "Helsinki-NLP/opus-mt-en-ar")
        self.assertIn("Helsinki-NLP/opus-mt-tc-big-en-ar", bdp.LocalRoundTripTranslator.HF_EN_AR_FALLBACK_MODELS)

        # 6) Coverage gates are quality (non-blocking), never integrity
        gate_by_name = {g["name"]: g for g in rep["gates"]}
        for q_name in (
            "shown_idioms_complete_pct",
            "shown_idioms_with_arabic_pct",
            "idioms_with_arabic_pct",
            "idioms_complete_pct",
            "senses_with_arabic_pct",
            "top10k_first3_arabic_pct",
        ):
            self.assertEqual(gate_by_name[q_name]["gate_class"], "quality")
            self.assertFalse(gate_by_name[q_name]["hard"])

    def test_ci_failure_fixes_arz_rev_ellipsis_and_mt_stats(self):
        from collections import defaultdict
        import gzip
        import json
        import tempfile

        # 1) Egyptian Arabic & reverse prefix pronoun/grammar exemptions vs hard leaks
        self.assertFalse(bdp.is_raw_inflection_leak("[egyptian] first-person plural subject prefix"))
        self.assertFalse(bdp.is_raw_inflection_leak("[egyptian] second-person singular masculine attached pronoun"))
        self.assertTrue(bdp.is_raw_inflection_leak("[egyptian] inflection of أَكَلَ (ʔakala): third-person non-past"))
        self.assertTrue(bdp.is_raw_inflection_leak("[egyptian] masculine singular non-past active indicative"))

        # 2) Expanded legitimate trailing & inline English ellipses vs true truncation
        self.assertFalse(bdp.has_ellipsis_truncation("I wonder..."))
        self.assertFalse(bdp.has_ellipsis_truncation("To be continued..."))
        self.assertFalse(bdp.has_ellipsis_truncation("I wonder... what happened?"))
        self.assertFalse(bdp.has_ellipsis_truncation("make ... out of"))
        self.assertTrue(bdp.has_ellipsis_truncation("Truncated example ..."))
        self.assertTrue(bdp.has_ellipsis_truncation("...من ر ..."))
        self.assertTrue(bdp.has_ellipsis_truncation("He went to the..."))
        self.assertTrue(bdp.has_ellipsis_truncation("a..."))
        self.assertTrue(bdp.has_ellipsis_truncation("word..."))

        # 3) build_reverse_list_from_reconciled strips raw inflection & ellipsis leaks
        rev_raw = defaultdict(dict)
        rev_raw[("بياكل", "بِيَاكُل")]["eat_bad"] = {
            "en": "eat", "pos": "verb",
            "def": "[egyptian] inflection of أَكَلَ: third-person non-past active indicative",
            "rank": 100, "src": "colloquial_egyptian",
        }
        rev_raw[("بياكل", "بِيَاكُل")]["eat_ellipsis"] = {
            "en": "eat", "pos": "verb",
            "def": "[egyptian] He went to the...",
            "rank": 100, "src": "colloquial_egyptian",
        }
        rev_raw[("بيقول", "بِيقُول")]["say_ok"] = {
            "en": "say", "pos": "verb",
            "def": "[egyptian] to say, speak",
            "rank": 100, "src": "colloquial_egyptian",
        }
        rev_list = bdp.build_reverse_list_from_reconciled(rev_raw)
        self.assertEqual(len(rev_list), 1)
        self.assertEqual(rev_list[0]["ar"], "بيقول")

        # 4) finalize_word_senses strips truncated defs for both EN & AR and sanitizes AR raw inflection defs
        wmap = {
            "demo": {
                "word": "demo", "lang": "en", "rank": 500,
                "senses": [
                    {"pos": "noun", "def": "A valid meaning.", "ar": "نَمُوذَج"},
                    {"pos": "noun", "def": "Cut off at the...", "ar": "مَقْطُوع"},
                ],
            },
            "ar:بِيت": {
                "word": "بِيت", "lang": "ar", "rank": 500,
                "senses": [
                    {"pos": "noun", "def": "house /beːt/ (beːt)", "ar": "بِيت"},
                    {"pos": "noun", "def": "Truncated definition ...", "ar": "بِيت"},
                ],
            },
        }
        bdp.finalize_word_senses(wmap)
        self.assertEqual([s["def"] for s in wmap["demo"]["senses"]], ["A valid meaning."])
        self.assertEqual([s["def"] for s in wmap["ar:بِيت"]["senses"]], ["house"])

        # 5) OPUS-MT telemetry emitted by enrich_and_prune_coverage & preserved across verify_built_pack
        counters = defaultdict(int)
        translator = bdp.LocalRoundTripTranslator(enable_mt=False)
        translator.cache["|A valid meaning."] = "نَمُوذَجٌ وَاضِحٌ"
        bdp.enrich_and_prune_coverage(wmap, {}, translator, {}, counters)
        self.assertIn("mt_stats", counters)
        self.assertIn("elapsed_seconds", counters["mt_stats"])
        self.assertIn("mt_attempted", counters["mt_stats"])
        self.assertIn("mt_translated_ok", counters["mt_stats"])
        self.assertIn("cache_hits", counters["mt_stats"])

        with tempfile.TemporaryDirectory() as td:
            pack_p = os.path.join(td, "p.json.gz")
            rep_p = os.path.join(td, "r.json")
            bdp.serialize_pack(list(wmap.values()), [], rev_list, pack_p, build_id="v5-mt-stats-test")
            with open(rep_p, "w", encoding="utf-8") as rf:
                json.dump({"mt_stats": counters["mt_stats"], "removed_counts": {}}, rf)
            vrep = bdp.verify_built_pack(pack_p, rep_p)
            self.assertEqual(vrep["mt_stats"]["backend"], counters["mt_stats"]["backend"])
            with gzip.open(pack_p, "rt", encoding="utf-8") as gz:
                self.assertEqual(json.load(gz)["packSchemaVersion"], 6)

    def test_ellipsis_legit_multiclause_ar_sanitization_and_full_logging(self):
        # Legitimate ellipses allowed
        for ok_txt in (
            "I wonder...",
            "alright then..., well then...",
            "To be continued...",
            "I wonder... what happened?",
            "make ... out of",
            "well..., maybe...",
            "oh..., I see...",
        ):
            self.assertFalse(bdp.has_ellipsis_truncation(ok_txt), f"Should allow legitimate ellipsis: {ok_txt!r}")

        # Truly truncated text still blocked
        for bad_txt in (
            "...من ر ...",
            "He went to the...",
            "alright then..., he went to the...",
            "Truncated example ...",
            "word...",
            "ذهب إلى ...",
            "something..., ...",
        ):
            self.assertTrue(bdp.has_ellipsis_truncation(bad_txt), f"Should reject truncated ellipsis: {bad_txt!r}")

        # finalize_word_senses keeps legitimate AR->EN gloss ellipsis and strips only truncated gloss parts
        wmap = {
            "ar:طيب": {
                "word": "طيب", "lang": "ar", "rank": 200,
                "senses": [
                    {"pos": "interjection", "def": "طيب", "ar": "alright then..., well then...; He went to the..."},
                ],
            },
            "ar:مثال": {
                "word": "مثال", "lang": "ar", "rank": 201,
                "senses": [
                    {"pos": "noun", "def": "مثال", "ar": "Truncated definition ..."},
                ],
            },
        }
        bdp.finalize_word_senses(wmap)
        self.assertEqual(wmap["ar:طيب"]["senses"][0]["ar"], "alright then..., well then...")
        self.assertNotIn("ar", wmap["ar:مثال"]["senses"][0])

        # print_failed_gates_summary prints ALL offending ellipsis_truncation_leaks entries (> 50)
        import io
        from contextlib import redirect_stdout
        many_leaks = [f"word_{i}:def:clipped text {i}..." for i in range(1, 66)]
        rep = {
            "gates": [{
                "name": "ellipsis_truncation_leaks",
                "gate_class": "integrity",
                "value": str(len(many_leaks)),
                "threshold": "== 0",
                "passed": False,
                "hard": True,
                "samples": many_leaks,
            }],
            "failed_gate_samples": {"ellipsis_truncation_leaks": many_leaks},
        }
        buf = io.StringIO()
        with redirect_stdout(buf):
            bdp.print_failed_gates_summary(rep)
        out = buf.getvalue()
        self.assertIn("65. word_65:def:clipped text 65...", out)
        self.assertIn("Blocking Integrity Failures: ellipsis_truncation_leaks", out)

    def test_opus_enrichment_filtering_highlighting_and_crucial_overrides(self):
        import json
        import opus_corpora_enrichment as oce

        # Clean parallel pair accepted
        self.assertTrue(oce.is_clean_parallel_pair(
            "Early action is crucial for public health in 2025.",
            "التحرك المبكر حاسم للصحة العامة في عام 2025.",
        ))
        # Digit mismatch rejected
        self.assertFalse(oce.is_clean_parallel_pair(
            "The treaty was signed in 1998 by leaders.",
            "تم توقيع المعاهدة في عام 2012 من قبل القادة.",
        ))
        # Subtitle noise / speaker dash mismatch rejected
        self.assertFalse(oce.is_clean_parallel_pair(
            "- Hello there friend!",
            "مرحباً يا صديقي!",
        ))
        self.assertFalse(oce.is_clean_parallel_pair(
            "OpenSubtitles.org presents this movie tonight.",
            "يقدم موقع الترجمات هذا الفيلم الليلة.",
        ))
        # Extreme length ratio rejected
        self.assertFalse(oce.is_clean_parallel_pair(
            "This is a very long English sentence that should never match a tiny Arabic fragment.",
            "كلمة فقط.",
        ))
        # Short expression filter accepts 2-5 word pairs, rejects digits/long strings
        self.assertTrue(oce.is_clean_short_expression_pair("crucial factor", "عامل حاسم"))
        self.assertFalse(oce.is_clean_short_expression_pair("crucial", "حاسم"))
        self.assertFalse(oce.is_clean_short_expression_pair("section 42 crucial item", "بند حاسم"))

        # Conservative Arabic highlight: matches normalized token (>=3 letters, optional ال/clitic), returns "" if uncertain
        self.assertEqual(
            oce.find_reliable_target_highlight("هذا قَرَارٌ حَاسِمٌ للغاية.", ["حاسم؛ فاصل"]),
            "حَاسِمٌ",
        )
        self.assertEqual(
            oce.find_reliable_target_highlight("هذا أمر مختلف تماماً.", ["حاسم؛ فاصل"]),
            "",
        )

        # Canonical domain mapping never invents domains for untagged text
        self.assertEqual(oce.canonical_domain_from_tag("medicine"), "medical")
        self.assertEqual(oce.canonical_domain_from_tag("politics"), "political")
        self.assertEqual(oce.canonical_domain_from_tag("unknown_xyz"), "")

        # Verify manual_ar_overrides.json has distinct crucial senses plus crucially/cruciality
        overrides_path = os.path.join(os.path.dirname(__file__), "manual_ar_overrides.json")
        with open(overrides_path, "r", encoding="utf-8") as f:
            overrides = json.load(f)
        exact = overrides.get("exact_en_to_ar", {})
        self.assertIn("Essential; decisive for determining the outcome of something.", exact)
        self.assertIn("Shaped like a cross (anatomy or botany).", exact)
        self.assertIn("In a decisive, vital, or critically important manner.", exact)
        self.assertIn("The quality or state of being crucial or decisive.", exact)

        # Validate 20-word benchmark report structure
        wmap = {
            "crucial": {
                "word": "crucial", "lang": "en",
                "senses": [
                    {"pos": "adj", "def": "extremely important", "ar": "حاسم", "domains": ["general"]},
                    {"pos": "adj", "def": "shaped like a cross", "ar": "صليبي الشكل", "domains": ["medical"]},
                ],
                "expressions": [{"src": "crucial vote", "ar": "تصويت حاسم", "domain": "political", "source": "OPUS UN"}],
                "examplesRich": [{"en": "A crucial vote happened today.", "ar": "حدث تصويت حاسم اليوم.", "src": "OPUS UN", "domain": "political"}],
            }
        }
        report20 = oce.validate_20_common_words(wmap)
        self.assertEqual(len(report20), 20)
        self.assertTrue(report20["crucial"]["present"])
        self.assertEqual(report20["crucial"]["distinct_ar"], 2)
        self.assertIn("medical", report20["crucial"]["domains"])

    def test_gemini_ar_meanings_validation_cache_resume_and_secret_safety(self):
        import io
        import tempfile
        from contextlib import redirect_stderr
        import gemini_ar_meanings as gam

        # 1) Missing API key builds cleanly with clear warning and merges dict meanings
        with tempfile.TemporaryDirectory() as td:
            wmap = {
                "crucial": {
                    "word": "crucial", "lang": "en", "rank": 1500,
                    "senses": [
                        {"pos": "adjective", "def": "Extremely important or decisive.", "ar": "حاسم", "verified": True},
                        {"pos": "adjective", "def": "Shaped like a cross.", "ar": "صَلِيبِيُّ الشَّكْل", "verified": True},
                    ],
                },
                "rareword": {
                    "word": "rareword", "lang": "en", "rank": 20000,
                    "senses": [{"pos": "noun", "def": "A seldom used term."}],
                },
            }
            stderr_buf = io.StringIO()
            with redirect_stderr(stderr_buf):
                stats_nokey = gam.enrich_words_with_gemini_meanings(
                    words_map=wmap,
                    cache_dir=td,
                    enable_gemini=True,
                    api_key="",
                    sleep_fn=lambda _s: None,
                )
            self.assertFalse(stats_nokey["key_present"])
            self.assertIn("GEMINI_API_KEY", stderr_buf.getvalue())
            self.assertEqual(stats_nokey["words_completed_total"], 0)
            self.assertEqual(wmap["crucial"]["shortArSource"], "dict")
            self.assertFalse(wmap["crucial"]["shortArAi"])

            # 2) Mock Gemini response: batches most frequent first, validates strictly, prefers diacritics
            fake_secret = "AIzaTESTSECRETKEY1234567890ABCDEFG"
            calls = []

            def fake_request(batch, key, model):
                calls.append(([item["w"] for item in batch], key, model))
                if batch[0]["w"] == "crucial":
                    return (
                        {
                            "crucial": [
                                {"ar": "حَاسِم", "pos": "adjective", "sIdx": 0},       # valid + diacritized (upgrades dict حاسم!)
                                {"ar": "فَاصِل", "pos": "adjective", "sIdx": 0},       # valid
                                {"ar": "مَصِيرِيّ", "pos": "adjective", "sIdx": 0},     # valid
                                {"ar": "جَوْهَرِيّ", "pos": "adjective", "sIdx": 0},    # valid
                                {"ar": "ضَرُورِيّ", "pos": "adjective", "sIdx": 0},     # valid
                                {"ar": "حاسم", "pos": "adjective", "sIdx": 0},         # duplicate skeleton -> deduped
                                {"ar": "critical", "pos": "adjective", "sIdx": 0},     # Latin -> rejected
                                {"ar": "صفة", "pos": "adjective", "sIdx": 0},          # bare grammar label -> rejected
                                {"ar": "خَاطِئ", "pos": "verb", "sIdx": 99},            # bad POS & bad sIdx -> rejected
                                {"ar": "مُبْهَم...", "pos": "adjective", "sIdx": 0},    # ellipsis -> rejected
                            ],
                        },
                        200,
                        None,
                        "",
                    )
                return ({}, 200, None, "")

            stats_run1 = gam.enrich_words_with_gemini_meanings(
                words_map=wmap,
                cache_dir=td,
                enable_gemini=True,
                api_key=fake_secret,
                batch_size=1,
                min_interval_seconds=0.0,
                request_fn=fake_request,
                sleep_fn=lambda _s: None,
            )
            # Frequency ordering: crucial (1500) before rareword (20000)
            self.assertEqual([c[0][0] for c in calls], ["crucial", "rareword"])
            self.assertEqual(stats_run1["words_completed_this_run"], 1)
            self.assertEqual(stats_run1["words_completed_total"], 1)
            self.assertEqual(stats_run1["words_with_ai_in_pack"], 1)
            self.assertTrue(wmap["crucial"]["shortArAi"])
            self.assertEqual(wmap["crucial"]["shortArSource"], "ai_merged")
            # Diacritized form preserved & deduped, dict sense kept
            self.assertEqual(wmap["crucial"]["shortAr"][0], "حَاسِم")
            self.assertIn("صَلِيبِيُّ الشَّكْل", wmap["crucial"]["shortAr"])
            self.assertEqual(len(wmap["crucial"]["shortAr"]), 6)

            # 3) Resume test: cached word ("crucial") is NOT requested again!
            calls.clear()
            stats_run2 = gam.enrich_words_with_gemini_meanings(
                words_map=wmap,
                cache_dir=td,
                enable_gemini=True,
                api_key=fake_secret,
                batch_size=1,
                min_interval_seconds=0.0,
                request_fn=fake_request,
                sleep_fn=lambda _s: None,
            )
            self.assertEqual([c[0][0] for c in calls], ["rareword"])
            self.assertEqual(stats_run2["words_completed_before"], 1)
            self.assertEqual(stats_run2["words_completed_total"], 1)

            # 4) Secret redaction check
            self.assertNotIn(fake_secret, gam._redact_secret(f"error with {fake_secret}", fake_secret))

            # 5) Serialize & verify_built_pack preserve gemini_stats and v6 schema
            pack_p = os.path.join(td, "v6_pack.json.gz")
            rep_p = os.path.join(td, "v6_rep.json")
            bdp.serialize_pack(
                list(wmap.values()), [], [], pack_p,
                build_id="v6-gemini-test", gemini_stats=stats_run2,
            )
            vrep = bdp.verify_built_pack(pack_p, rep_p)
            self.assertEqual(vrep["gemini_stats"]["words_completed_total"], 1)
            self.assertEqual(vrep["gemini_stats"]["words_with_ai_in_pack"], 1)
            md_p = os.path.join(td, "v6_rep.md")
            bdp.write_markdown_report(vrep, md_p, "test")
            with open(md_p, "r", encoding="utf-8") as mf:
                md_text = mf.read()
            self.assertIn("Gemini Arabic Meanings (CI)", md_text)
            self.assertIn("completed=`1/2`", md_text)
            self.assertNotIn(fake_secret, md_text)


if __name__ == "__main__":
    unittest.main()
