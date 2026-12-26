package org.stypox.dicio.skills.alarm

import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.AlwaysBestScore
import org.dicio.skill.skill.AlwaysWorstScore
import org.dicio.skill.skill.Score
import org.dicio.skill.skill.Skill
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.skill.Specificity
import java.time.LocalDateTime

/**
 * Follow-up skill that only matches sentences containing a time (e.g. "at seven") or a duration
 * (e.g. "in ten minutes").
 */
class AskTimeSkill(
    correspondingSkillInfo: SkillInfo,
    private val onGotTime: suspend (LocalDateTime) -> SkillOutput,
) : Skill<LocalDateTime?>(correspondingSkillInfo, Specificity.HIGH) {

    override fun score(ctx: SkillContext, input: String): Pair<Score, LocalDateTime?> {
        val time = extractFutureTime(ctx, input)
        return Pair(if (time == null) AlwaysWorstScore else AlwaysBestScore, time)
    }

    override suspend fun generateOutput(ctx: SkillContext, inputData: LocalDateTime?): SkillOutput {
        // null is impossible here, since AlwaysWorstScore was used above
        return onGotTime(inputData!!)
    }
}

fun extractFutureTime(ctx: SkillContext, input: String): LocalDateTime? {
    val parserFormatter = ctx.parserFormatter ?: return null
    // durations first, otherwise the "10" in "in 10 minutes" could be considered a time
    val now = LocalDateTime.now()
    return parserFormatter.extractDuration(input).parseFirst()?.applyAsOffsetToDateTime(now)
        ?: parserFormatter.extractDateTime(input).now(now).parseFirst()?.let { ensureFuture(it, now) }
}

/**
 * If only a time was said (e.g. "at 7") and it has already passed today, it refers to tomorrow.
 */
fun ensureFuture(time: LocalDateTime, now: LocalDateTime): LocalDateTime {
    return if (time.isAfter(now)) time else now.toLocalDate().plusDays(1).atTime(time.toLocalTime())
}
