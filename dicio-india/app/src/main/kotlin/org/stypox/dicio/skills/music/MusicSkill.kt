package org.stypox.dicio.skills.music

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.MediaStore
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.TextSkillOutput
import org.stypox.dicio.sentences.Sentences.Music
import org.stypox.dicio.util.getString

class MusicSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<Music>)
    : StandardRecognizerSkill<Music>(correspondingSkillInfo, data) {

    override suspend fun generateOutput(ctx: SkillContext, inputData: Music): SkillOutput {
        val query = when (inputData) {
            is Music.Play -> inputData.what?.trim() ?: ""
        }
        // supported by Spotify, YouTube Music, VLC, ...
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            .putExtra(SearchManager.QUERY, query)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {
            ctx.android.startActivity(intent)
            TextSkillOutput(ctx.getString(R.string.skill_music_playing, query))
        } catch (_: ActivityNotFoundException) {
            TextSkillOutput(ctx.getString(R.string.skill_music_no_app))
        }
    }
}
