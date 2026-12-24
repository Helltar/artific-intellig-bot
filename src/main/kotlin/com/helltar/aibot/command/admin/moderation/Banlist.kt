package com.helltar.aibot.command.admin.moderation

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.banlistDao
import com.helltar.aibot.messages.BotMessages
import com.helltar.aibot.telegram.asHtmlText

class Banlist(context: BotCommandContext) : BotCommand(context) {

    override suspend fun run() {
        val list =
            banlistDao.list().joinToString("\n") {
                val name = (it.username ?: it.firstName).asHtmlText()
                val reason = it.reason?.let { reason -> "<i>(${reason.asHtmlText()})</i>" }

                listOfNotNull("<code>${it.userId}</code>", "<b>$name</b>", reason, "<i>(${it.bannedAt})</i>").joinToString(" ")
            }

        reply(list.ifEmpty { BotMessages.Ui.LIST_IS_EMPTY })
    }

    override fun commandName() =
        CommandNames.Admin.CMD_BAN_LIST
}
