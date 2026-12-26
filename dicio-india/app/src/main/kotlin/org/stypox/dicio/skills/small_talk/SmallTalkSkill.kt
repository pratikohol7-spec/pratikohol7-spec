package org.stypox.dicio.skills.small_talk

import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.TextSkillOutput
import org.stypox.dicio.sentences.Sentences.SmallTalk
import org.stypox.dicio.util.getString

class SmallTalkSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<SmallTalk>)
    : StandardRecognizerSkill<SmallTalk>(correspondingSkillInfo, data) {

    override suspend fun generateOutput(ctx: SkillContext, inputData: SmallTalk): SkillOutput {
        return TextSkillOutput(
            ctx.getString(
                when (inputData) {
                    is SmallTalk.Greeting -> R.string.skill_small_talk_greeting
                    is SmallTalk.HowAreYou -> R.string.skill_small_talk_how_are_you
                    is SmallTalk.WhoAreYou -> R.string.skill_small_talk_who_are_you
                    is SmallTalk.Thanks -> R.string.skill_small_talk_thanks
                }
            )
        )
    }
}
