package com.example.core

import com.example.domain.model.InflectedFormHeader
import com.example.domain.model.WordEntry
import java.util.Locale

enum class InflectionKind(val arBadge: String, val enBadge: String) {
    THIRD_PERSON_SINGULAR("المفرد الغائب", "3rd person singular"),
    PAST_SIMPLE("الماضي البسيط", "Simple past"),
    PAST_PARTICIPLE("التصريف الثالث", "Past participle"),
    PRESENT_PARTICIPLE("المضارع المستمر (V-ing)", "Present participle"),
    PLURAL("الجمع", "Plural"),
    COMPARATIVE("صيغة المقارنة", "Comparative"),
    SUPERLATIVE("صيغة التفضيل", "Superlative"),
    VARIANT("صيغة أو تهجئة بديلة", "Inflected / variant form")
}

data class ParsedFormOf(
    val baseWord: String,
    val labelEn: String,
    val labelAr: String,
    val kind: InflectionKind,
    val arabicFormMeaning: String = ""
)

object InflectionFormHelper {

    private val WHITESPACE_REGEX = Regex("\\s+")

    private val FORM_OF_PATTERNS: List<Pair<Regex, InflectionKind>> = listOf(
        Regex(
            """^(?:\([^)]*\)\s*)?(?:third[- ]person singular(?:\s+simple\s+present(?:\s+indicative)?)?|3rd[- ]person singular[^of]*)\s+of\s+([A-Za-z][A-Za-z'-]{1,40})\b""",
            RegexOption.IGNORE_CASE
        ) to InflectionKind.THIRD_PERSON_SINGULAR,
        Regex(
            """^(?:\([^)]*\)\s*)?(?:simple past(?:\s+tense)?(?:\s+and\s+past\s+participle)?|past\s+tense(?:\s+and\s+past\s+participle)?|preterite)\s+of\s+([A-Za-z][A-Za-z'-]{1,40})\b""",
            RegexOption.IGNORE_CASE
        ) to InflectionKind.PAST_SIMPLE,
        Regex(
            """^(?:\([^)]*\)\s*)?(?:past\s+participle|passive\s+participle)\s+of\s+([A-Za-z][A-Za-z'-]{1,40})\b""",
            RegexOption.IGNORE_CASE
        ) to InflectionKind.PAST_PARTICIPLE,
        Regex(
            """^(?:\([^)]*\)\s*)?(?:present\s+participle(?:\s+and\s+gerund)?|gerund(?:\s+and\s+present\s+participle)?)\s+of\s+([A-Za-z][A-Za-z'-]{1,40})\b""",
            RegexOption.IGNORE_CASE
        ) to InflectionKind.PRESENT_PARTICIPLE,
        Regex(
            """^(?:\([^)]*\)\s*)?plural(?:\s+form)?\s+of\s+([A-Za-z][A-Za-z'-]{1,40})\b""",
            RegexOption.IGNORE_CASE
        ) to InflectionKind.PLURAL,
        Regex(
            """^(?:\([^)]*\)\s*)?comparative(?:\s+form)?\s+of\s+([A-Za-z][A-Za-z'-]{1,40})\b""",
            RegexOption.IGNORE_CASE
        ) to InflectionKind.COMPARATIVE,
        Regex(
            """^(?:\([^)]*\)\s*)?superlative(?:\s+form)?\s+of\s+([A-Za-z][A-Za-z'-]{1,40})\b""",
            RegexOption.IGNORE_CASE
        ) to InflectionKind.SUPERLATIVE,
        Regex(
            """^(?:\([^)]*\)\s*)?(?:inflection|alternative form|alternative spelling|archaic form|obsolete form|dated form|misspelling|nonstandard spelling|eye dialect(?:\s+spelling)?)\s+of\s+([A-Za-z][A-Za-z'-]{1,40})\b""",
            RegexOption.IGNORE_CASE
        ) to InflectionKind.VARIANT
    )

