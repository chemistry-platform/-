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
        for skel in ("مر", "علم", "كتب", "ملك", "درس", "شعر"):
            self.assertIn(skel, bdp.AMBIGUOUS_AR_SKELETONS)
            self.assertEqual(bdp.selective_diacritize_arabic(skel), skel)

        # Unambiguous words get vocalized safely
        self.assertNotEqual(bdp.selective_diacritize_arabic("استخدام"), "استخدام")
        self.assertTrue(bdp.has_diacritics(bdp.selective_diacritize_arabic("استخدام")))
        self.assertTrue(bdp.has_diacritics(bdp.selective_diacritize_arabic("تطوير")))
        self.assertTrue(bdp.has_diacritics(bdp.selective_diacritize_arabic("مكتبة")))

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

    def test_fixture_gate_passes_cleanly(self):
        report = bdp.run_fixture_verification()
        self.assertTrue(report["passed"], f"Fixture gate failed: {report}")
        self.assertGreaterEqual(report["senses_with_arabic_pct"], 90.0)
        self.assertEqual(report["top10k_first3_arabic_pct"], 100.0)
        self.assertEqual(report["idioms_complete_pct"], 100.0)
        self.assertEqual(report["inflected_idiom_leaks"], 0)
        self.assertGreaterEqual(report["diacritized_top10k_pct"], 90.0)
        self.assertGreaterEqual(report["diacritized_reverse_pct"], 80.0)


if __name__ == "__main__":
    unittest.main()
