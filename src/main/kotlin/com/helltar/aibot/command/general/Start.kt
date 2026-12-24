package com.helltar.aibot.command.general

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.messages.BotMessages

class Start(context: BotCommandContext) : BotCommand(context) {

    override suspend fun run() {
        reply(BotMessages.General.start())
    }

    override fun commandName() =
        CommandNames.General.CMD_START
}
