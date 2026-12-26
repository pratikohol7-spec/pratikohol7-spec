package org.stypox.dicio.skills.volume

import android.media.AudioManager
import androidx.core.content.getSystemService
import kotlin.math.roundToInt
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.TextSkillOutput
import org.stypox.dicio.sentences.Sentences.Volume
import org.stypox.dicio.util.getString

class VolumeSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<Volume>)
    : StandardRecognizerSkill<Volume>(correspondingSkillInfo, data) {

    override suspend fun generateOutput(ctx: SkillContext, inputData: Volume): SkillOutput {
        val audioManager = ctx.android.getSystemService<AudioManager>()
            ?: return TextSkillOutput(ctx.getString(R.string.skill_volume_error))
        val max = audioManager.getStreamMaxVolume(STREAM)
        val current = audioManager.getStreamVolume(STREAM)
        val step = (max * STEP).roundToInt().coerceAtLeast(1)

        val target = when (inputData) {
            is Volume.Up -> current + step
            is Volume.Down -> current - step
            is Volume.Mute -> 0
            is Volume.Max -> max
            is Volume.Set -> {
                val level = inputData.level
                    ?: return TextSkillOutput(ctx.getString(R.string.skill_volume_error))
                val percentage =
                    if (level.isDecimal) level.decimalValue() else level.integerValue().toDouble()
                (percentage.coerceIn(0.0, 100.0) / 100 * max).roundToInt()
            }
        }.coerceIn(0, max)

        try {
            audioManager.setStreamVolume(STREAM, target, AudioManager.FLAG_SHOW_UI)
        } catch (_: SecurityException) {
            // changing the volume may not be allowed while "Do not disturb" is on
            return TextSkillOutput(ctx.getString(R.string.skill_volume_error))
        }
        return TextSkillOutput(
            ctx.getString(R.string.skill_volume_level, (target * 100f / max).roundToInt())
        )
    }

    companion object {
        private const val STREAM = AudioManager.STREAM_MUSIC
        private const val STEP = 0.15f
    }
}
