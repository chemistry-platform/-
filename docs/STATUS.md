# Al-Makhzanji Status

## Done
- **Pack Schema v5**: Upgraded `PACK_SCHEMA_VERSION = 5` in `.github/scripts/build_dictionary_pack.py` (`version`, `packSchemaVersion`, `meta.packSchemaVersion`), verified compatible with Android `OfflinePackManager` (`REQUIRED_PACK_SCHEMA_VERSION = 4`).
- **Zero Ellipsis Truncation**: Removed `"…"` truncation in `clean_text()` and arbitrary character slices on definitions, examples, and Arabic reverse-index meanings.
- **Arabic Inflection & Gloss Sanitization**: Hardened `_RAW_INFLECTION_LEAK_RE`, `_AR_GRAMMAR_INFLECTION_LEAK_RE`, and `sanitize_arabic_entry_english_gloss()` in `.github/scripts/build_dictionary_pack.py` (aligned with Android `SentenceVerificationGate.sanitizeWiktionaryArabicInflectionText`) to reject sibling non-`inflection of` Wiktionary inflection strings and strip IPA/Arabic romanization while preserving valid English qualifiers (`(transitive)`, `(figurative)`, `(anatomy)`).
- **Lemma Protection, Form-of Rules & Everyday Sense Ordering**: Protected top standard lemmas (`run` never hijacked by Scots `rin`), unified verb form labels without raw dots, ordered everyday core senses first, enforced strict example-sense matching, routed multi-word technical terms to `relatedTerms`, and kept real unverified idioms under `arabic_unverified`.
- **Android UI & Search Trace**: Unified `WordFormsSection`, term/definition translation styling, search state machine + Search trace screen, and v5-compatible cache handling.
- **CI Workflows**: Fixed `.github/workflows/ui-tests.yml` single-line Gradle command & JUnit XML result logging, and `.github/workflows/data-packs.yml` integrity vs quality gate reporting.

## Remaining (CI / External Runtime Only)
- Run GitHub Actions **"Build & Verify Automatic Data Packs"** to publish the `v5` `dictionary-pack.json.gz` release built from the full Kaikki / WordNet / Tatoeba dumps + cached Argos round-trip MT.
- Run GitHub Actions **Android Instrumented Tests** (`SearchFlowInstrumentedTest`) on the CI emulator runner.
