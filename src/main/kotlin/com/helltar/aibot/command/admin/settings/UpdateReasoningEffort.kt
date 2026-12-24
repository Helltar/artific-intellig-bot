package com.helltar.aibot.command.admin.settings

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.configurationsDao
import com.helltar.aibot.messages.BotMessages
import com.helltar.aibot.openai.ApiConfig.ReasoningEffort

class UpdateReasoningEffort(context: BotCommandContext) : BotCommand(context) {

    override suspend fun run() {
        val effort = arguments.firstOrNull()?.lowercase()

        val text =
            when {
                effort == null -> BotMessages.Usage.updateReasoningEffort(configurationsDao.reasoningEffort())
                effort != ReasoningEffort.MODEL_DEFAULT && effort !in ReasoningEffort.VALUES -> BotMessages.Models.BAD_REASONING_EFFORT
                else -> {
                    configurationsDao.updateReasoningEffort(effort)
                    BotMessages.Models.reasoningEffortSuccessUpdate(effort)
                }
            }

        reply(text)
    }

    override fun commandName() =
        CommandNames.Creator.CMD_UPDATE_REASONING_EFFORT
}
