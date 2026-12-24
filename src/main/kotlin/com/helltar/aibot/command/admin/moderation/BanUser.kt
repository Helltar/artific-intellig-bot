package com.helltar.aibot.command.admin.moderation

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.banlistDao
import com.helltar.aibot.database.dao.sudoersDao
import com.helltar.aibot.messages.BotMessages
import com.helltar.aibot.telegram.authorId
import com.helltar.aibot.telegram.authorName
import com.helltar.aibot.telegram.authorUsername

class BanUser(context: BotCommandContext) : BotCommand(context) {

    override fun inputProblem() =
        if (repliedMessage == null) BotMessages.Usage.ban() else null

    override suspend fun run() {
        val target = repliedMessage!!

        val text =
            when {
                // the checks let the admins through before they look at the bans
                sudoersDao.isAdmin(target.authorId) -> BotMessages.Moderation.ADMIN_CANNOT_BE_BANNED
                banlistDao.ban(target.authorId, target.authorUsername, target.authorName, argumentsString.ifBlank { null }) -> BotMessages.Moderation.USER_BANNED
                else -> BotMessages.Moderation.USER_ALREADY_BANNED
            }

        reply(text)
    }

    override fun commandName() =
        CommandNames.Admin.CMD_BAN_USER
}
