package com.helltar.aibot.command.admin.sudoers

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.sudoersDao
import com.helltar.aibot.messages.BotMessages
import com.helltar.aibot.telegram.asHtmlText

class AdminList(context: BotCommandContext) : BotCommand(context) {

    override suspend fun run() {
        val list =
            sudoersDao.list().joinToString("\n") {
                val name = it.username?.let { username -> "<b>${username.asHtmlText()}</b>" }
                listOfNotNull("<code>${it.userId}</code>", name, "<i>(${it.createdAt})</i>").joinToString(" ")
            }

        reply(list.ifEmpty { BotMessages.Ui.LIST_IS_EMPTY })
    }

    override fun commandName() =
        CommandNames.Admin.CMD_ADMIN_LIST
}
