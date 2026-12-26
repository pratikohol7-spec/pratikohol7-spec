package org.stypox.dicio.numbers

import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.Duration
import java.time.LocalDateTime
import java.util.Locale

private val NOW: LocalDateTime = LocalDateTime.of(2025, 3, 10, 13, 20)

private fun parser(language: String) = IndicParserFormatter.forLocale(Locale(language))!!

private fun number(language: String, input: String): Double? =
    parser(language).extractNumber(input).parseFirst()
        ?.let { if (it.isDecimal) it.decimalValue() else it.integerValue().toDouble() }

private fun time(input: String, language: String = "hi"): LocalDateTime? =
    parser(language).extractDateTime(input).now(NOW).parseFirst()

class IndicParserFormatterTest : StringSpec({
    "numbers" {
        for ((input, expected) in listOf(
            "पांच" to 5.0, "पाँच" to 5.0, "पच्चीस" to 25.0, "एक सौ पांच" to 105.0,
            "दो हजार पच्चीस" to 2025.0, "दो हज़ार पच्चीस" to 2025.0,
            "तीन लाख बीस हजार चार सौ" to 320400.0, "डेढ़ लाख" to 150000.0,
            "साढ़े तीन" to 3.5, "साढ़े तीन सौ" to 350.0, "पौने दो" to 1.75, "सवा" to 1.25,
            "1,50,000" to 150000.0, "3.5" to 3.5, "५०" to 50.0, "तीन पॉइंट दो पांच" to 3.25,
            "दो करोड़" to 2e7, "सौ" to 100.0, "हजार" to 1000.0,
        )) {
            withClue(input) { number("hi", input) shouldBe expected }
        }
        number("hi", "रमेश") shouldBe null
        number("te", "ఇరవై ఐదు") shouldBe 25.0
        number("te", "రెండు వందల యాభై") shouldBe 250.0
        number("ta", "இருபத்து ஐந்து") shouldBe 25.0
        number("bn", "দুই লক্ষ") shouldBe 200000.0
        number("ur", "پچیس") shouldBe 25.0
        number("mr", "अडीच हजार") shouldBe 2500.0
    }

    "durations" {
        for ((input, expected) in listOf(
            "पांच मिनट" to Duration.ofMinutes(5),
            "एक घंटा तीस मिनट" to Duration.ofMinutes(90),
            "डेढ़ घंटे" to Duration.ofMinutes(90),
            "10 सेकंड" to Duration.ofSeconds(10),
        )) {
            withClue(input) {
                parser("hi").extractDuration(input).parseFirst()
                    ?.applyAsOffsetToDateTime(NOW) shouldBe NOW.plus(expected)
            }
        }
    }

    "times are always in the future" {
        for ((input, expected) in listOf(
            "सुबह 7 बजे" to NOW.withDayOfMonth(11).withHour(7).withMinute(0),
            "शाम 6 बजे" to NOW.withHour(18).withMinute(0),
            "शाम साढ़े छह बजे" to NOW.withHour(18).withMinute(30),
            "5 बजे" to NOW.withHour(17).withMinute(0),
            "रात 10 बजे" to NOW.withHour(22).withMinute(0),
            "दोपहर 1 बजे" to NOW.withDayOfMonth(11).withHour(13).withMinute(0),
            "कल सुबह 9 बजे" to NOW.withDayOfMonth(11).withHour(9).withMinute(0),
            "परसों शाम 5 बजे" to NOW.withDayOfMonth(12).withHour(17).withMinute(0),
            "7:45" to NOW.withHour(19).withMinute(45),
            "सात बजकर दस मिनट" to NOW.withHour(19).withMinute(10),
        )) {
            withClue(input) { time(input) shouldBe expected }
        }
        time("10 मिनट") shouldBe null
        time("கல் ஏழரை மணிக்கு", "ta") shouldBe NOW.withHour(19).withMinute(30)
    }

    "every language has working resources" {
        for (language in IndicParserFormatter.LANGUAGES) {
            withClue(language) {
                number(language, "12") shouldBe 12.0
                parser(language).niceNumber(5.5).speech(true).get() shouldBe "5.5"
            }
        }
    }
})
