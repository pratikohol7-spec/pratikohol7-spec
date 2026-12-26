package org.stypox.dicio.indic

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.dicio.numbers.ParserFormatter
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.Skill
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.dicio.skill.standard.util.MatchHelper
import org.stypox.dicio.MockSkillContext
import org.stypox.dicio.MockSkillInfo
import org.stypox.dicio.eval.SkillRanker
import org.stypox.dicio.mocked
import org.stypox.dicio.numbers.IndicParserFormatter
import org.stypox.dicio.sentences.Sentences
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

private class TestSkillContext(
    override val sentencesLanguage: String,
    override val parserFormatter: ParserFormatter,
    input: String,
) : SkillContext by MockSkillContext {
    override val locale = Locale(sentencesLanguage)
    override val standardMatchHelper = MatchHelper(parserFormatter, input)
}

private class TestSkill<T>(data: StandardRecognizerData<T>) :
    StandardRecognizerSkill<T>(MockSkillInfo, data) {
    override suspend fun generateOutput(ctx: SkillContext, inputData: T): SkillOutput = mocked()
}

private fun allSentences(language: String): List<StandardRecognizerData<*>> = listOf(
    Sentences.Alarm[language]!!,
    Sentences.Battery[language]!!,
    Sentences.Calculator[language]!!,
    Sentences.CurrentDate[language]!!,
    Sentences.CurrentTime[language]!!,
    Sentences.DeviceSettings[language]!!,
    Sentences.Flashlight[language]!!,
    Sentences.Listening[language]!!,
    Sentences.LocatePhone[language]!!,
    Sentences.Media[language]!!,
    Sentences.Message[language]!!,
    Sentences.Music[language]!!,
    Sentences.Navigation[language]!!,
    Sentences.Notify[language]!!,
    Sentences.Open[language]!!,
    Sentences.Random[language]!!,
    Sentences.Reminder[language]!!,
    Sentences.Search[language]!!,
    Sentences.SmallTalk[language]!!,
    Sentences.Telephone[language]!!,
    Sentences.Timer[language]!!,
    Sentences.Translation[language]!!,
    Sentences.Volume[language]!!,
    Sentences.Weather[language]!!,
)

/**
 * Makes sure that sentences in Indian languages are understood by the correct skill, by passing them
 * through the same ranker that the app uses.
 */
class IndicSentencesTest : StringSpec({
    val resources = File("src/test/resources/indic")

    for (language in IndicParserFormatter.LANGUAGES.filter { it in Sentences.languages }) {
        val parserFormatter = IndicParserFormatter.forLocale(Locale(language))!!
        val skills: List<Skill<*>> = allSentences(language).map { TestSkill(it) }

        fun recognize(input: String): String {
            val ctx = TestSkillContext(language, parserFormatter, input)
            // e.g. "Set(time=null, duration=PT5M)" with "Timer." in front
            return SkillRanker(skills, skills[0]).getBest(ctx, input)?.inputData
                ?.let { it::class.java.name.substringAfter('$').replace('$', '.') +
                        it.toString().substringAfter('(', "").let { a -> "($a" }
                        // captures include the surrounding spaces
                        .replace("= ", "=").replace(" ,", ",").replace(" )", ")") }
                ?: "nothing"
        }

        // explains failures by listing the skills that matched the most
        fun scores(input: String): String {
            val ctx = TestSkillContext(language, parserFormatter, input)
            return skills.map { it.score(ctx, input) }
                .sortedByDescending { it.first.scoreIn01Range() }.take(3)
                .joinToString(prefix = " [", postfix = "]") {
                    it.second!!::class.java.name.substringAfter('$') + it.first.scoreIn01Range()
                }
        }

        "$language: example sentences shown in the app" {
            val strings = listOf("strings.xml", "strings_indic.xml")
                .map { File("src/main/res/values-$language/$it") }
                .filter(File::exists)
                .flatMap { file ->
                    val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                        .parse(file).getElementsByTagName("string")
                    (0 until nodes.length).map { nodes.item(it) }
                }
                .associate { it.attributes.getNamedItem("name").nodeValue to it.textContent }

            EXAMPLES.mapNotNull { (skill, expected) ->
                val input = strings["skill_sentence_example_$skill"] ?: return@mapNotNull null
                val actual = recognize(input)
                if (actual.startsWith(expected)) null else "$input -> $actual, not $expected" + scores(input)
            }.joinToString("\n") shouldBe ""
        }

        "$language: sentences in $language.txt" {
            File(resources, "$language.txt").readLines()
                .filter { it.isNotBlank() }
                .mapNotNull { line ->
                    val (input, expected) = line.split(" => ")
                    val actual = recognize(input)
                    val parts = expected.split(" ; ")
                    val isCorrect = actual.startsWith(parts[0] + "(") &&
                            parts.drop(1).all { actual.contains(it) }
                    if (isCorrect) null else "$input -> $actual, not $expected" + scores(input)
                }
                .joinToString("\n") shouldBe ""
        }
    }
}) {
    companion object {
        private val EXAMPLES = mapOf(
            "telephone" to "Telephone.Dial",
            "timer" to "Timer.Set",
            "current_time" to "CurrentTime.Query",
            "weather" to "Weather.Current",
            "open" to "Open.Query",
            "search" to "Search.Query",
            "calculator" to "Calculator.Calculate",
            "flashlight" to "Flashlight.TurnOn",
            "alarm" to "Alarm.Set",
            "reminder" to "Reminder.Create",
            "message" to "Message.Send",
            "music" to "Music.Play",
            "battery" to "Battery.Query",
        )
    }
}
