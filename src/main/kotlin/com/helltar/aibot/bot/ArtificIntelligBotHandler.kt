package com.helltar.aibot.bot

import com.annimon.tgbotsmodule.BotHandler
import com.annimon.tgbotsmodule.BotModuleOptions
import com.annimon.tgbotsmodule.commands.CommandRegistry
import com.annimon.tgbotsmodule.commands.SimpleCommand
import com.annimon.tgbotsmodule.commands.authority.SimpleAuthority
import com.annimon.tgbotsmodule.commands.context.MessageContext
import com.helltar.aibot.BotServices
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandExecutor
import com.helltar.aibot.command.CommandNames.Admin.CMD_ADMIN_LIST
import com.helltar.aibot.command.CommandNames.Admin.CMD_BAN_LIST
import com.helltar.aibot.command.CommandNames.Admin.CMD_BAN_USER
import com.helltar.aibot.command.CommandNames.Admin.CMD_CHAT_ALLOW_LIST
import com.helltar.aibot.command.CommandNames.Admin.CMD_DISABLE
import com.helltar.aibot.command.CommandNames.Admin.CMD_ENABLE
import com.helltar.aibot.command.CommandNames.Admin.CMD_RM_ADMIN
import com.helltar.aibot.command.CommandNames.Admin.CMD_RM_CHAT
import com.helltar.aibot.command.CommandNames.Admin.CMD_UNBAN_USER
import com.helltar.aibot.command.CommandNames.Creator.CMD_ADD_ADMIN
import com.helltar.aibot.command.CommandNames.Creator.CMD_ADD_CHAT
import com.helltar.aibot.command.CommandNames.Creator.CMD_SLOWMODE
import com.helltar.aibot.command.CommandNames.Creator.CMD_UPDATE_CHAT_MODEL
import com.helltar.aibot.command.CommandNames.Creator.CMD_UPDATE_IMAGE_GEN_MODEL
import com.helltar.aibot.command.CommandNames.Creator.CMD_UPDATE_REASONING_EFFORT
import com.helltar.aibot.command.CommandNames.General.CMD_ABOUT
import com.helltar.aibot.command.CommandNames.General.CMD_MYID
import com.helltar.aibot.command.CommandNames.General.CMD_START
import com.helltar.aibot.command.CommandNames.User.CMD_CHAT
import com.helltar.aibot.command.CommandNames.User.CMD_CHATCTX
import com.helltar.aibot.command.CommandNames.User.CMD_CHAT_CTX_REMOVE
import com.helltar.aibot.command.CommandNames.User.CMD_IMAGE_GEN
import com.helltar.aibot.command.CommandOptions
import com.helltar.aibot.command.base.BotCommand
import com.helltar.aibot.command.admin.allowlist.AddChat
import com.helltar.aibot.command.admin.allowlist.ChatAllowlist
import com.helltar.aibot.command.admin.allowlist.RemoveChat
import com.helltar.aibot.command.admin.moderation.BanUser
import com.helltar.aibot.command.admin.moderation.Banlist
import com.helltar.aibot.command.admin.moderation.UnbanUser
import com.helltar.aibot.command.admin.settings.*
import com.helltar.aibot.command.admin.sudoers.AddAdmin
import com.helltar.aibot.command.admin.sudoers.AdminList
import com.helltar.aibot.command.admin.sudoers.RemoveAdmin
import com.helltar.aibot.command.chat.Chat
import com.helltar.aibot.command.chat.ChatCtx
import com.helltar.aibot.command.chat.ChatCtxRemove
import com.helltar.aibot.command.general.About
import com.helltar.aibot.command.general.MyId
import com.helltar.aibot.command.general.Start
import com.helltar.aibot.command.media.ImageGen
import com.helltar.aibot.exceptions.TelegramFormattingException
import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod
import org.telegram.telegrambots.meta.api.objects.EntityType
import org.telegram.telegrambots.meta.api.objects.Update
import org.telegram.telegrambots.meta.api.objects.message.Message
import org.telegram.telegrambots.meta.exceptions.TelegramApiException

class ArtificIntelligBotHandler(private val services: BotServices) : BotHandler(BotModuleOptions.createDefault(services.config.telegramBotToken)) {

    private val botConfig = services.config

    private val authority = SimpleAuthority(botConfig.creatorId)
    private val registry = CommandRegistry(botConfig.telegramBotUsername, authority)
    private val commandExecutor = CommandExecutor(botConfig.creatorId)

    private typealias CommandFactory = (BotCommandContext) -> BotCommand

