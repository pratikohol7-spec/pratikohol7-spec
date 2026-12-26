package org.stypox.dicio.util

import java.text.Normalizer
import java.util.Locale

/**
 * Speech recognizers write in the script of the language being spoken, while names of contacts and
 * apps are usually written with Latin letters. This allows comparing the two by sound.
 */
object IndicText {
    private const val VIRAMA = 0x4D
    private const val GURMUKHI_ADDAK = 0xA71
    private const val LATIN = -1
    private const val ARABIC = -2
    private const val OTHER = -3
    private const val DEVANAGARI = 0
    private const val GUJARATI = 3
    private const val TAMIL = 5

    // all Indian scripts between U+0900 and U+0D7F are blocks of 128 characters with equal layouts
    private val VOWELS = mapOf(
        0x04 to "a", 0x05 to "a", 0x06 to "a", 0x07 to "i", 0x08 to "i", 0x09 to "u", 0x0A to "u",
        0x0B to "ri", 0x0D to "e", 0x0E to "e", 0x0F to "e", 0x10 to "ai", 0x11 to "o",
        0x12 to "o", 0x13 to "o", 0x14 to "au", 0x72 to "e",
    )
    private val CONSONANTS = listOf(
        "k", "kh", "g", "gh", "n", "ch", "chh", "j", "jh", "n", "t", "th", "d", "dh", "n",
        "t", "th", "d", "dh", "n", "n", "p", "ph", "b", "bh", "m", "y", "r", "r", "l", "l", "zh",
        "v", "sh", "sh", "s", "h"
    ).mapIndexed { i, s -> Pair(0x15 + i, s) }.toMap()
    private val VOWEL_SIGNS = mapOf(
        0x3E to "a", 0x3F to "i", 0x40 to "i", 0x41 to "u", 0x42 to "u", 0x43 to "ri", 0x45 to "e",
        0x46 to "e", 0x47 to "e", 0x48 to "ai", 0x49 to "o", 0x4A to "o", 0x4B to "o", 0x4C to "au",
    )
    // characters that don't follow the common layout
    private val SPECIAL_CONSONANTS = mapOf(
        'ৰ' to "r", 'ৱ' to "v", 'ୟ' to "y", 'ୱ' to "v",
    )
    private val SPECIAL_LETTERS = mapOf(
        'ৎ' to "t", 'ൺ' to "n", 'ൻ' to "n", 'ർ' to "r", 'ൽ' to "l", 'ൾ' to "l", 'ൿ' to "k",
        '\u0A70' to "n",
    )
    private val ARABIC_LETTERS = mapOf(
        'ا' to "a", 'آ' to "a", 'ب' to "b", 'پ' to "p", 'ت' to "t", 'ٹ' to "t", 'ث' to "s",
        'ج' to "j", 'چ' to "ch", 'ح' to "h", 'خ' to "kh", 'د' to "d", 'ڈ' to "d", 'ذ' to "z",
        'ر' to "r", 'ڑ' to "r", 'ز' to "z", 'ژ' to "z", 'س' to "s", 'ش' to "sh", 'ص' to "s",
        'ض' to "z", 'ط' to "t", 'ظ' to "z", 'ع' to "a", 'غ' to "gh", 'ف' to "f", 'ق' to "q",
        'ک' to "k", 'ك' to "k", 'گ' to "g", 'ل' to "l", 'م' to "m", 'ن' to "n", 'ں' to "n",
        'و' to "o", 'ہ' to "h", 'ه' to "h", 'ھ' to "h", 'ی' to "i", 'ي' to "i", 'ے' to "e",
        'ئ' to "i", 'ؤ' to "o", 'ۃ' to "a", 'ة' to "a",
    )

    private val PHONETIC_REPLACEMENTS = listOf(
        // English words whose spelling is far from how they are pronounced
        "gmail" to "jimel", "mummy" to "mami", "tch" to "\u0001", "chh" to "\u0001", "ch" to "\u0001", "ph" to "f", "wh" to "v",
        "w" to "v", "vh" to "v", "sh" to "s", "zh" to "l", "th" to "t", "dh" to "d", "bh" to "b",
        "gh" to "g", "kh" to "k", "jh" to "j", "z" to "j", "ck" to "k", "c" to "k", "q" to "k",
        "x" to "ks", "ee" to "i", "oo" to "u", "ou" to "u", "y" to "i", "\u0001" to "c",
    )
    private val REPEATED = Regex("(.)\\1+")
    private val VOWELS_REGEX = Regex("[aeiouv]")

    // endings meaning "in" or "of", to be tried in order along with their replacements
    private val PLACE_SUFFIXES = mapOf(
        "as" to listOf("ত" to "", "ৰ" to ""),
        "bn" to listOf("তে" to "", "ের" to "", "ে" to "", "র" to ""),
        "gu" to listOf("માં" to "", "નું" to ""),
        "kn" to listOf("ಿನಲ್ಲಿ" to "ು", "ನಲ್ಲಿ" to "", "ದಲ್ಲಿ" to ""),
        "ml" to listOf("യിൽ" to "", "ിൽ" to "്"),
        "mr" to listOf("मध्ये" to "", "्यात" to "े", "ात" to "", "त" to ""),
        "ne" to listOf("मा" to "", "को" to ""),
        "or" to listOf("ରେ" to "", "ର" to ""),
        "ta" to listOf("யில்" to "", "ில்" to "்"),
        "te" to listOf("లో" to ""),
    )

