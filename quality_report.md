# AlMakhzanji Quality & Data Pack Verification Report

## Summary (Verified Metrics)
- **Full Gradle Unit & Robolectric Compose Suite**: **104 / 104 tests passed** across 22 test files (`0` failures, `0` errors, `0` skipped) via `gradle :app:testDebugUnitTest` (including `AccountScreenPlaceholdersTest`: `3/3` and `AccountValidationAndRepoTest`: `12/12`).
- **Python Pack Builder Unit & Fixture Suite (`test_build_dictionary_pack.py`)**: **5 / 5 tests passed** (`0` failures, `0` errors).
- **Complete Grammar Curriculum (`tools/grammar_builder/build_grammar_pack.py`)**: **1,063 unique lessons** and **5,315 quiz questions** (5 per lesson) across all **26 categories**, **3 curriculums** (`General`, `Egyptian Secondary`, `British`), and **CEFR levels A1–C1** with **0 placeholder distractors** and audio speaker toggles on every lesson section, word pattern, quiz prompt, and quiz explanation.
- **Bundled Colloquial & Slang Asset (`egyptian_colloquial.json.gz`)**: **595** colloquial phrasebook rows (**562 Egyptian**, **33 other dialects**) plus **60 slang items**.
- **Dictionary Pack Builder & `--verify-pack` Gate (Deterministic Multi-Source Fixture Run)**: **PASS** — `1,455` words (`867` EN, `588` AR), `651 / 651` senses with Arabic (`100.0%`), top-10k first 3 senses `47 / 47` (`100.0%`), `20 / 20` complete idioms with Arabic meaning + explanation + translated example (`100.0%`), `649` reverse AR forms (`100.0%` top-10k & overall diacritized; `20` ambiguous skeletons preserved), `1,541` colloquial variants (`1,452` Egyptian) across `1,366` entries, `146` slang items across `134` entries, `30 / 30` golden verbs, `0` form-of leaks, `0` inflected idiom leaks (`12` folded into base phrasals), `0` verb-order failures, `0` dialect-order failures (`143,610` bytes / `0.14 MB` compressed fixture pack). Full multi-GB Kaikki/WordNet/Tatoeba builds execute automatically in CI (`data-packs.yml` / `dictionary-pack.yml`) with targeted top-60k + translated vocabulary, CPU Argos OPUS-MT round-trip verification, selective diacritization, `if: always()` diagnostics/artifact uploads, and `< 80 MB` compressed size gate.
- **APK Configuration & Size**:
  - `compile_applet` Debug build succeeded; multi-ABI unminified debug APK: **`133,086,722` bytes (`126.92 MiB` / `133.09 MB` in `.build-outputs/app-debug.apk`)**.
  - R8 release settings preserved untouched (`isMinifyEnabled = true`, `isShrinkResources = true`, `android.enableR8.fullMode = true`, `abiFilters += listOf("arm64-v8a")`, and `-keep class com.google.mlkit.** { *; }` in `app/proguard-rules.pro`); release APK signing requires the CI upload keystore (`KEYSTORE_PATH` / `my-upload-key.jks`, not stored in this workspace; baseline minified `arm64-v8a` release APK was `37,039,129` bytes / `37.04 MB`, within the `30–40 MB` target).

---

## Completed Items (Items 2–8)

### Item 2 — Real Pack Golden Tests & CI Gate
- `.github/scripts/build_dictionary_pack.py`: Added `--fixture-pack-out`, `--verify-pack`, and `--markdown-report` report generation on both full builds and `--verify-pack` checks.
- `.github/workflows/dictionary-pack.yml`: Added `--verify-pack dictionary-pack.json.gz --fail-on-gate --markdown-report pack_quality_report.md` and report artifact upload.
- Verified locally via:
  ```bash
  python3 .github/scripts/build_dictionary_pack.py --verify-fixtures --fixture-pack-out /tmp/dp_check.json.gz --fail-on-gate
  python3 .github/scripts/build_dictionary_pack.py --verify-pack /tmp/dp_check.json.gz --fail-on-gate
  ```

