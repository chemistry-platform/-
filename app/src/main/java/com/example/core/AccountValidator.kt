package com.example.core

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

data class BilingualMessage(
    val en: String,
    val ar: String
) {
    fun combined(): String = "$en\n$ar"
}

sealed class AccountValidationResult<out T> {
    data class Valid<T>(val value: T) : AccountValidationResult<T>()
    data class Invalid(val message: BilingualMessage) : AccountValidationResult<Nothing>()
}

data class ValidatedFullName(
    val displayName: String,
    val normalizedName: String
)

data class CountryPhoneRule(
    val isoCode: String,
    val nameEn: String,
    val nameAr: String,
    val dialCode: String, // Digits only, e.g., "20"
    val trunkZero: Boolean,
    val minNationalLen: Int,
    val maxNationalLen: Int,
    val nationalPattern: Regex
) {
    val dialPrefix: String get() = "+$dialCode"
}

object AccountValidator {

    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val ARABIC_TASHKEEL_TATWEEL_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val WORD_LETTERS_ONLY_REGEX = Regex("^[A-Za-z\\u0621-\\u064A\\u0671-\\u06D3\\u06EE-\\u06FF]+$")
    private val E164_REGEX = Regex("^\\+[1-9][0-9]{6,14}$")
    private val BIRTH_DATE_YMD_REGEX = Regex("^(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})$")
    private val BIRTH_DATE_DMY_REGEX = Regex("^(\\d{1,2})[-/](\\d{1,2})[-/](\\d{4})$")

