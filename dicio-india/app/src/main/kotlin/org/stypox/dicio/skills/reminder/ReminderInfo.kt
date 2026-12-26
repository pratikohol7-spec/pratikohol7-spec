package org.stypox.dicio.skills.reminder

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.Permission
import org.dicio.skill.skill.Skill
import org.dicio.skill.skill.SkillInfo
import org.stypox.dicio.R
import org.stypox.dicio.sentences.Sentences
import org.stypox.dicio.util.PERMISSION_POST_NOTIFICATIONS
import android.os.Build

object ReminderInfo : SkillInfo("reminder") {
    override fun name(context: Context) =
        context.getString(R.string.skill_name_reminder)

    override fun sentenceExample(context: Context) =
        context.getString(R.string.skill_sentence_example_reminder)

    @Composable
    override fun icon() =
        rememberVectorPainter(Icons.Default.NotificationsActive)

    override val neededPermissions: List<Permission> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            listOf(PERMISSION_POST_NOTIFICATIONS)
        else
            listOf()

    override fun build(ctx: SkillContext): Skill<*>? {
        val data = Sentences.Reminder[ctx.sentencesLanguage] ?: return null
        if (ctx.parserFormatter == null) return null
        return ReminderSkill(ReminderInfo, data)
    }
}
