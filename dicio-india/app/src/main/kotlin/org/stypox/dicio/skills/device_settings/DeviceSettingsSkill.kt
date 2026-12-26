package org.stypox.dicio.skills.device_settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.TextSkillOutput
import org.stypox.dicio.sentences.Sentences.DeviceSettings
import org.stypox.dicio.util.getString

class DeviceSettingsSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<DeviceSettings>)
    : StandardRecognizerSkill<DeviceSettings>(correspondingSkillInfo, data) {

    // Android does not allow apps to toggle these, so the best option is to open the right screen
    override suspend fun generateOutput(ctx: SkillContext, inputData: DeviceSettings): SkillOutput {
        val hasPanels = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val action = when (inputData) {
            is DeviceSettings.Wifi ->
                if (hasPanels) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            is DeviceSettings.Internet ->
                if (hasPanels) Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                else Settings.ACTION_WIRELESS_SETTINGS
            is DeviceSettings.Bluetooth -> Settings.ACTION_BLUETOOTH_SETTINGS
        }

        return try {
            ctx.android.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            TextSkillOutput(ctx.getString(R.string.skill_device_settings_opening))
        } catch (_: ActivityNotFoundException) {
            TextSkillOutput(ctx.getString(R.string.no_app_to_open_intent))
        }
    }
}
