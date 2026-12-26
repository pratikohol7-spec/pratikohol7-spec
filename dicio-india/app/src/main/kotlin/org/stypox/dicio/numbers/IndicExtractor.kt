package org.stypox.dicio.numbers

import org.dicio.numbers.parser.lexer.Token
import org.dicio.numbers.parser.lexer.TokenStream
import org.dicio.numbers.unit.Duration
import org.dicio.numbers.unit.Number
import org.dicio.numbers.util.DurationExtractorUtils
import java.time.LocalDateTime
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Extracts objects at the current position of [ts], and moves the position after them. If nothing is
 * found, returns `null` and leaves the position untouched. See `tokenizer.json` for the categories.
 */
internal class IndicExtractor(private val ts: TokenStream) {

    fun number(integerOnly: Boolean = false): Number? {
        val start = ts.position
        val value = numberValue()
        val isWhole = value != null && value == floor(value) && value < MAX_EXACT_INTEGER
        if (value == null || (integerOnly && !isWhole)) {
            ts.position = start
            return null
        }
        return if (isWhole) Number(value.toLong()) else Number(value)
    }

    fun duration(): Duration? = DurationExtractorUtils(ts) { number() }.duration()

    /**
     * Numbers are made of groups below 100 multiplied by hundred, thousand, lakh or crore.
     */
    private fun numberValue(): Double? {
        val start = ts.position
        var total = 0.0
        var lastScale = Double.MAX_VALUE
        var group: Double? = null
        var fraction = 0.0 // e.g. साढ़े adds 0.5 to the number that follows
        var foundAny = false

        while (!ts.finished()) {
            val token = ts[0]
            val value = token.number?.let {
                if (it.isDecimal) it.decimalValue() else it.integerValue().toDouble()
            } ?: break
            val current = group

            if (token.hasCategory("raw")) {
                if (current != null) break
                group = rawNumberValue()
                foundAny = true
                continue // the position was already moved
            } else if (token.hasCategory("fraction_add")) {
                if (current != null || fraction != 0.0) break
                fraction = value
            } else if (token.hasCategory("hundred")) {
                if (current != null && current >= 100) break
                group = (current ?: (1 + fraction)) * 100
                fraction = 0.0
            } else if (token.hasCategory("scale")) {
                if (value >= lastScale) break
                total += (current ?: (1 + fraction)) * value
                lastScale = value
                group = null
                fraction = 0.0
            } else if (current == null) {
                group = value + fraction
                fraction = 0.0
            } else if ((current >= 100 && current % 100 == 0.0 && value < 100)
                || (current % 100 >= 20 && current % 10 == 0.0 && value >= 1 && value < 10)
            ) {
                group = current + value
            } else {
                break
            }
            foundAny = true
            ts.movePositionForwardBy(1)
        }

        if (!foundAny) {
            ts.position = start
            return null
        }
        if (fraction != 0.0) {
            // a fraction not followed by any number, e.g. just सवा
            group = 1 + fraction
        }
        val whole = total + (group ?: 0.0)
        return whole + spokenDecimals()
    }

    /**
     * Handles digits with separators, e.g. 1,00,000 or 3.5
     */
    private fun rawNumberValue(): Double {
        val digits = StringBuilder(asciiDigits(ts[0]))
        while (isSeparated(",") && ts[2].value.length in 2..3) {
            digits.append(asciiDigits(ts[2]))
            ts.movePositionForwardBy(2)
        }
        if (isSeparated(".")) {
            digits.append('.').append(asciiDigits(ts[2]))
            ts.movePositionForwardBy(2)
        }
        ts.movePositionForwardBy(1)
        return digits.toString().toDouble()
    }

    /**
     * Whether the current token is followed by [separator] and by digits, without spaces between.
     */
    private fun isSeparated(separator: String): Boolean =
        ts[1].value == separator && ts[2].hasCategory("raw") &&
                ts[0].spacesFollowing.isEmpty() && ts[1].spacesFollowing.isEmpty()

    /**
     * E.g. the last part of तीन पॉइंट दो पांच
     */
    private fun spokenDecimals(): Double {
        if (!ts[0].hasCategory("point")) return 0.0
        val decimals = StringBuilder()
        var i = 1
        while (true) {
            val digit = ts[i].number?.takeIf { it.isInteger }?.integerValue() ?: break
            if (digit !in 0..9 && !ts[i].hasCategory("raw")) break
            decimals.append(digit)
            ++i
        }
        if (decimals.isEmpty()) return 0.0
        ts.movePositionForwardBy(i)
        return "0.$decimals".toDouble()
    }

