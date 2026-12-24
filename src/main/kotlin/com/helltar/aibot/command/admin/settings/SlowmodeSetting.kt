package com.helltar.aibot.command.admin.settings

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.configurationsDao
import com.helltar.aibot.messages.BotMessages

class SlowmodeSetting(context: BotCommandContext) : BotCommand(context) {

    override suspend fun run() {
        val limit = arguments.firstOrNull()?.toIntOrNull()?.takeIf { it >= 1 }

        val text =
            when {
                limit == null -> BotMessages.Usage.slowmode(configurationsDao.slowmodeMaxUsageCount())
                else -> {
                    configurationsDao.updateSlowmodeMaxUsageCount(limit)
                    BotMessages.Slowmode.updated(limit)
                }
            }

        reply(text)
    }

    override fun commandName() =
        CommandNames.Creator.CMD_SLOWMODE
}
