package com.helltar.aibot.command.admin.settings

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.commandsDao
import com.helltar.aibot.messages.BotMessages

class CommandState(context: BotCommandContext, private val disable: Boolean = false) : BotCommand(context) {

    private companion object {
        const val ENABLED_SYMBOL = """🟢"""
        const val DISABLED_SYMBOL = """⚪️"""
    }

    override suspend fun run() {
        if (arguments.isEmpty()) {
            reply(getCommandsStatusText())
            return
        }

        val commandName = arguments[0]

        if (!CommandNames.toggleableCommands.contains(commandName)) {
            val formattedCommands = CommandNames.toggleableCommands.joinToString { "<code>$it</code>" }
            reply(BotMessages.Command.notAvailable(commandName, formattedCommands))
            return
        }

        if (!disable)
            enable(commandName)
        else
            disable(commandName)
    }

    override fun commandName() =
        if (disable)
            CommandNames.Admin.CMD_DISABLE
        else
            CommandNames.Admin.CMD_ENABLE

    private suspend fun getCommandsStatusText() =
        CommandNames.toggleableCommands.map { commandName ->
            val isDisabled = commandsDao.isDisabled(commandName)
            val status = if (isDisabled) DISABLED_SYMBOL else ENABLED_SYMBOL
            "$status <code>$commandName</code>"
        }
            .sortedDescending()
            .joinToString("\n")

    private suspend fun enable(commandName: String) {
        if (!commandsDao.isDisabled(commandName))
            reply(BotMessages.Command.alreadyEnabled(commandName))
        else {
            commandsDao.changeState(commandName, false)
            reply(BotMessages.Command.enabled(commandName))
        }
    }

    private suspend fun disable(commandName: String) {
        if (commandsDao.isDisabled(commandName))
            reply(BotMessages.Command.alreadyDisabled(commandName))
        else {
            commandsDao.changeState(commandName, true)
            reply(BotMessages.Command.disabled(commandName))
        }
    }
}
