package com.helltar.aibot.command.admin.allowlist

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.chatAllowlistDao
import com.helltar.aibot.messages.BotMessages

class AddChat(context: BotCommandContext) : BotCommand(context) {

    private val chatId = if (arguments.isEmpty()) message.chatId else arguments[0].toLongOrNull()

    override fun inputProblem() =
        if (chatId == null) BotMessages.Usage.addChat() else null

    override suspend fun run() {
        val title = arguments.drop(1).joinToString(" ").ifEmpty { message.chat.title.takeIf { chatId == message.chatId } }

        if (chatAllowlistDao.add(chatId!!, title))
            reply(BotMessages.Allowlist.CHAT_ADDED)
        else
            reply(BotMessages.Allowlist.CHAT_EXISTS)
    }

    override fun commandName() =
        CommandNames.Creator.CMD_ADD_CHAT
}