    val SUPPORTED_COUNTRIES: List<CountryPhoneRule> = listOf(
        CountryPhoneRule("EG", "Egypt", "مصر", "20", true, 8, 10, Regex("^(1[0125]\\d{8}|[2-9]\\d{7,8})$")),
        CountryPhoneRule("SA", "Saudi Arabia", "السعودية", "966", true, 8, 9, Regex("^(5\\d{8}|1[1-7]\\d{7})$")),
        CountryPhoneRule("AE", "United Arab Emirates", "الإمارات", "971", true, 8, 9, Regex("^(5[024568]\\d{7}|[2-4679]\\d{7})$")),
        CountryPhoneRule("KW", "Kuwait", "الكويت", "965", false, 8, 8, Regex("^[2569]\\d{7}$")),
        CountryPhoneRule("QA", "Qatar", "قطر", "974", false, 8, 8, Regex("^[34567]\\d{7}$")),
        CountryPhoneRule("BH", "Bahrain", "البحرين", "973", false, 8, 8, Regex("^[1367]\\d{7}$")),
        CountryPhoneRule("OM", "Oman", "عُمان", "968", false, 8, 8, Regex("^[279]\\d{7}$")),
        CountryPhoneRule("JO", "Jordan", "الأردن", "962", true, 8, 9, Regex("^(7[789]\\d{7}|[2356]\\d{7})$")),
        CountryPhoneRule("PS", "Palestine", "فلسطين", "970", true, 8, 9, Regex("^(5[69]\\d{7}|[2489]\\d{7})$")),
        CountryPhoneRule("LB", "Lebanon", "لبنان", "961", true, 7, 8, Regex("^([3789]\\d{6,7}|[1456]\\d{6})$")),
        CountryPhoneRule("IQ", "Iraq", "العراق", "964", true, 8, 10, Regex("^(7[3-9]\\d{8}|[1-6]\\d{7})$")),
        CountryPhoneRule("SY", "Syria", "سوريا", "963", true, 8, 9, Regex("^(9\\d{8}|[1-5]\\d{7})$")),
        CountryPhoneRule("YE", "Yemen", "اليمن", "967", true, 7, 9, Regex("^(7[01378]\\d{7}|[1-7]\\d{6,7})$")),
        CountryPhoneRule("LY", "Libya", "ليبيا", "218", true, 8, 9, Regex("^(9[1-5]\\d{7}|[2-8]\\d{7})$")),
        CountryPhoneRule("TN", "Tunisia", "تونس", "216", false, 8, 8, Regex("^[234579]\\d{7}$")),
        CountryPhoneRule("DZ", "Algeria", "الجزائر", "213", true, 8, 9, Regex("^([567]\\d{8}|[234]\\d{7})$")),
        CountryPhoneRule("MA", "Morocco", "المغرب", "212", true, 9, 9, Regex("^[567]\\d{8}$")),
        CountryPhoneRule("SD", "Sudan", "السودان", "249", true, 9, 9, Regex("^[19]\\d{8}$")),
        CountryPhoneRule("MR", "Mauritania", "موريتانيا", "222", false, 8, 8, Regex("^[234]\\d{7}$")),
        CountryPhoneRule("SO", "Somalia", "الصومال", "252", true, 7, 9, Regex("^[1-9]\\d{6,8}$")),
        CountryPhoneRule("DJ", "Djibouti", "جيبوتي", "253", false, 8, 8, Regex("^[27]\\d{7}$")),
        CountryPhoneRule("US", "United States / Canada", "الولايات المتحدة / كندا", "1", false, 10, 10, Regex("^[2-9]\\d{2}[2-9]\\d{6}$")),
        CountryPhoneRule("GB", "United Kingdom", "المملكة المتحدة", "44", true, 9, 10, Regex("^[1-9]\\d{8,9}$")),
        CountryPhoneRule("DE", "Germany", "ألمانيا", "49", true, 7, 12, Regex("^[1-9]\\d{6,11}$")),
        CountryPhoneRule("FR", "France", "فرنسا", "33", true, 9, 9, Regex("^[1-9]\\d{8}$")),
        CountryPhoneRule("IT", "Italy", "إيطاليا", "39", false, 8, 11, Regex("^[03]\\d{7,10}$")),
        CountryPhoneRule("ES", "Spain", "إسبانيا", "34", false, 9, 9, Regex("^[6789]\\d{8}$")),
        CountryPhoneRule("NL", "Netherlands", "هولندا", "31", true, 9, 9, Regex("^[1-9]\\d{8}$")),
        CountryPhoneRule("TR", "Turkey", "تركيا", "90", true, 10, 10, Regex("^[2-5]\\d{9}$")),
        CountryPhoneRule("IN", "India", "الهند", "91", true, 10, 10, Regex("^[6-9]\\d{9}$")),
        CountryPhoneRule("PK", "Pakistan", "باكستان", "92", true, 9, 10, Regex("^[2-9]\\d{8,9}$")),
        CountryPhoneRule("BD", "Bangladesh", "بنغلاديش", "880", true, 9, 10, Regex("^1[3-9]\\d{8}$")),
        CountryPhoneRule("ID", "Indonesia", "إندونيسيا", "62", true, 9, 12, Regex("^[1-9]\\d{8,11}$")),
        CountryPhoneRule("MY", "Malaysia", "ماليزيا", "60", true, 8, 10, Regex("^1\\d{7,9}$")),
        CountryPhoneRule("NG", "Nigeria", "نيجيريا", "234", true, 8, 10, Regex("^[1-9]\\d{7,9}$")),
        CountryPhoneRule("ZA", "South Africa", "جنوب أفريقيا", "27", true, 9, 9, Regex("^[1-9]\\d{8}$")),
        CountryPhoneRule("KE", "Kenya", "كينيا", "254", true, 9, 9, Regex("^[17]\\d{8}$")),
        CountryPhoneRule("BR", "Brazil", "البرازيل", "55", true, 10, 11, Regex("^[1-9]\\d{9,10}$")),
        CountryPhoneRule("AU", "Australia", "أستراليا", "61", true, 9, 9, Regex("^[2-8]\\d{8}$")),
        CountryPhoneRule("JP", "Japan", "اليابان", "81", true, 9, 10, Regex("^[1-9]\\d{8,9}$")),
        CountryPhoneRule("CN", "China", "الصين", "86", true, 10, 11, Regex("^1[3-9]\\d{9}$")),
        CountryPhoneRule("KR", "South Korea", "كوريا الجنوبية", "82", true, 9, 10, Regex("^[1-9]\\d{8,9}$")),
        CountryPhoneRule("RU", "Russia", "روسيا", "7", false, 10, 10, Regex("^[3489]\\d{9}$"))
    )

    val DEFAULT_COUNTRY: CountryPhoneRule = SUPPORTED_COUNTRIES.first() // Egypt +20

    fun countryByIso(iso: String): CountryPhoneRule =
        SUPPORTED_COUNTRIES.firstOrNull { it.isoCode.equals(iso, ignoreCase = true) } ?: DEFAULT_COUNTRY

    /**
     * Splits an E.164 phone number into its matching [CountryPhoneRule]
     * and national number digits (matching longest dial code first).
     */
    fun splitPhoneE164(e164: String): Pair<CountryPhoneRule, String> {
        val normalized = normalizeDigits(e164).trim().removePrefix("+")
        val digitsOnly = normalized.filter { it.isDigit() }
        val matched = SUPPORTED_COUNTRIES
            .sortedByDescending { it.dialCode.length }
            .firstOrNull { digitsOnly.startsWith(it.dialCode) }
        return if (matched != null) {
            matched to digitsOnly.removePrefix(matched.dialCode)
        } else {
            DEFAULT_COUNTRY to digitsOnly
        }
    }

