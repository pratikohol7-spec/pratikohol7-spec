package org.stypox.dicio.skills.message

import android.content.Context
import android.os.Build
import android.telephony.SmsManager
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.InteractionPlan
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.R
import org.stypox.dicio.io.graphical.TextSkillOutput
import org.stypox.dicio.sentences.Sentences
import org.stypox.dicio.sentences.Sentences.Message
import org.stypox.dicio.skills.telephone.Contact
import org.stypox.dicio.util.RecognizeEverythingSkill
import org.stypox.dicio.util.RecognizeYesNoSkill
import org.stypox.dicio.util.StringUtils
import org.stypox.dicio.util.getString

class MessageSkill(
    correspondingSkillInfo: SkillInfo,
    data: StandardRecognizerData<Message>,
    private val yesNoData: StandardRecognizerData<Sentences.UtilYesNo>,
) : StandardRecognizerSkill<Message>(correspondingSkillInfo, data) {

    override suspend fun generateOutput(ctx: SkillContext, inputData: Message): SkillOutput {
        val (who, body) = when (inputData) {
            is Message.Send -> Pair(inputData.who?.trim() ?: "", inputData.body?.trim())
        }
        val resolver = ctx.android.contentResolver
        val (name, number) = Contact.getFilteredSortedContacts(resolver, who)
            .asSequence()
            .filter { StringUtils.isGoodContactMatch(it.name, who) }
            .take(MAX_CONTACTS_TO_CHECK)
            .firstNotNullOfOrNull { contact ->
                contact.getNumbers(resolver).firstOrNull()?.let { Pair(contact.name, it) }
            }
            ?: return TextSkillOutput(ctx.getString(R.string.skill_telephone_unknown_contact))

        return if (body.isNullOrEmpty()) {
            askBody(ctx, name, number)
        } else {
            confirm(ctx, name, number, body, isFirstQuestion = true)
        }
    }

    private fun askBody(ctx: SkillContext, name: String, number: String): SkillOutput {
        val bodySkill = object : RecognizeEverythingSkill(MessageInfo) {
            override suspend fun generateOutput(ctx: SkillContext, inputData: String) =
                confirm(ctx, name, number, inputData, isFirstQuestion = false)
        }
        return TextSkillOutput(
            ctx.getString(R.string.skill_message_ask_body, name),
            InteractionPlan.StartSubInteraction(
                reopenMicrophone = true,
                nextSkills = listOf(bodySkill),
            )
        )
    }

    /**
     * Messages can't be unsent and may cost money, so never send them without confirmation.
     */
    private fun confirm(
        ctx: SkillContext,
        name: String,
        number: String,
        body: String,
        isFirstQuestion: Boolean,
    ): SkillOutput {
        val confirmSkill = object : RecognizeYesNoSkill(MessageInfo, yesNoData) {
            override suspend fun generateOutput(ctx: SkillContext, inputData: Boolean): SkillOutput {
                if (!inputData) {
                    return TextSkillOutput(ctx.getString(R.string.skill_message_not_sent))
                }
                sendSms(ctx.android, number, body)
                return TextSkillOutput(ctx.getString(R.string.skill_message_sent, name))
            }
        }
        return TextSkillOutput(
            ctx.getString(R.string.skill_message_confirm, name, body),
            if (isFirstQuestion) {
                InteractionPlan.StartSubInteraction(true, listOf(confirmSkill))
            } else {
                InteractionPlan.ReplaceSubInteraction(true, listOf(confirmSkill))
            }
        )
    }

    companion object {
        private const val MAX_CONTACTS_TO_CHECK = 5

        private fun sendSms(context: Context, number: String, body: String) {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            smsManager.sendMultipartTextMessage(
                number, null, smsManager.divideMessage(body), null, null
            )
        }
    }
}