    private val BROAD_FORM_OF_REGEX = Regex(
        """^(?:\([^)]*\)\s*)?(?:third[- ]person singular|second[- ]person singular|first[- ]person singular|simple present|simple past|past\s+tense|past\s+participle|present\s+participle|gerund\s+of|plural\s+of|comparative\s+(?:form\s+)?of|superlative\s+(?:form\s+)?of|inflection\s+of|alternative\s+(?:form|spelling)\s+of)\b""",
        RegexOption.IGNORE_CASE
    )

    private val NON_INFLECTED_LEMMA_EXCEPTIONS = setOf(
        "news", "series", "species", "lens", "gas", "bus", "plus", "minus", "thus", "yes",
        "this", "his", "its", "us", "pass", "class", "glass", "grass", "mass", "less",
        "bless", "dress", "press", "cross", "loss", "boss", "toss", "kiss", "miss", "mess",
        "guess", "stress", "focus", "bonus", "virus", "campus", "status", "genius", "atlas",
        "canvas", "thanks", "politics", "physics", "mathematics", "economics", "ethics",
        "gymnastics", "measles", "diabetes", "analysis", "basis", "crisis", "thesis",
        "diagnosis", "oasis", "chaos", "ethos", "pathos", "logos",
        "red", "bed", "fed", "led", "wed", "shed", "sled", "speed", "need", "seed", "feed",
        "weed", "bleed", "breed", "greed", "creed", "deed", "heed", "steed", "indeed",
        "hundred", "sacred", "wicked", "naked", "beloved", "blessed",
        "king", "ring", "sing", "wing", "bring", "thing", "spring", "string", "swing",
        "sting", "fling", "cling", "sling", "wring", "morning", "evening", "ceiling",
        "feeling", "meaning", "building", "wedding", "nothing", "something", "anything",
        "everything", "during", "according"
    )

    private val STRICT_PARTICLES = setOf(
        "with", "at", "of", "from", "for", "away", "in", "into", "on", "off", "out", "up",
        "down", "over", "by", "to", "about", "through", "back", "around", "against",
        "along", "across", "behind", "between", "beyond", "under", "onto", "towards",
        "within", "without", "ahead", "apart", "aside", "after"
    )

    val TOP_180_PROTECTED_LEMMAS: Set<String> = setOf(
        "be", "have", "do", "say", "go", "get", "make", "know", "think", "take",
        "see", "come", "want", "look", "use", "find", "give", "tell", "work", "call",
        "try", "ask", "need", "feel", "become", "leave", "put", "mean", "keep", "let",
        "begin", "seem", "help", "talk", "turn", "start", "show", "hear", "play", "run",
        "move", "like", "live", "believe", "hold", "bring", "happen", "write", "provide", "sit",
        "stand", "lose", "pay", "meet", "include", "continue", "set", "learn", "change", "lead",
        "understand", "watch", "follow", "stop", "create", "speak", "read", "allow", "add", "spend",
        "grow", "open", "walk", "win", "offer", "remember", "love", "consider", "appear", "buy",
        "wait", "serve", "die", "send", "expect", "build", "stay", "fall", "cut", "reach",
        "kill", "remain", "eat", "catch", "undertake", "sleep", "drink", "swim", "fly", "sing",
        "drive", "ride", "wear", "break", "choose", "draw", "throw", "teach", "tear", "forget",
        "forgive", "freeze", "hide", "bite", "blow", "shake", "shine", "shoot", "shut", "sink",
        "spin", "split", "spread", "spring", "steal", "stick", "strike", "swear", "sweep", "swing",
        "wake", "bother", "rock", "slay", "bear", "beat", "arise", "rise", "hang",
        "time", "person", "year", "way", "day", "thing", "man", "world", "life", "hand",
        "part", "child", "eye", "woman", "place", "week", "case", "point", "government", "company",
        "number", "group", "problem", "fact", "water", "house", "family", "student", "system", "program",
        "question", "power", "money", "story", "night", "month", "book", "home", "room", "mother",
        "area", "country", "school", "state", "food", "head", "side", "body", "heart", "mind",
        "face", "friend", "father", "hour", "game", "line", "end", "member", "law", "car",
        "city", "community", "name", "president", "team", "minute", "idea", "kid", "back", "parent",
        "reason", "morning", "office", "door", "art", "war", "history", "party", "result", "education",
        "human", "an"
    )