    private fun script(c: Char): Int? = when {
        !c.isLetter() -> null
        c in '\u0900'..'\u0D7F' -> (c.code - 0x900) / 0x80
        c in '\u0600'..'\u077F' || c in '\uFB50'..'\uFEFC' -> ARABIC
        c < '\u0250' -> LATIN
        else -> OTHER
    }

    private fun scripts(text: String): Set<Int> = text.mapNotNull(::script).toSet()

    /**
     * Converts Indian scripts to Latin letters, in the way people usually write names. All other
     * characters are left as they are.
     */
    fun toLatin(text: String): String {
        // vowel signs made of multiple parts need to be combined
        val input = Normalizer.normalize(text, Normalizer.Form.NFC)
            .replace("\u200C", "").replace("\u200D", "")
        val result = StringBuilder()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            ++i
            val offset = if (c in '\u0900'..'\u0D7F') c.code and 0x7F else -1
            val consonant = SPECIAL_CONSONANTS[c] ?: CONSONANTS[offset]
            when {
                ARABIC_LETTERS[c] != null -> result.append(ARABIC_LETTERS[c])
                SPECIAL_LETTERS[c] != null -> result.append(SPECIAL_LETTERS[c])
                offset == -1 -> result.append(c)
                consonant != null -> {
                    result.append(consonant)
                    if (i < input.length && isNukta(input[i])) ++i
                    val next = input.getOrNull(i)
                    val nextOffset =
                        if (next != null && next in '\u0900'..'\u0D7F') next.code and 0x7F else -1
                    // the implicit "a" is not pronounced at the end of words in northern languages
                    val isSilent = nextOffset == -1 && next?.isLetterOrDigit() != true &&
                            script(c)!! in DEVANAGARI..GUJARATI + 1
                    if (nextOffset == VIRAMA) {
                        ++i
                    } else if (nextOffset !in VOWEL_SIGNS && !isSilent) {
                        result.append('a')
                    }
                }
                c.code == GURMUKHI_ADDAK -> {}
                VOWELS[offset] != null -> result.append(VOWELS[offset])
                VOWEL_SIGNS[offset] != null -> result.append(VOWEL_SIGNS[offset])
                offset == 0x01 || offset == 0x02 -> result.append('n')
                offset in 0x66..0x6F -> result.append(offset - 0x66)
                // anything else is either rare or silent
            }
        }
        return result.toString()
    }

    private fun isNukta(c: Char) = c in '\u0900'..'\u0D7F' && (c.code and 0x7F) == 0x3C

    /**
     * If [a] and [b] are written in different scripts, and at least one is used in India, returns
     * strings that are similar if [a] and [b] sound similar. Otherwise returns `null`.
     */
    fun phoneticKeysIfDifferentScripts(a: String, b: String): Pair<String, String>? {
        val scriptsA = scripts(a)
        val scriptsB = scripts(b)
        val all = scriptsA + scriptsB
        if (scriptsA.isEmpty() || scriptsB.isEmpty() || (scriptsA intersect scriptsB).isNotEmpty()
            || all.none { it >= 0 || it == ARABIC }
        ) {
            return null
        }
        return Pair(phoneticKey(a, all), phoneticKey(b, all))
    }

    private fun phoneticKey(text: String, scripts: Set<Int>): String =
        toLatin(text).lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{M}\\d]+"))
            .joinToString("") { word ->
                var key = word
                for ((from, to) in PHONETIC_REPLACEMENTS) {
                    key = key.replace(from, to)
                }
                if (TAMIL in scripts) {
                    // Tamil does not distinguish between these
                    key = key.replace('g', 'k').replace('b', 'p').replace('d', 't')
                        .replace('c', 's')
                }
                if (ARABIC in scripts) {
                    // most vowels are not written in Urdu
                    key = key.replace(VOWELS_REGEX, "").replace("h", "")
                }
                key.replace(REPEATED, "$1").removeSuffix("a")
            }

    /**
     * Names of places have endings attached to them in many languages, e.g. नाशिकमध्ये. This returns
     * all of the names that [place] could refer to, starting from the most probable, also including
     * versions written with Latin letters.
     */
    fun placeNameCandidates(place: String, language: String): List<String> {
        if (scripts(place).none { it >= 0 || it == ARABIC }) return listOf(place)
        val withoutSuffix = PLACE_SUFFIXES[language]
            ?.firstOrNull { (suffix, _) -> place.endsWith(suffix) && place.length > suffix.length + 1 }
            ?.let { (suffix, replacement) ->
                place.removeSuffix(suffix).trimEnd('\u200C', '\u200D', ' ') + replacement
            }
        return listOfNotNull(
            place, withoutSuffix, withoutSuffix?.let(::toLatin), toLatin(place)
        ).distinct()
    }
}
