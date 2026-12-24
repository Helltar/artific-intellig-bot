package com.helltar.aibot.command.admin.allowlist

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.chatAllowlistDao
import com.helltar.aibot.messages.BotMessages
import com.helltar.aibot.telegram.asHtmlText

class ChatAllowlist(context: BotCommandContext) : BotCommand(context) {

    override suspend fun run() {
        val list =
            chatAllowlistDao.list().joinToString("\n") {
                listOfNotNull("<code>${it.chatId}</code>", it.title?.asHtmlText(), "<i>(${it.createdAt})</i>").joinToString(" ")
            }

        reply(list.ifEmpty { BotMessages.Ui.LIST_IS_EMPTY })
    }

    override fun commandName() =
        CommandNames.Admin.CMD_CHAT_ALLOW_LIST
}
