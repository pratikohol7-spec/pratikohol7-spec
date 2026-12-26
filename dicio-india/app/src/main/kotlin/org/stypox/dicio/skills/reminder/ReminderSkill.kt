package org.stypox.dicio.skills.reminder

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.InteractionPlan
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.TextSkillOutput
import org.stypox.dicio.sentences.Sentences.Reminder
import org.stypox.dicio.skills.alarm.AskTimeSkill
import org.stypox.dicio.skills.alarm.ensureFuture
import org.stypox.dicio.util.getString

class ReminderSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<Reminder>)
    : StandardRecognizerSkill<Reminder>(correspondingSkillInfo, data) {

    override suspend fun generateOutput(ctx: SkillContext, inputData: Reminder): SkillOutput {
        return when (inputData) {
            is Reminder.Create -> {
                val what = inputData.what?.trim()?.takeIf { it.isNotEmpty() }
                    ?: ctx.getString(R.string.skill_name_reminder)
                val now = LocalDateTime.now()
                val time = inputData.duration?.applyAsOffsetToDateTime(now)
                    ?: inputData.time?.let { ensureFuture(it, now) }
                if (time == null) {
                    TextSkillOutput(
                        ctx.getString(R.string.skill_reminder_ask_time),
                        InteractionPlan.StartSubInteraction(
                            reopenMicrophone = true,
                            nextSkills = listOf(
                                AskTimeSkill(ReminderInfo) { createReminder(ctx, what, it) }
                            ),
                        )
                    )
                } else {
                    createReminder(ctx, what, time)
                }
            }
            is Reminder.Query -> {
                val reminders = ReminderManager.getAll(ctx.android)
                TextSkillOutput(
                    if (reminders.isEmpty()) {
                        ctx.getString(R.string.skill_reminder_none)
                    } else {
                        reminders.joinToString("\n") { "${it.what}: ${format(ctx, it.dateTime)}" }
                    }
                )
            }
        }
    }

    private fun createReminder(ctx: SkillContext, what: String, time: LocalDateTime): SkillOutput {
        ReminderManager.add(
            ctx.android, what, time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        )
        return TextSkillOutput(ctx.getString(R.string.skill_reminder_set, what, format(ctx, time)))
    }

    private fun format(ctx: SkillContext, time: LocalDateTime): String {
        val isToday = time.toLocalDate() == LocalDateTime.now().toLocalDate()
        val formatter = if (isToday) {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        } else {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        }
        return time.format(formatter.withLocale(ctx.locale))
    }
}
