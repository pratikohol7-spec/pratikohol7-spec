package org.stypox.dicio.skills.random

import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.TextSkillOutput
import org.stypox.dicio.sentences.Sentences.Random
import org.stypox.dicio.util.getString

class RandomSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<Random>)
    : StandardRecognizerSkill<Random>(correspondingSkillInfo, data) {

    override suspend fun generateOutput(ctx: SkillContext, inputData: Random): SkillOutput {
        return TextSkillOutput(
            when (inputData) {
                is Random.Coin -> ctx.getString(
                    if (kotlin.random.Random.nextBoolean()) R.string.skill_random_heads
                    else R.string.skill_random_tails
                )
                is Random.Dice ->
                    ctx.getString(R.string.skill_random_dice, kotlin.random.Random.nextInt(1, 7))
            }
        )
    }
}
