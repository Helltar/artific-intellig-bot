package com.helltar.aibot.command.base

import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.database.dao.configurationsDao

abstract class AiCommand(ctx: BotCommandContext) : BotCommand(ctx) {

    protected suspend fun chatModel() =
        configurationsDao.chatModel()

    protected suspend fun imagesModel() =
        configurationsDao.imageGenModel()

    protected suspend fun reasoningEffort() =
        configurationsDao.reasoningEffort()
}