    init {
        registerSimpleCommand(CMD_START, ::Start)
        registerSimpleCommand(CMD_MYID, ::MyId)
        registerSimpleCommand(CMD_ABOUT, ::About)
        registerSimpleCommand(CMD_CHATCTX, ::ChatCtx, checkRights = true)
        registerSimpleCommand(CMD_CHAT_CTX_REMOVE, ::ChatCtxRemove, checkRights = true)

        registerLongRunningCommand(CMD_CHAT, ::Chat)
        registerLongRunningCommand(CMD_IMAGE_GEN, ::ImageGen)

        registerAdminCommand(CMD_ENABLE, ::CommandState)
        registerAdminCommand(CMD_DISABLE, { CommandState(it, disable = true) })
        registerAdminCommand(CMD_BAN_LIST, ::Banlist)
        registerAdminCommand(CMD_BAN_USER, ::BanUser)
        registerAdminCommand(CMD_UNBAN_USER, ::UnbanUser)
        registerAdminCommand(CMD_RM_ADMIN, ::RemoveAdmin)
        registerAdminCommand(CMD_RM_CHAT, ::RemoveChat)
        registerAdminCommand(CMD_ADMIN_LIST, ::AdminList, privateChatOnly = true)
        registerAdminCommand(CMD_CHAT_ALLOW_LIST, ::ChatAllowlist, privateChatOnly = true)

        registerCreatorCommand(CMD_ADD_ADMIN, ::AddAdmin)
        registerCreatorCommand(CMD_ADD_CHAT, ::AddChat)
        registerCreatorCommand(CMD_SLOWMODE, ::SlowmodeSetting)
        registerCreatorCommand(CMD_UPDATE_CHAT_MODEL, ::UpdateChatModel)
        registerCreatorCommand(CMD_UPDATE_IMAGE_GEN_MODEL, ::UpdateImageGenModel)
        registerCreatorCommand(CMD_UPDATE_REASONING_EFFORT, ::UpdateReasoningEffort)
    }

    override fun onUpdate(update: Update): BotApiMethod<*>? {
        if (update.hasMessage() && update.message.isReply && update.message.hasText()) {
            val message = update.message

            if (shouldProcessMessage(message))
                processMessage(update, message)
        }

        registry.handleUpdate(this, update)

        return null
    }

    override fun handleTelegramApiException(e: TelegramApiException) {
        if (TelegramFormattingException.isFormattingError(e))
            throw TelegramFormattingException(e)

        throw e
    }

    private fun createCommandOptions(
        checkRights: Boolean = true,
        isAdminCommand: Boolean = false,
        isCreatorCommand: Boolean = false,
        isLongRunningCommand: Boolean = false,
        privateChatOnly: Boolean = false
    ) =
        CommandOptions(checkRights, isAdminCommand, isCreatorCommand, isLongRunningCommand, privateChatOnly)

    private fun executeLongRunningCommand(botCommand: BotCommand) {
        commandExecutor.execute(botCommand, createCommandOptions(isLongRunningCommand = true))
    }

    private fun shouldProcessMessage(message: Message): Boolean {
        val replyToMessage = message.replyToMessage
        val isReplyToBot = replyToMessage.from.userName == botConfig.telegramBotUsername
        return isReplyToBot && !replyToMessage.hasPhoto() && !message.text.startsWith("/")
    }

    private fun processMessage(update: Update, message: Message) {
        if (hasMention(message)) return
        if (message.replyToMessage.hasAudio() || message.replyToMessage.hasVoice()) return
        executeLongRunningCommand(Chat(BotCommandContext(MessageContext(this, update, ""), services)))
    }

    private fun hasMention(message: Message): Boolean =
        message.entities.orEmpty().any { it.type == EntityType.MENTION || it.type == EntityType.TEXTMENTION }

    private fun registerCommand(command: String, botCommand: CommandFactory, options: CommandOptions) {
        registry.register(SimpleCommand("/$command") { commandExecutor.execute(botCommand(BotCommandContext(it, services)), options) })
    }

    private fun registerSimpleCommand(command: String, botCommand: CommandFactory, checkRights: Boolean = false) {
        registerCommand(command, botCommand, createCommandOptions(checkRights = checkRights))
    }

    private fun registerLongRunningCommand(command: String, botCommand: CommandFactory) {
        registerCommand(command, botCommand, createCommandOptions(isLongRunningCommand = true))
    }

    private fun registerAdminCommand(command: String, botCommand: CommandFactory, privateChatOnly: Boolean = false) {
        registerCommand(command, botCommand, createCommandOptions(isAdminCommand = true, privateChatOnly = privateChatOnly))
    }

    private fun registerCreatorCommand(command: String, botCommand: CommandFactory, privateChatOnly: Boolean = false) {
        registerCommand(command, botCommand, createCommandOptions(isCreatorCommand = true, privateChatOnly = privateChatOnly))
    }
}