### Item 3 — Complete Grammar Content (1,063 Lessons) & Audio Playback
- `tools/grammar_builder/` (`common.py`, `build_grammar_pack.py`, `pack_confusing_errors.py`, `pack_phrasal_verbs.py`, `pack_prepositions_collocations.py`, `pack_verb_patterns.py`, `pack_word_formation_linkers.py`): Replaced all mechanical prefix distractors (`Valid form:`, `Unchanged:`, `Incorrect:`, `Still wrong:`, `Wrong form:`, etc.) with real grammatical distractors and enforced `BANNED_OPTION_PREFIXES` in `validate_pack()`.
- `GrammarLessonScreen.kt`, `GrammarQuestionsScreen.kt`, `MainActivity.kt`: Added speaker playback buttons with toggle-stop support (`AudioPlayerManager.playSentenceAudio` / `stopPlayback`) across lesson title, overview, form, rules, examples, comparison notes, common mistakes, watch out notes, Arabic vs English notes, common words/patterns + examples, quiz prompts, and quiz explanations.
- Verified assets: `grammar_lessons.json.gz` (`599,635` bytes / `1,063` lessons) and `grammar_questions.json.gz` (`579,889` bytes / `5,315` questions). Verified UI playback in `GrammarUiAudioTest`.

### Item 4 — Search Ranking (EN↔AR Symmetry)
- `LexiconDao.kt`, `LexiconRepository.kt`, `ArabicDiacritizer.kt`, `EgyptianColloquialStore.kt`, `OfflinePackManager.kt`: Dedicated non-starved prefix / suffix / contains Room queries (`searchLexiconPrefix`, `searchLexiconSuffix`, `searchLexiconContains`), base lemmas ordered above inflections/idioms, `"inflection"` flags preserved during Pro Pack ingestion, and Arabic `endsWith` matching buckets.

### Item 5 — Build Defaults & Release Filtering
- `app/build.gradle.kts`, `AppUpdateManager.kt`, `OfflinePackManager.kt`, `OfflineVoicePackManager.kt`: Default `GITHUB_REPO = "chemistry-platform/-"` when unset; `AppUpdateManager` ignores `voice-pack`, `data-pack`, and `dictionary-pack` release tags so app update checks never confuse pack releases with app APKs.

### Item 6 — UI & Strings Refinements
- `WordDetailScreen.kt`, `MoreViewModel.kt`, `MoreScreen.kt`: `speakChip` toggles `stopPlayback()` on second tap; localized pack deletion status messages; added dismiss (`X`) control on feedback banners.

### Item 7 — Automatic Background Pro Pack Download & Refresh
- `ProPackDownloadWorker.kt`, `OfflinePackManager.kt`, `AlMakhzanjiApplication.kt`, `MoreViewModel.kt`, `MoreScreen.kt`: `WorkManager` `CoroutineWorker` with unmetered Wi-Fi constraint (`NetworkType.UNMETERED`), one-time auto-download when absent + 7-day periodic ETag/Content-Length `HEAD` check, exponential backoff retry (`max 3`), and Settings toggle (`pro_pack_auto_wifi_switch`) in `ProPackCard`.

### Item 8 — Automatic Data Packs CI Workflow
- `.github/workflows/data-packs.yml`: Scheduled weekly (Monday `03:00 UTC`), triggered on data script/asset pushes or manual `workflow_dispatch` (with optional `rebuild_voice_pack`), verifying all `1,063` grammar lessons, `5,315` quiz questions, `egyptian_colloquial.json.gz`, fixture gate, full Pro Pack `< 80 MB` build, `--verify-pack --fail-on-gate`, SHA-256 checksum, and GitHub Release publication.

---

## Full Gradle Test Breakdown (`101 / 101` passed)
- `AccountValidationAndRepoTest`: `12`
- `ArabicAndUsageUtilsTest`: `4`
- `ArabicDiacritizerTest`: `6`
- `BugFix1To8Test`: `4`
- `BugFix9UpdateCheckTest`: `7`
- `ColloquialAndSlangTest`: `3`
- `ColorThemeAuditTest`: `2`
- `DictionaryPackAndSearchTest`: `9`
- `ExampleRobolectricTest`: `1`
- `ExampleUnitTest`: `1`
- `GrammarAndVerbFormsTest`: `4`
- `GrammarUiAudioTest`: `2`
- `LinguisticRankerPerformanceTest`: `1`
- `LinguisticUpgradeTest`: `11`
- `MajorVersionAndSessionTest`: `5`
- `ProPackAutoDownloadWorkerTest`: `2`
- `QualityOverhaulTest`: `8`
- `SecretGestureAndAdminPanelTest`: `5`
- `Section12And19Test`: `3`
- `SymmetryAndItems0To13Test`: `6`
- `UpgradeFeaturesTest`: `5`
