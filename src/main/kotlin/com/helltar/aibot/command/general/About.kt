package com.helltar.aibot.command.general

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.messages.BotMessages

class About(context: BotCommandContext) : BotCommand(context) {

    override suspend fun run() {
        reply(BotMessages.General.about(), webPagePreview = true)
    }

    override fun commandName() =
        CommandNames.General.CMD_ABOUT
}
