package org.stypox.dicio.io.graphical

import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.InteractionPlan

/**
 * An output that shows and says [text], and then optionally continues the interaction with [plan].
 */
class TextSkillOutput(
    private val text: String,
    private val plan: InteractionPlan = InteractionPlan.FinishInteraction,
) : HeadlineSpeechSkillOutput {
    override fun getSpeechOutput(ctx: SkillContext): String = text
    override fun getInteractionPlan(ctx: SkillContext): InteractionPlan = plan
}