    private val BLOCKED_DIALECT_TARGETS = setOf("rin")
    private val DIALECT_FORM_TAGS = setOf(
        "scots", "dialectal", "regional", "obsolete", "archaic", "dated", "rare",
        "nonstandard", "eye-dialect", "eye dialect", "northern-england", "scotland", "ulster"
    )

    private val KNOWN_IRREGULAR_NOUN_PLURALS: Map<String, Pair<String, String>> = mapOf(
        "children" to ("child" to "أَطْفَال"),
        "men" to ("man" to "رِجَال"),
        "women" to ("woman" to "نِسَاء"),
        "people" to ("person" to "أَشْخَاص / نَاس"),
        "feet" to ("foot" to "أَقْدَام"),
        "teeth" to ("tooth" to "أَسْنَان"),
        "mice" to ("mouse" to "فِئْرَان"),
        "geese" to ("goose" to "إِوَزّ"),
        "oxen" to ("ox" to "ثِيرَان"),
        "knives" to ("knife" to "سَكَاكِين"),
        "leaves" to ("leaf" to "أَوْرَاق"),
        "lives" to ("life" to "حَيَوَات / أَرْوَاح"),
        "wives" to ("wife" to "زَوْجَات"),
        "wolves" to ("wolf" to "ذِئَاب"),
        "thieves" to ("thief" to "لُصُوص"),
        "halves" to ("half" to "أَنْصَاف"),
        "loaves" to ("loaf" to "أَرْغِفَة"),
        "shelves" to ("shelf" to "رُفُوف"),
        "criteria" to ("criterion" to "مَعَايِير"),
        "phenomena" to ("phenomenon" to "ظَوَاهِر"),
        "indices" to ("index" to "فَهَارِس / مُؤَشِّرَات"),
        "matrices" to ("matrix" to "مَصْفُوفَات")
    )