    /**
     * Converts Arabic-Indic (٠-٩) and Extended Arabic-Indic (۰-۹) digits to ASCII '0'-'9'.
     */
    fun normalizeDigits(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Exact parity with Supabase `_acct_normalize_name`:
     * trim, collapse repeated spaces, remove tashkeel and tatweel,
     * normalize alef forms (أ إ آ ٱ -> ا), ya/alef maqsura (ى -> ي),
     * ta marbuta (ة -> ه), lowercase English.
     */
    fun normalizeFullName(raw: String): String {
        val noDiacritics = ARABIC_TASHKEEL_TATWEEL_REGEX.replace(raw.trim(), "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        val sb = StringBuilder(noDiacritics.length)
        for (ch in noDiacritics) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                'ة' -> sb.append('ه')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .lowercase(Locale.US)
    }

    fun validateFullName(raw: String): AccountValidationResult<ValidatedFullName> {
        val cleanedDisplay = raw.trim().replace(MULTI_SPACE_REGEX, " ")
        if (cleanedDisplay.isEmpty()) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "Please enter your full name (three names).",
                    ar = "يرجى إدخال الاسم الكامل (ثلاثة أسماء)."
                )
            )
        }

        val words = cleanedDisplay.split(" ").filter { it.isNotEmpty() }
        if (words.size < 3) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "Please enter your full name (three names).",
                    ar = "يرجى إدخال الاسم الكامل (ثلاثة أسماء)."
                )
            )
        }

        for (word in words) {
            val lettersOnly = ARABIC_TASHKEEL_TATWEEL_REGEX.replace(word, "")
            if (lettersOnly.isEmpty() || !WORD_LETTERS_ONLY_REGEX.matches(lettersOnly)) {
                return AccountValidationResult.Invalid(
                    BilingualMessage(
                        en = "Full name must contain Arabic or English letters only.",
                        ar = "يجب أن يحتوي الاسم على حروف عربية أو إنجليزية فقط."
                    )
                )
            }
            if (lettersOnly.length < 2) {
                return AccountValidationResult.Invalid(
                    BilingualMessage(
                        en = "Each part of the name must be at least 2 letters.",
                        ar = "يجب أن يتكون كل جزء من الاسم من حرفين على الأقل."
                    )
                )
            }
        }

        return AccountValidationResult.Valid(
            ValidatedFullName(
                displayName = cleanedDisplay,
                normalizedName = normalizeFullName(cleanedDisplay)
            )
        )
    }

    fun validateAndFormatPhone(
        country: CountryPhoneRule,
        rawInput: String
    ): AccountValidationResult<String> {
        val converted = normalizeDigits(rawInput).trim()
        if (converted.isEmpty()) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "Enter your phone number.",
                    ar = "أدخل رقم الهاتف."
                )
            )
        }

        // Reject any letters or unexpected characters (only digits, +, spaces, hyphens, parentheses, dots allowed)
        for (ch in converted) {
            if (!ch.isDigit() && ch != '+' && ch != ' ' && ch != '-' && ch != '(' && ch != ')' && ch != '.') {
                return AccountValidationResult.Invalid(
                    BilingualMessage(
                        en = "Enter a valid phone number using digits only.",
                        ar = "أدخل رقم هاتف صحيحاً بالأرقام فقط."
                    )
                )
            }
        }

        var compact = converted.replace(Regex("[\\s\\-().]"), "")
        var activeCountry = country

        if (compact.startsWith("+")) {
            val digitsAfterPlus = compact.drop(1)
            if (digitsAfterPlus.any { !it.isDigit() }) {
                return AccountValidationResult.Invalid(
                    BilingualMessage(
                        en = "Enter a valid phone number.",
                        ar = "أدخل رقم هاتف صحيحاً."
                    )
                )
            }
            if (digitsAfterPlus.startsWith(country.dialCode)) {
                compact = digitsAfterPlus.removePrefix(country.dialCode)
            } else {
                // Check if pasted number matches another supported country dial code (longest prefix first)
                val matched = SUPPORTED_COUNTRIES
                    .sortedByDescending { it.dialCode.length }
                    .firstOrNull { digitsAfterPlus.startsWith(it.dialCode) }
                if (matched != null) {
                    activeCountry = matched
                    compact = digitsAfterPlus.removePrefix(matched.dialCode)
                } else {
                    return AccountValidationResult.Invalid(
                        BilingualMessage(
                            en = "Select the matching country code for your phone number.",
                            ar = "اختر كود الدولة المطابق لرقم الهاتف."
                        )
                    )
                }
            }
        } else if (compact.startsWith("00") && compact.length > 4) {
            val digitsAfter00 = compact.drop(2)
            if (digitsAfter00.startsWith(country.dialCode)) {
                compact = digitsAfter00.removePrefix(country.dialCode)
            } else {
                val matched = SUPPORTED_COUNTRIES
                    .sortedByDescending { it.dialCode.length }
                    .firstOrNull { digitsAfter00.startsWith(it.dialCode) }
                if (matched != null) {
                    activeCountry = matched
                    compact = digitsAfter00.removePrefix(matched.dialCode)
                }
            }
        }

        if (compact.any { !it.isDigit() }) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "Enter a valid phone number.",
                    ar = "أدخل رقم هاتف صحيحاً."
                )
            )
        }

        // Strip national trunk '0' when appropriate (e.g. Egypt 010... -> 10...)
        if (activeCountry.trunkZero && compact.startsWith("0")) {
            compact = compact.dropWhile { it == '0' }
        }

        if (compact.length < activeCountry.minNationalLen ||
            compact.length > activeCountry.maxNationalLen ||
            !activeCountry.nationalPattern.matches(compact) ||
            compact.all { it == compact[0] } && compact.all { it == '0' }
        ) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "Enter a valid ${activeCountry.nameEn} phone number.",
                    ar = "أدخل رقم هاتف صحيحاً لدولة ${activeCountry.nameAr}."
                )
            )
        }

        val e164 = "+${activeCountry.dialCode}$compact"
        if (!E164_REGEX.matches(e164)) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "Enter a valid international phone number.",
                    ar = "أدخل رقم هاتف دولياً صحيحاً."
                )
            )
        }

        return AccountValidationResult.Valid(e164)
    }

    fun validateBirthDate(
        rawInput: String,
        todayIsoOverride: String? = null
    ): AccountValidationResult<String> {
        val converted = normalizeDigits(rawInput).trim()
        if (converted.isEmpty()) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "Enter your birth date.",
                    ar = "أدخل تاريخ الميلاد."
                )
            )
        }

        val ymdMatch = BIRTH_DATE_YMD_REGEX.matchEntire(converted)
        val dmyMatch = if (ymdMatch == null) BIRTH_DATE_DMY_REGEX.matchEntire(converted) else null
        if (ymdMatch == null && dmyMatch == null) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "Use YYYY-MM-DD or DD/MM/YYYY format, or pick from the calendar.",
                    ar = "استخدم صيغة YYYY-MM-DD أو DD/MM/YYYY، أو اختر من التقويم."
                )
            )
        }

        val year = (ymdMatch?.groupValues?.get(1) ?: dmyMatch?.groupValues?.get(3))?.toIntOrNull()
        val month = (ymdMatch?.groupValues?.get(2) ?: dmyMatch?.groupValues?.get(2))?.toIntOrNull()
        val day = (ymdMatch?.groupValues?.get(3) ?: dmyMatch?.groupValues?.get(1))?.toIntOrNull()
        if (year == null || month == null || day == null || month !in 1..12 || day !in 1..31) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "Enter a valid calendar birth date.",
                    ar = "أدخل تاريخ ميلاد صحيحاً."
                )
            )
        }

        val calendar = GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            isLenient = false
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
        }

        val verifiedValid = runCatching {
            calendar.timeInMillis
            calendar.get(Calendar.YEAR) == year &&
                calendar.get(Calendar.MONTH) == (month - 1) &&
                calendar.get(Calendar.DAY_OF_MONTH) == day
        }.getOrDefault(false)

        if (!verifiedValid) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "This calendar date does not exist.",
                    ar = "تاريخ الميلاد هذا غير صحيح تقويمياً."
                )
            )
        }

        val iso = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
        val todayIso = todayIsoOverride ?: currentTodayIso()

        if (year < 1900 || iso > todayIso) {
            return AccountValidationResult.Invalid(
                BilingualMessage(
                    en = "Birth date must be between 1900 and today.",
                    ar = "يجب أن يكون تاريخ الميلاد بين عام 1900 واليوم."
                )
            )
        }

        return AccountValidationResult.Valid(iso)
    }

    fun formatUtcMillisToIso(utcMillis: Long): String {
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            timeInMillis = utcMillis
        }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun parseIsoToUtcMillis(iso: String): Long? {
        val normalized = normalizeDigits(iso).trim()
        val ymd = BIRTH_DATE_YMD_REGEX.matchEntire(normalized)
        val dmy = if (ymd == null) BIRTH_DATE_DMY_REGEX.matchEntire(normalized) else null
        if (ymd == null && dmy == null) return null
        val y = (ymd?.groupValues?.get(1) ?: dmy?.groupValues?.get(3))?.toIntOrNull() ?: return null
        val m = (ymd?.groupValues?.get(2) ?: dmy?.groupValues?.get(2))?.toIntOrNull() ?: return null
        val d = (ymd?.groupValues?.get(3) ?: dmy?.groupValues?.get(1))?.toIntOrNull() ?: return null
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            isLenient = false
            clear()
            set(y, m - 1, d, 0, 0, 0)
        }
        return runCatching { cal.timeInMillis }.getOrNull()
    }

    fun currentTodayIso(): String {
        val cal = Calendar.getInstance(Locale.US)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }
}
