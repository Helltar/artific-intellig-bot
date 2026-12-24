package com.helltar.aibot.command.admin.sudoers

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.sudoersDao
import com.helltar.aibot.messages.BotMessages

class RemoveAdmin(context: BotCommandContext) : BotCommand(context) {

    private val userId = arguments.firstOrNull()?.toLongOrNull()

    override fun inputProblem() =
        if (userId == null) BotMessages.Usage.removeAdmin() else null

    override suspend fun run() {
        val text =
            when {
                isCreator(userId!!) -> BotMessages.Admins.CREATOR_CANNOT_BE_REMOVED
                sudoersDao.remove(userId) -> BotMessages.Admins.REMOVED
                else -> BotMessages.Admins.NOT_EXISTS
            }

        reply(text)
    }

    override fun commandName() =
        CommandNames.Admin.CMD_RM_ADMIN
}
