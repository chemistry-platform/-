# Al-Makhzanji Status

## Done
- **Pack Schema v5 & Integrity Gates (`.github/scripts/build_dictionary_pack.py`)**:
  - Upgraded `PACK_SCHEMA_VERSION = 5` (`version`, `packSchemaVersion`, `meta.packSchemaVersion`), matched end-to-end with `OfflinePackManager.REQUIRED_PACK_SCHEMA_VERSION = 5`.
  - Per-sense WordNet/OMWN/Wiktionary gloss matching so polysemous entries (`spring`, `run`) never copy a whole headword translation list onto unrelated senses; normalized sequential `1..N` sense numbering.
  - Filtered `Symbol` POS noise (`symbol` mapped to `رمز`, never `كلمة`), `(of a zoology)` -> cleaned `Zoology` tag, and stray spaces before punctuation (`" ."` -> `"."`).
  - Rejected ellipsis truncation (`...` / `…`), embedded Latin words in Arabic, raw Wiktionary inflection prose, and bare inflected sense glosses (`sprung` as a standalone sense gloss for `spring`).
  - Curated 12-sense `spring` (everyday first), 4 adjective senses + bilingual examples for `run` with `"يَجْرِي؛ يَرْكُضُ"` leading the primary sense, excluded Scots `"rin"` and normal inflections (`"ran"`) from `variants`, and provided real non-template Arabic explanations/examples for `in the long run`, `in the short run`, and `on the run`.
  - Enforced 6 integrity gates (`symbol_pos_leaks`, `ellipsis_truncation_leaks`, `latin_word_in_arabic_leaks`, `def_stray_space_leaks`, `duplicated_sense_gloss_leaks`, `bare_inflected_sense_leaks`), `dialect_forms_merged_into_other_entries` variant guard, and Python unit tests (`test_build_dictionary_pack.py`).
- **Runtime Symmetry (Android Core & Data)**:
  - `SentenceVerificationGate.kt`: Added `isBareInflectedSenseGloss` alongside `hasEllipsisTruncation`, `hasEmbeddedLatinWordInArabic`, `isCleanArabicGloss`, `isCleanArabicExplanation`, `repairArabicGloss`, `repairArabicExplanation`, `isTemplateExample`, `strictExampleMatchesSense`, `sanitizeWiktionaryArabicInflectionText`, and `cleanSynonymList`.
  - `WiktionaryHtmlParser.kt`: Tightened `matchBestArabicTranslation` and stop-word filtering so single weak token collisions never overwrite polysemous senses.
  - `LexiconRepository.kt`: Fixed `ensureWordReadyForOpen` Flow cancellation (`firstOrNull`), added progressive early local `Success(isUpdating = true)` emission for offline-pack/cached words in both `observeEnglishToArabicWord` and `observeArabicToEnglishWord`, filtered `SYMBOL_OR_JUNK_POS` / ellipsis / bare-inflected glosses in `fetchFreeDictionarySource`, `fetchWiktionaryByLanguageBlock`, `parseDatamuseWordNetSenses`, and `mergeArabicWordEntry`, stripped `"rin"` & inflections from `dialectVariants`, and guarded `recordHistory` against Arabic-less dialect stubs.
- **UI, UX, Theme & Localization**:
  - **Language Direction Switch**: Entire `LanguageSwapBar` clickable, `DirectionToggleChip` and ViewModel toggles (`WordDetailViewModel`, `QuickTranslateViewModel`, `SentenceLookupViewModel`) toggle direction and clear opposite-script queries consistently even during active typing, focusing search input with updated hints.
  - **Loading State**: Replaced blank white screen in `WordDetailScreen` with M3 loading card + `CircularProgressIndicator` (`word_detail_loading_state`) plus instant cached/pack resolution.
  - **Theme Defaults & Clean Light Palette**: `ThemeMode.DARK` default in `ThemePreferences.kt`; neutralized Light surfaces (`LightCanvas`, `LightSurfaceElevated`, `LightOutline`) and removed all dark-green accents across Light and High-Contrast Light palettes in `Color.kt`.
  - **Arabic UI Localization & Sequential Sense Numbers**: Bilingual UI labels across `WordDetailScreen`, `LexiconComponents`, `HomeScreen`, `MoreScreen`, `ColorsScreen`, and `AppLocalization.kt`.
- **CI Workflows**: `.github/workflows/ui-tests.yml` (single-line Gradle execution, connected JUnit XML summary & artifacts) and `.github/workflows/data-packs.yml` (integrity vs quality gate split & release fallback).

## Remaining (CI / External Runtime Only)
- Run GitHub Actions **"Build & Verify Automatic Data Packs"** to publish the full `v5` `dictionary-pack.json.gz` built from live Wiktionary/Kaikki/WordNet/Tatoeba dumps.
- Run GitHub Actions **Instrumented Compose Search Flow Tests** (`SearchFlowInstrumentedTest`) on an Android CI emulator runner.
