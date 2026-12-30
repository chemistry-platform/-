# Almakhzanji Dictionary — Status

## Done & Verified Locally
- **Part A — Data Pack Integrity Gates & MT (`.github/scripts/build_dictionary_pack.py`, `test_build_dictionary_pack.py`)**:
  - `raw_inflection_text_in_entries`: exempts legitimate pronoun/grammar definitions (`second-person singular masculine pronoun`) while still rejecting raw verb/form-of inflection dumps and transliteration leaks.
  - `noise_idiom_leaks`: passes `tags` and `pos` into `is_noise_or_mnemonic_idiom`, expands proverb matching, preserves long proverbs (>12 words) as `PROVERB`, and prevents curated idioms from tripping conversational-phrase checks.
  - `ellipsis_truncation_leaks`: allows complete contemplative/rhetorical trailing ellipsis (`"I wonder..."`, `"Speak of the devil..."`) and correlatives (`either ... or`), while still rejecting truncated fragments (`"...من ر ..."`, `"Truncated example ..."`, `"Incomplete example..."`, dangling articles).
  - `top_100_verbs_and_nouns_with_10_senses_pct`: excludes closed-class function words (articles, pronouns, prepositions, conjunctions, modals, auxiliaries) so only real lexical verbs and nouns are counted.
  - `LocalRoundTripTranslator`: configured with `Helsinki-NLP/opus-mt-en-ar` (Apache-2.0) as primary and `Helsinki-NLP/opus-mt-tc-big-en-ar` (CC-BY-4.0) fallback, disk-cached, bounded wall clock budget, labeling MT outputs (`arSource="mt"`, `arIsMachine=true`).
  - Coverage gates (`shown_idioms_complete_pct`, `shown_idioms_with_arabic_pct`, `idioms_with_arabic_pct`, `idioms_complete_pct`, `senses_with_arabic_pct`, `top10k_first3_arabic_pct`) remain `gate_class="quality"` (`hard=False`, warn only — never block publishing).
  - Verified: **26/26 Python unit tests PASS** and `--verify-fixtures --fail-on-gate` **PASS** (exit 0).
- **Part B — Word Page**:
  - `VerbPatternCatalog.kt` + collapsible `WordDetailVerbPatterns.kt`: attested active & passive verb patterns (`verb + -ing`, `to-infinitive`, `bare infinitive`, `object + infinitive`, `none`, e.g., `make sb do -> be made to do`), Arabic meanings and examples; never guesses unattested verbs.
  - `PhoneticSimilarityEngine.kt`: offline Soundex + consonant skeleton + Levenshtein edit distance enriching online/offline confusables into **Similar Sound**, **Similar Spelling**, and **Both**.
  - Senses grouped by POS with full expansion (no hard cap), never copying a headword Arabic list across senses.
- **Part C — Search**:
  - Indexed B-tree prefix range search from the first letter (`searchOfflinePackPrefixAlphabetical`, `ORDER BY ... normalizedWord ASC`) with Room `@Index` on `(normalizedWord, lang)` and lazy loading.
- **Part D — Contextual Translation**:
  - `SecureApiKeyStore.kt`: Android Keystore AES-256-GCM encrypted storage for the user's own Gemini API key (no hardcoded keys, no logging).
  - `GeminiSettingsCard.kt`: standalone collapsible Settings card in `MoreScreen.kt` (existing Account/Sign-In UI completely untouched).
  - `GeminiContextualTranslator.kt`: HTTPS free-tier Gemini client sending key strictly in `x-goog-api-key` header, supporting up to **8,000 words** with paragraph-aware chunking, whole-context glossary pass, idiomatic/Egyptian Arabic equivalents + idiom/proverb explanations, and HTTP `429`/`503` retry backoff.
  - `FileTranslationManager.kt`: safe zero-dependency **DOCX** extraction (`ZipInputStream` reading only `word/document.xml`, 5 MB uncompressed zip-bomb cap, DTD/external entities disabled) + `TXT` + text-based `PDF` import into `TranslationScreen`.
  - Automatic fallback to offline **ML Kit** with a prominent **literal-translation warning banner** when offline or no API key is configured.
  - Copy and Save `.txt` actions enabled on contextual translations.
- **Part E — Tablet & RTL Polish**:
  - `TranslationScreen` widened to `840.dp` max width for tablet comfort, solid theme colors (passes `ColorThemeAuditTest`), collapsible cards, RTL Arabic blocks, and `48.dp` touch targets.
- **Preserved Constraints**:
  - Existing sign-in feature untouched.
  - R8 settings (`isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-android-optimize.txt`) and `-keep class com.google.mlkit.** { *; }` preserved unchanged.
  - Verified: **141/141 Kotlin JVM unit tests PASS**.

## Meaning of `"arabic_unverified"`
An idiom is marked `arStatus = "arabic_unverified"` (`arabicVerified = False`) when its Arabic translation is missing (e.g., MT time budget exhausted), had dirty/corrupt text stripped during cleaning, or failed the AR→EN round-trip semantic check. These entries stay hidden from the primary `shown_idioms` list so unverified Arabic never pollutes the main dictionary.

## Remains (Cannot Verify in This Container)
- Live GitHub Actions `"Build, Gate & Publish Pro Pack"` run against full Wiktionary/WordNet/CMUdict dumps and live `Helsinki-NLP/opus-mt-en-ar` translation pass.
- Live Gemini API call (requires the user's own free-tier key entered in Settings).
- Interactive UI testing on a physical Samsung tablet or Android emulator (no emulator/ADB available in this container).
