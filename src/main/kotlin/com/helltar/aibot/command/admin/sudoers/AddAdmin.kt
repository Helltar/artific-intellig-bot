package com.helltar.aibot.command.admin.sudoers

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.sudoersDao
import com.helltar.aibot.messages.BotMessages

class AddAdmin(context: BotCommandContext) : BotCommand(context) {

    private val userId = arguments.firstOrNull()?.toLongOrNull()

    override fun inputProblem() =
        if (userId == null) BotMessages.Usage.addAdmin() else null

    override suspend fun run() {
        if (sudoersDao.add(userId!!, username = arguments.getOrNull(1)))
            reply(BotMessages.Admins.ADDED)
        else
            reply(BotMessages.Admins.EXISTS)
    }

    override fun commandName() =
        CommandNames.Creator.CMD_ADD_ADMIN
}
