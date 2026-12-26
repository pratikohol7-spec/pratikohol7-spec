package org.stypox.dicio.numbers

import org.dicio.numbers.ParserFormatter
import org.dicio.numbers.formatter.Formatter
import org.dicio.numbers.parser.Parser
import org.dicio.numbers.parser.lexer.TokenStream
import org.dicio.numbers.unit.Duration
import org.dicio.numbers.unit.MixedFraction
import org.dicio.numbers.unit.Number
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * dicio-numbers does not support any Indian language besides English. This provides what skills need
 * (numbers, durations, clock times) using the word lists in `resources/config/indic-LANGUAGE`.
 */
object IndicParserFormatter {
    val LANGUAGES = setOf(
        "as", "bn", "gu", "hi", "kn", "ml", "mr", "ne", "or", "pa", "ta", "te", "ur"
    )

    fun forLocale(locale: Locale): ParserFormatter? {
        if (locale.language !in LANGUAGES) return null
        val configFolder = "config/indic-${locale.language}"
        return ParserFormatter(IndicFormatter(configFolder, locale), IndicParser(configFolder))
    }
}

/**
 * Numbers are formatted as digits even for speech, since text to speech engines already know how to
 * read digits aloud in the language they are speaking.
 */
private class IndicFormatter(
    configFolder: String,
    private val locale: Locale
) : Formatter(configFolder) {

    override fun niceNumber(mixedFraction: MixedFraction, speech: Boolean): String {
        if (!speech) return niceNumberNotSpeech(mixedFraction)
        val value = mixedFraction.whole +
                mixedFraction.numerator.toDouble() / mixedFraction.denominator
        return digits(if (mixedFraction.negative) -value else value, 2)
    }

    override fun pronounceNumber(
        number: Double,
        places: Int,
        shortScale: Boolean,
        scientific: Boolean,
        ordinal: Boolean
    ): String = digits(number, places)

    override fun niceTime(
        time: LocalTime,
        speech: Boolean,
        use24Hour: Boolean,
        showAmPm: Boolean
    ): String = time.format(
        if (use24Hour) DateTimeFormatter.ofPattern("HH:mm", locale)
        else DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    )

    private fun digits(number: Double, places: Int): String {
        if (number.isNaN() || number.isInfinite()) return number.toString()
        val rounded = BigDecimal.valueOf(number).setScale(places, RoundingMode.HALF_UP)
        return if (rounded.signum() == 0) "0" else rounded.stripTrailingZeros().toPlainString()
    }
}

private class IndicParser(configFolder: String) : Parser(configFolder) {
    override fun extractNumber(
        tokenStream: TokenStream,
        shortScale: Boolean,
        preferOrdinal: Boolean,
        integerOnly: Boolean
    ): () -> Number? = { IndicExtractor(tokenStream).number(integerOnly) }

    override fun extractDuration(tokenStream: TokenStream, shortScale: Boolean): () -> Duration? =
        { IndicExtractor(tokenStream).duration() }

    override fun extractDateTime(
        tokenStream: TokenStream,
        shortScale: Boolean,
        preferMonthBeforeDay: Boolean,
        now: LocalDateTime
    ): () -> LocalDateTime? = { IndicExtractor(tokenStream).dateTime(now) }
}
