package org.stypox.dicio.skills.alarm

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.AlarmClock
import java.time.LocalDateTime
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
import org.stypox.dicio.sentences.Sentences.Alarm
import org.stypox.dicio.util.getString

class AlarmSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<Alarm>)
    : StandardRecognizerSkill<Alarm>(correspondingSkillInfo, data) {

    override suspend fun generateOutput(ctx: SkillContext, inputData: Alarm): SkillOutput {
        return when (inputData) {
            is Alarm.Set -> {
                val now = LocalDateTime.now()
                val time = inputData.time?.let { ensureFuture(it, now) }
                    ?: inputData.duration?.applyAsOffsetToDateTime(now)
                if (time == null) {
                    TextSkillOutput(
                        ctx.getString(R.string.skill_alarm_ask_time),
                        InteractionPlan.StartSubInteraction(
                            reopenMicrophone = true,
                            nextSkills = listOf(AskTimeSkill(AlarmInfo) { setAlarm(ctx, it) }),
                        )
                    )
                } else {
                    setAlarm(ctx, time)
                }
            }
            is Alarm.Show -> startClockApp(
                ctx,
                Intent(AlarmClock.ACTION_SHOW_ALARMS),
                ctx.getString(R.string.skill_alarm_showing)
            )
        }
    }

    private fun setAlarm(ctx: SkillContext, time: LocalDateTime): SkillOutput {
        // the clock app only accepts a time of day, and uses the next occurrence of it
        if (time.isAfter(LocalDateTime.now().plusDays(1))) {
            return TextSkillOutput(ctx.getString(R.string.skill_alarm_too_far))
        }

        val formattedTime = time.format(
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(ctx.locale)
        )
        return startClockApp(
            ctx,
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, time.hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, time.minute)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
            ctx.getString(R.string.skill_alarm_set, formattedTime)
        )
    }

    private fun startClockApp(ctx: SkillContext, intent: Intent, message: String): SkillOutput {
        return try {
            ctx.android.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            TextSkillOutput(message)
        } catch (_: ActivityNotFoundException) {
            TextSkillOutput(ctx.getString(R.string.skill_alarm_no_app))
        }
    }
}
