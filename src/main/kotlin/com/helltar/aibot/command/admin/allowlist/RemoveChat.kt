package com.helltar.aibot.command.admin.allowlist

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.chatAllowlistDao
import com.helltar.aibot.messages.BotMessages

class RemoveChat(context: BotCommandContext) : BotCommand(context) {

    private val chatId = if (arguments.isEmpty()) message.chatId else arguments[0].toLongOrNull()

    override fun inputProblem() =
        if (chatId == null) BotMessages.Usage.removeChat() else null

    override suspend fun run() {
        if (chatAllowlistDao.remove(chatId!!))
            reply(BotMessages.Allowlist.CHAT_REMOVED)
        else
            reply(BotMessages.Allowlist.CHAT_NOT_EXISTS)
    }

    override fun commandName() =
        CommandNames.Admin.CMD_RM_CHAT
}
