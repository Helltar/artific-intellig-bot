package com.helltar.aibot.command.admin.settings

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.configurationsDao
import com.helltar.aibot.messages.BotMessages

class UpdateImageGenModel(context: BotCommandContext) : BotCommand(context) {

    override suspend fun run() {
        val model = arguments.firstOrNull()

        val text =
            when {
                model == null -> BotMessages.Usage.updateImageGenModel(configurationsDao.imageGenModel())
                !model.isModelName() -> BotMessages.Models.BAD_MODEL_NAME
                else -> {
                    configurationsDao.updateImageGenModel(model)
                    BotMessages.Models.imagesSuccessUpdate(model)
                }
            }

        reply(text)
    }

    override fun commandName() =
        CommandNames.Creator.CMD_UPDATE_IMAGE_GEN_MODEL
}
