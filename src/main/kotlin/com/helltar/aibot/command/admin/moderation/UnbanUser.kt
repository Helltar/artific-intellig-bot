package com.helltar.aibot.command.admin.moderation

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.banlistDao
import com.helltar.aibot.messages.BotMessages
import com.helltar.aibot.telegram.authorId

class UnbanUser(context: BotCommandContext) : BotCommand(context) {

    private val targetId = if (arguments.isEmpty()) repliedMessage?.authorId else arguments[0].toLongOrNull()

    override fun inputProblem() =
        if (targetId == null) BotMessages.Usage.unban() else null

    override suspend fun run() {
        if (banlistDao.unban(targetId!!))
            reply(BotMessages.Moderation.USER_UNBANNED)
        else
            reply(BotMessages.Moderation.USER_NOT_BANNED)
    }

    override fun commandName() =
        CommandNames.Admin.CMD_UNBAN_USER
}