    private val KNOWN_IRREGULAR_VERB_INFLECTIONS: Map<String, ParsedFormOf> = buildMap {
        val bases = VerbFormsGenerator.allIrregularBases()
        for (base in bases) {
            val forms = VerbFormsGenerator.generateEnglishVerbForms(base)
            val v2Tokens = forms.firstOrNull { it.formName.contains("Past simple", ignoreCase = true) }
                ?.wordForm?.split('/')?.map { it.trim().lowercase(Locale.US) }?.toSet().orEmpty()
            val v3Tokens = forms.firstOrNull { it.formName.contains("Past participle", ignoreCase = true) }
                ?.wordForm?.split('/')?.map { it.trim().lowercase(Locale.US) }?.toSet().orEmpty()
            forms.forEach { f ->
                val kind = when {
                    f.formName.contains("Third person", ignoreCase = true) -> InflectionKind.THIRD_PERSON_SINGULAR
                    f.formName.contains("Past simple", ignoreCase = true) -> InflectionKind.PAST_SIMPLE
                    f.formName.contains("Past participle", ignoreCase = true) -> InflectionKind.PAST_PARTICIPLE
                    f.formName.contains("Present participle", ignoreCase = true) -> InflectionKind.PRESENT_PARTICIPLE
                    else -> null
                } ?: return@forEach

                f.wordForm.split('/').map { it.trim().lowercase(Locale.US) }.forEach { token ->
                    if (token.isNotBlank() && !token.contains(' ') && token != base) {
                        if (!containsKey(token)) {
                            val isBothV2AndV3 = token in v2Tokens && token in v3Tokens
                            val labelEn = if (isBothV2AndV3) {
                                "Past tense & past participle of \"$base\""
                            } else {
                                "${kind.enBadge} of \"$base\""
                            }
                            val labelAr = if (isBothV2AndV3) {
                                "الماضي والتصريف الثالث من «$base»"
                            } else {
                                "${kind.arBadge} من «$base»"
                            }
                            put(
                                token,
                                ParsedFormOf(
                                    baseWord = base,
                                    labelEn = labelEn,
                                    labelAr = labelAr,
                                    kind = kind,
                                    arabicFormMeaning = f.arabicMeaning
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun isProtectedLemma(word: String): Boolean {
        val lower = word.trim().lowercase(Locale.US)
        if (lower !in TOP_180_PROTECTED_LEMMAS) return false
        return lower !in KNOWN_IRREGULAR_VERB_INFLECTIONS && lower !in KNOWN_IRREGULAR_NOUN_PLURALS
    }

    fun isBlockedDialectFormOf(
        definition: String,
        targetBase: String,
        senseTags: Collection<String> = emptyList()
    ): Boolean {
        val baseLower = targetBase.trim().lowercase(Locale.US)
        if (baseLower in BLOCKED_DIALECT_TARGETS) return true
        if (senseTags.any { it.trim().lowercase(Locale.US) in DIALECT_FORM_TAGS }) return true
        val lowerDef = definition.lowercase(Locale.US)
        return listOf("scots", "dialectal", "obsolete form", "archaic form", "eye dialect", "misspelling", "nonstandard")
            .any { lowerDef.contains(it) }
    }

    fun isFormOfGloss(definition: String): Boolean {
        if (definition.length < 8 || !containsWordOfFast(definition)) return false
        val clean = definition.replace(WHITESPACE_REGEX, " ").trim()
        if (clean.length < 8 || !clean.contains(" of ", ignoreCase = true)) return false
        return parseFormOfGloss(clean) != null || BROAD_FORM_OF_REGEX.containsMatchIn(clean)
    }

    fun parseFormOfGloss(definition: String): ParsedFormOf? {
        if (definition.length < 8 || !containsWordOfFast(definition)) return null
        val clean = definition.replace(WHITESPACE_REGEX, " ").trim()
        if (clean.length < 8 || !clean.contains(" of ", ignoreCase = true)) return null
        for ((regex, kind) in FORM_OF_PATTERNS) {
            val match = regex.find(clean) ?: continue
            val base = match.groupValues.getOrNull(1)?.trim()
                ?.trimEnd('.', ',', ';', ':', ')', ']', '"', '\'')
                ?.lowercase(Locale.US)
                .orEmpty()
            if (base.length >= 2) {
                if (isBlockedDialectFormOf(clean, base)) return null
                return ParsedFormOf(
                    baseWord = base,
                    labelEn = "${kind.enBadge} of \"$base\"",
                    labelAr = "${kind.arBadge} من «$base»",
                    kind = kind
                )
            }
        }
        return null
    }

    private fun containsWordOfFast(text: String): Boolean {
        val len = text.length
        var i = 0
        while (i < len - 3) {
            if (text[i].isWhitespace()) {
                val c1 = text[i + 1]
                val c2 = text[i + 2]
                if ((c1 == 'o' || c1 == 'O') && (c2 == 'f' || c2 == 'F') && text[i + 3].isWhitespace()) {
                    return true
                }
            }
            i++
        }
        return false
    }

    fun detectKnownInflection(word: String): ParsedFormOf? {
        val lower = word.trim().lowercase(Locale.US)
        if (lower.isBlank() || lower.contains(' ')) return null
        KNOWN_IRREGULAR_VERB_INFLECTIONS[lower]?.let { return it }
        KNOWN_IRREGULAR_NOUN_PLURALS[lower]?.let { (base, ar) ->
            return ParsedFormOf(
                baseWord = base,
                labelEn = "${InflectionKind.PLURAL.enBadge} of \"$base\"",
                labelAr = "${InflectionKind.PLURAL.arBadge} من «$base»",
                kind = InflectionKind.PLURAL,
                arabicFormMeaning = ar
            )
        }
        return null
    }

    fun isKnownInflectedVerbForm(token: String): Boolean {
        val lower = token.trim().lowercase(Locale.US)
        if (lower.length < 3 || lower.contains(' ') || lower in NON_INFLECTED_LEMMA_EXCEPTIONS) return false
        val knownVerb = KNOWN_IRREGULAR_VERB_INFLECTIONS[lower]
        if (knownVerb != null && knownVerb.kind != InflectionKind.PLURAL) return true
        // Regular verb inflection heuristics when paired with a phrasal particle
        if (lower.endsWith("ing") && lower.length >= 5) return true
        if (lower.endsWith("ed") && lower.length >= 4 && !lower.endsWith("eed")) return true
        if (lower.endsWith("ies") && lower.length >= 5) return true
        if ((lower.endsWith("s") && !lower.endsWith("ss") && !lower.endsWith("us") &&
                !lower.endsWith("is") && !lower.endsWith("os") && lower.length >= 4) &&
            KNOWN_IRREGULAR_VERB_INFLECTIONS.values.any { it.baseWord == lower.dropLast(1) || "${it.baseWord}es" == lower }
        ) {
            return true
        }
        return false
    }

    /**
     * Rejects inflected verb + particle noise such as "eats with", "eats at", "eats of",
     * "eats away", "eats into", "eating away", "ate up" while keeping canonical base forms ("eat away").
     */
    fun isInflectedPhrasalNoise(phrase: String, queriedWord: String = ""): Boolean {
        val trimmed = phrase.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
        if (!trimmed.contains(' ')) return false
        val tokens = trimmed.split(' ')
        if (tokens.size < 2) return false
        val head = tokens.first()
        val tailAllParticles = tokens.drop(1).all { it in STRICT_PARTICLES }
        val secondIsParticle = tokens[1] in STRICT_PARTICLES

        if (head in KNOWN_IRREGULAR_VERB_INFLECTIONS && (tailAllParticles || secondIsParticle)) {
            return true
        }
        val queriedLower = queriedWord.trim().lowercase(Locale.US)
        if (queriedLower.isNotBlank() && head == queriedLower && isInflectedVerbToken(head) && (tailAllParticles || secondIsParticle)) {
            return true
        }
        if (tokens.size in 2..3 && tailAllParticles && isKnownInflectedVerbForm(head)) {
            return true
        }
        return false
    }

    fun isInflectedVerbToken(word: String): Boolean {
        val lower = word.trim().lowercase(Locale.US)
        if (lower.length < 2 || lower in NON_INFLECTED_LEMMA_EXCEPTIONS) return false
        if (lower in KNOWN_IRREGULAR_VERB_INFLECTIONS) return true
        if (lower.endsWith("ies") && lower.length >= 5) return true
        if (lower.endsWith("ied") && lower.length >= 5) return true
        if (lower.endsWith("ing") && lower.length >= 5) return true
        if (lower.endsWith("ed") && lower.length >= 4 && !lower.endsWith("eed")) return true
        if (lower.endsWith("s") && !lower.endsWith("ss") && !lower.endsWith("us") &&
            !lower.endsWith("is") && !lower.endsWith("as") && lower.length >= 4
        ) {
            // Avoid classifying base singular nouns like "cats" vs "eats"; only used when queriedWord == head
            return true
        }
        return false
    }

    fun buildInflectedHeader(
        inflectedWord: String,
        parsed: ParsedFormOf,
        baseEntry: WordEntry?
    ): InflectedFormHeader {
        val lowerInf = inflectedWord.trim().lowercase(Locale.US)
        val baseLower = parsed.baseWord.trim().lowercase(Locale.US)
        val fromVerbForms = baseEntry?.verbForms?.firstOrNull { detail ->
            detail.wordForm.split('/').any { it.trim().lowercase(Locale.US) == lowerInf }
        }?.arabicMeaning?.takeIf { it.isNotBlank() }

        val knownSpecMeaning = parsed.arabicFormMeaning.takeIf { it.isNotBlank() }
        val fallbackBaseMeaning = baseEntry?.posGroups
            ?.flatMap { it.senses }
            ?.firstOrNull { !it.definitionArabic.isNullOrBlank() && !isFormOfGloss(it.definition) }
            ?.definitionArabic
            ?.trim()
            .orEmpty()

        val resolvedArabicForm = knownSpecMeaning ?: fromVerbForms ?: fallbackBaseMeaning

        return InflectedFormHeader(
            inflectedWord = inflectedWord.trim(),
            baseWord = baseLower,
            grammaticalLabelEn = parsed.labelEn,
            grammaticalLabelAr = parsed.labelAr,
            arabicMeaning = resolvedArabicForm
        )
    }
}
