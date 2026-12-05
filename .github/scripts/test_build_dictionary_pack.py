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
        self.assertEqual(report["inflected_idiom_leaks"], 0)
        self.assertEqual(report["ambiguous_skeletons_diacritized_pct"], 100.0)
        self.assertGreaterEqual(report["diacritized_top10k_pct"], 80.0)
        self.assertGreaterEqual(report["diacritized_reverse_pct"], 60.0)

        for gate in report["gates"]:
            expected_status = "PASS" if gate["passed"] else "FAIL"
            expected_line = f"[gate] {gate['name']} | value={gate['value']} | threshold={gate['threshold']} | {expected_status}"
            self.assertIn(expected_line, log_out)


if __name__ == "__main__":
    unittest.main()
