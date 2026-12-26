package org.stypox.dicio.skills.current_date

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.TextSkillOutput
import org.stypox.dicio.sentences.Sentences.CurrentDate
import org.stypox.dicio.util.getString

class CurrentDateSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<CurrentDate>)
    : StandardRecognizerSkill<CurrentDate>(correspondingSkillInfo, data) {

    override suspend fun generateOutput(ctx: SkillContext, inputData: CurrentDate): SkillOutput {
        val date = LocalDate.now().format(
            DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(ctx.locale)
        )
        return TextSkillOutput(ctx.getString(R.string.skill_current_date_today, date))
    }
}
