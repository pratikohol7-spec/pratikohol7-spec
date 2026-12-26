package org.stypox.dicio.sentencesCompilerPlugin.util

import java.text.Normalizer

// dicio-sentences-compiler only accepts letters inside words, and fails with "invalid character" on
// combining marks. Indic scripts write most vowels as combining marks, so before handing sentences to
// the compiler each mark is replaced with a placeholder letter, and it is restored afterwards.
// The placeholders are Yi syllables: they are letters, are caseless, don't decompose under NFKD, and
// are not used by any language Dicio supports.
private const val PLACEHOLDER_START = 0xA000
private const val PLACEHOLDER_END = 0xA48C

private val markRanges = listOf(
    0x0610..0x061A, // Arabic
    0x064B..0x065F,
    0x0670..0x0670,
    0x0900..0x0903, // Devanagari, Bengali, Gurmukhi, Gujarati, Oriya, Tamil, Telugu, Kannada,
    0x093A..0x0DFF, // Malayalam
)

private val markToPlaceholder: Map<Char, Char> = markRanges
    .flatten()
    .map { it.toChar() }
    .filter {
        it.category == CharCategory.NON_SPACING_MARK ||
                it.category == CharCategory.COMBINING_SPACING_MARK
    }
    .mapIndexed { index, mark ->
        check(PLACEHOLDER_START + index <= PLACEHOLDER_END) { "Too many combining marks" }
        mark to (PLACEHOLDER_START + index).toChar()
    }
    .toMap()

private val placeholderToMark = markToPlaceholder.entries.associate { (k, v) -> v to k }

fun encodeMarks(sentence: String): String {
    val withoutZeroWidth = sentence.replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
    if (withoutZeroWidth.none { it in markToPlaceholder }) {
        return withoutZeroWidth // leave sentences in other scripts untouched
    }
    // user input is matched in NFKD form, see nfkdNormalizeWord() in the skill module
    return Normalizer.normalize(withoutZeroWidth, Normalizer.Form.NFKD)
        .replace('\u0901', '\u0902') // Devanagari chandrabindu -> anusvara, e.g. पाँच -> पांच
        .replace("\u093C", "") // Devanagari nukta, often omitted, e.g. ढ़ -> ढ
        .map { markToPlaceholder[it] ?: it }
        .joinToString("")
}

fun decodeMarks(word: String): String {
    return word.map { placeholderToMark[it] ?: it }.joinToString("")
}
