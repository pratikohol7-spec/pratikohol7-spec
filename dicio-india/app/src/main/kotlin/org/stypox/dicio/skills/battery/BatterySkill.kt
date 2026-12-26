package org.stypox.dicio.skills.battery

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlin.math.roundToInt
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.TextSkillOutput
import org.stypox.dicio.sentences.Sentences.Battery
import org.stypox.dicio.util.getString

class BatterySkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<Battery>)
    : StandardRecognizerSkill<Battery>(correspondingSkillInfo, data) {

    override suspend fun generateOutput(ctx: SkillContext, inputData: Battery): SkillOutput {
        // ACTION_BATTERY_CHANGED is sticky, so no receiver is needed to get the current state
        val status = ctx.android
            .registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = status?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = status?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level < 0 || scale <= 0) {
            return TextSkillOutput(ctx.getString(R.string.skill_battery_unknown))
        }

        val percentage = (level * 100f / scale).roundToInt()
        val isCharging = status?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        return TextSkillOutput(
            ctx.getString(
                if (isCharging) R.string.skill_battery_charging else R.string.skill_battery_level,
                percentage
            )
        )
    }
}