    /**
     * Extracts a clock time, possibly along with today/tomorrow. The result is always after [now],
     * and if it's not specified whether it's morning or evening the earliest option is chosen.
     */
    fun dateTime(now: LocalDateTime): LocalDateTime? {
        val start = ts.position
        var end = start
        var daysFromNow: Long? = null
        var dayPart: String? = null
        var hour: Int? = null
        var minute = 0
        var hasMinute = false
        var hasClock = false

        while (!ts.finished()) {
            val token = ts[0]
            val part = DAY_PARTS.firstOrNull(token::hasCategory)
            val days = DAYS.entries.firstOrNull { token.hasCategory(it.key) }?.value

            if (days != null && daysFromNow == null) {
                daysFromNow = days
                ts.movePositionForwardBy(1)
            } else if (part != null && dayPart == null) {
                dayPart = part
                ts.movePositionForwardBy(1)
            } else if (token.hasCategory("clock") && hour != null && !hasClock) {
                hasClock = true
                ts.movePositionForwardBy(1)
            } else if (token.hasCategory("ignore") && ts.position != start) {
                ts.movePositionForwardBy(1)
                continue // don't include in the time unless something is found afterwards
            } else if (hour == null) {
                if (token.hasCategory("raw") && (isSeparated(":") || isSeparated("."))
                    && ts[2].value.length == 2
                ) {
                    hour = asciiDigits(token).toIntOrNull()
                    minute = asciiDigits(ts[2]).toInt()
                    hasMinute = true
                    ts.movePositionForwardBy(3)
                } else {
                    val value = numberValue() ?: break
                    hour = floor(value).toInt()
                    minute = ((value - hour) * 60).roundToInt()
                    hasMinute = minute != 0
                }
                if (hour == null || hour > 23 || minute > 59
                    // this is a duration and not a time, e.g. 10 minutes
                    || (ts[0].asDurationToken != null && !ts[0].hasCategory("clock"))
                ) {
                    ts.position = start
                    return null
                }
            } else if (!hasMinute) {
                val number = number(integerOnly = true)?.integerValue() ?: break
                val isFollowedByMinutes = ts[0].asDurationToken?.durationCategory == "1 MINUTES"
                // avoid interpreting an unrelated number as minutes
                if (number !in 0..59 || (!isFollowedByMinutes && (hasClock || number < 10))) break
                minute = number.toInt()
                hasMinute = true
                if (isFollowedByMinutes) ts.movePositionForwardBy(1)
            } else {
                break
            }
            end = ts.position
        }

        if (hour == null) {
            ts.position = start
            return null
        }
        ts.position = end
        return resolve(now, daysFromNow, dayPart, hour, minute)
    }

    private fun resolve(
        now: LocalDateTime,
        daysFromNow: Long?,
        dayPart: String?,
        hour: Int,
        minute: Int,
    ): LocalDateTime {
        val hour24 = when (dayPart) {
            "morning" -> if (hour == 12) 0 else hour
            "noon" -> if (hour in 1..5) hour + 12 else hour
            "evening" -> if (hour in 1..11) hour + 12 else hour
            "night" -> when (hour) {
                12 -> 0
                in 5..11 -> hour + 12
                else -> hour // in the small hours, e.g. रात 2 बजे
            }
            else -> hour
        }

        val base = now.toLocalDate().plusDays(daysFromNow ?: 0).atTime(hour24, minute)
        if (base.isAfter(now)) return base
        if (dayPart == null && hour24 in 1..12) {
            val twelveHoursLater = base.plusHours(12)
            if (twelveHoursLater.isAfter(now)) return twelveHoursLater
        }
        return base.plusDays(1)
    }

    /**
     * Converts e.g. Devanagari digits to ASCII.
     */
    private fun asciiDigits(token: Token): String =
        token.value.map { Character.digit(it, 10) }.joinToString("")

    companion object {
        private const val MAX_EXACT_INTEGER = 9e15
        private val DAYS = mapOf("today" to 0L, "tomorrow" to 1L, "day_after_tomorrow" to 2L)
        private val DAY_PARTS = listOf("morning", "noon", "evening", "night")
    }
}
