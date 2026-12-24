package com.helltar.aibot.command.general

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames

class MyId(context: BotCommandContext) : BotCommand(context) {

    override suspend fun run() {
        reply("<code>$authorId</code>")
    }

    override fun commandName() =
        CommandNames.General.CMD_MYID
}
