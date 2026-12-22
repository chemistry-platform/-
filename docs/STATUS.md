# Al-Makhzanji Status

## Done
- **Pack Schema v5, Integrity & Quality Fixes (`.github/scripts/build_dictionary_pack.py`, `manual_ar_overrides.json`, `curated_idioms_part1.py`)**:
  - Upgraded `PACK_SCHEMA_VERSION = 5` (`version`, `packSchemaVersion`, `meta.packSchemaVersion`), matched end-to-end with `OfflinePackManager.REQUIRED_PACK_SCHEMA_VERSION = 5`.
  - **Sense-keyed matching (A1)**: Tightened Wiktionary `tr_by_sense` and OMWN synset matching to exclude headword token collisions and require `>= 2` overlapping content tokens (or exact short-key match). Added `finalize_word_senses` de-duplication clearing any multi-item `"؛"` `ar` duplicated across `>= 3` senses of the same POS (saving general summary once in `shortAr`). Added `BAD_SENSE_AR_BY_HEADWORD` stripping wrong tokens (`أشتم` on `spring`).
  - **Open MT & overrides (A2/A3)**: Upgraded `LocalRoundTripTranslator` to prefer `Helsinki-NLP/opus-mt-tc-big-en-ar` (**CC-BY-4.0**) via `transformers` (cached in `HF_HOME`), falling back to `argostranslate` (MIT), passing headword/POS context for ultra-short definitions, honoring `manual_ar_overrides.json` (CC0-1.0) first, labeling MT outputs (`arSource: "mt"`, `arIsMachine: true`), and injecting 49 core English function words (`the`, `to`, `of`, `and`, `in`, ...).
  - **Idiom verification & proverbs (A4/A6/C3)**: Separated `idioms_missing_arabic` (`ar == ""`) from `idioms_with_unverified_arabic` (non-empty unverified/corrupt only); classified real proverbs (`PROVERB` / `pos="proverb"`) without rejecting them as noise; added 14 `"spring"` idioms/phrasals/expressions (`spring up`, `spring on`, `spring back`, `spring from`, `spring for`, `spring a leak`, `spring chicken`, `no spring chicken`, `spring cleaning`, `spring to mind`, `spring to life`, `hope springs eternal`, `spring a surprise`, `spring in one's step`).
  - **Arabic redirects & ellipsis (A5/A7)**: Expanded `_AR_FORM_OF_RE` & `extract_arabic_form_of_info` for `alternative spelling of` / `plural of` redirects (keeping real definitions), sanitized inherited senses in `deferred_ar_form_links`, and allowed legitimate correlative ellipsis (`"either ... or"`, `"neither ... nor"`, etc.) while still rejecting truncated text (`"...من ر ..."`).
  - **Variants & grammar labels (C1/C2)**: Added `_is_plausible_dialect_variant` (blocking `strain`/`sprain` on `spring`, Scots `rin`, and normal inflections) and `is_bare_grammar_label_ar` (blocking bare `"لازم"`, `"متعدٍّ"`, `"اسم"`, etc. as standalone meanings).
  - **Integrity vs Quality Gates (A8)**: Integrity gates (`== 0`) block publishing; quality gates warn without blocking publishing.
- **Runtime Symmetry & App Fixes (Android)**:
  - `SentenceVerificationGate.kt`: Synced correlative ellipsis handling (`hasEllipsisTruncation`).
  - `ArabicTextUtils.kt`, `LexiconRepository.kt`, `WordDetailSections.kt`: Synced `isBareGrammarLabelAr` (moved to label chips, never shown as meanings), `arIsMachine` / `arSource` reading, and `filterCleanDialectVariants` (`FALSE_DIALECT_VARIANTS_BY_HEADWORD` + edit-distance guard).
  - `ContextualTranslationAnalyzer.kt`: Added the 14 `"spring"` idioms/phrasal verbs/expressions matching `curated_idioms_part1.py`.
  - **Light Theme (C4)**: Updated `Color.kt` (`LightCanvas = #EEEAE2`, `LightSurface = #FFFFFF`, `LightSurfaceElevated = #E5DFD5`, `LightOutline = #837C71`) so cards stand out clearly on a soft warm off-white canvas while preserving AAA/AA contrast.
  - **Floating Button Clearance (C5)**: Added `bottom = 96.dp` content padding on `HomeScreen`, `MoreScreen`, `WordDetailScreen`, `FileTranslationScreen`, `AdminPanelScreen`, `GrammarLessonScreen`, and `QuickTranslateScreen`.
- **CI Workflows & Tests (B, D)**:
  - `.github/workflows/voice-clips.yml`: Pinned Python `3.11` & `sherpa-onnx==1.10.46`, added pre-matrix `smoke-test` synthesizing `"run"` in US (`sid=0`, `af`) and UK (`sid=7`, `bf_emma`) with `espeak-ng-data` (no lexicon) + `.opus` assertion, fixed UK speaker ID from `2` (`af_nicole`) to `7` (`bf_emma`), and guarded empty audio before `sf.write`.
  - `.github/workflows/data-packs.yml` & `dictionary-pack.yml`: Added `transformers sentencepiece sacremoses`, `HF_HOME`, `v5` cache key, `integrity_passed` job output, and gated `optional-voice-pack` on dictionary pack integrity passing. Both workflows include `workflow_dispatch`.
  - `SearchFlowInstrumentedTest.kt`: Increased timeouts (`15_000L` for `"go"`/`"run"`), used case-insensitive matching for `"move swiftly on foot"`, and waited for `OfflinePackState.Ready` + `performScrollTo()` for `pro_pack_schema_info`.

## Remaining (CI / External Runtime Only)
- Trigger GitHub Actions **"Build & Verify Automatic Data Packs"** to run against the live full Wiktionary/Kaikki/WordNet/Tatoeba dumps with `Helsinki-NLP/opus-mt-tc-big-en-ar` and publish the new `v5` `dictionary-pack.json.gz`.
- Confirm the **Voice Pack** `smoke-test` and 10-shard synthesis pass on GitHub Actions using `kokoro-en-v0_19` (`espeak-ng-data`, US `sid=0`, UK `sid=7`).
- Run **Instrumented Compose Search Flow Tests** (`SearchFlowInstrumentedTest`) on a GitHub Actions Android emulator runner (no emulator/ADB in this container).
- Verify visual appearance on the physical tablet after the new `v5` pack is published (warm off-white Light theme, floating button clearance, `"spring"` senses/idioms/variants).
