package com.helltar.aibot.bot

import com.annimon.tgbotsmodule.BotHandler
import com.annimon.tgbotsmodule.BotModuleOptions
import com.annimon.tgbotsmodule.commands.CommandRegistry
import com.annimon.tgbotsmodule.commands.SimpleCommand
import com.annimon.tgbotsmodule.commands.authority.SimpleAuthority
import com.annimon.tgbotsmodule.commands.context.MessageContext
import com.helltar.aibot.BotServices
import com.helltar.aibot.command.*
import com.helltar.aibot.command.CommandNames.Admin
import com.helltar.aibot.command.CommandNames.Creator
import com.helltar.aibot.command.CommandNames.General
import com.helltar.aibot.command.CommandNames.User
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
import com.helltar.aibot.telegram.isWrittenBy
import com.helltar.aibot.telegram.repliedMessage
import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod
import org.telegram.telegrambots.meta.api.objects.EntityType
import org.telegram.telegrambots.meta.api.objects.Update
import org.telegram.telegrambots.meta.api.objects.message.Message
import org.telegram.telegrambots.meta.exceptions.TelegramApiException
import kotlin.time.Duration

// open for the tests, which stand in for the bot api by overriding its calls
open class ArtificIntelligBotHandler(private val services: BotServices) : BotHandler(BotModuleOptions.createDefault(services.config.telegramBotToken)) {

    private companion object {
        val CHAT_OPTIONS = CommandOptions(Access.MEMBER, isAi = true)
    }

    private val botUsername = services.config.telegramBotUsername
    private val registry = CommandRegistry(botUsername, SimpleAuthority(services.config.creatorId))
    private val commandExecutor = CommandExecutor(services.config.creatorId)

    init {
        register(General.CMD_START, Access.ANYONE, ::Start)
        register(General.CMD_MYID, Access.ANYONE, ::MyId)
        register(General.CMD_ABOUT, Access.ANYONE, ::About)

        register(User.CMD_CHAT, CHAT_OPTIONS, ::Chat)
        register(User.CMD_IMAGE_GEN, CommandOptions(Access.MEMBER, isAi = true), ::ImageGen)
        register(User.CMD_CHATCTX, Access.MEMBER, ::ChatCtx)
        register(User.CMD_CHAT_CTX_REMOVE, Access.MEMBER, ::ChatCtxRemove)

        register(Admin.CMD_ENABLE, Access.ADMIN, ::CommandState)
        register(Admin.CMD_DISABLE, Access.ADMIN) { CommandState(it, disable = true) }
        register(Admin.CMD_BAN_LIST, Access.ADMIN, ::Banlist)
        register(Admin.CMD_BAN_USER, Access.ADMIN, ::BanUser)
        register(Admin.CMD_UNBAN_USER, Access.ADMIN, ::UnbanUser)
        register(Admin.CMD_RM_ADMIN, Access.ADMIN, ::RemoveAdmin)
        register(Admin.CMD_RM_CHAT, Access.ADMIN, ::RemoveChat)
        register(Admin.CMD_ADMIN_LIST, CommandOptions(Access.ADMIN, privateChatOnly = true), ::AdminList)
        register(Admin.CMD_CHAT_ALLOW_LIST, CommandOptions(Access.ADMIN, privateChatOnly = true), ::ChatAllowlist)

        register(Creator.CMD_ADD_ADMIN, Access.OWNER, ::AddAdmin)
        register(Creator.CMD_ADD_CHAT, Access.OWNER, ::AddChat)
        register(Creator.CMD_SLOWMODE, Access.OWNER, ::SlowmodeSetting)
        register(Creator.CMD_UPDATE_CHAT_MODEL, Access.OWNER, ::UpdateChatModel)
        register(Creator.CMD_UPDATE_IMAGE_GEN_MODEL, Access.OWNER, ::UpdateImageGenModel)
        register(Creator.CMD_UPDATE_REASONING_EFFORT, Access.OWNER, ::UpdateReasoningEffort)
    }

    @Volatile
    private var isStopping = false

    override fun onUpdate(update: Update): BotApiMethod<*>? {
        if (isStopping) return null

        if (update.hasMessage() && update.message.continuesDialog())
            commandExecutor.execute(Chat(commandContext(MessageContext(this, update, update.message.text))), CHAT_OPTIONS)
        else
            registry.handleUpdate(this, update)

        return null
    }

    // the library only logs a failed call by default, while the commands have to know about it
    override fun handleTelegramApiException(e: TelegramApiException) {
        throw e
    }

    /**
     * Leaves the updates that still come to the next run of the bot. The last poll may bring some while the process
     * waits for its commands; no later poll confirms them, so telegram sends them again, and they must not run twice.
     */
    fun stopHandlingUpdates() {
        isStopping = true
    }

    /** Waits for the answers that are already being paid for, called when the process is asked to stop. */
    suspend fun awaitRunningCommands(timeout: Duration) =
        commandExecutor.awaitRunning(timeout)

    // a reply to a text of the bot goes on with the dialog without a command, unless it is meant for somebody else
    private fun Message.continuesDialog(): Boolean {
        val replied = repliedMessage ?: return false

        return hasText() &&
                !text.startsWith("/") &&
                replied.isWrittenBy(botUsername) &&
                !(replied.hasPhoto() || replied.hasAudio() || replied.hasVoice()) &&
                !mentionsSomebodyElse()
    }

    private fun Message.mentionsSomebodyElse(): Boolean =
        entities.orEmpty().any {
            when (it.type) {
                EntityType.TEXTMENTION -> true
                EntityType.MENTION -> !text.substring(it.offset, it.offset + it.length).equals("@$botUsername", ignoreCase = true)
                else -> false
            }
        }

    private fun register(name: String, access: Access, command: (BotCommandContext) -> BotCommand) =
        register(name, CommandOptions(access), command)

    private fun register(name: String, options: CommandOptions, command: (BotCommandContext) -> BotCommand) {
        registry.register(SimpleCommand("/$name") { commandExecutor.execute(command(commandContext(it)), options) })
    }

    private fun commandContext(messageContext: MessageContext) =
        BotCommandContext(messageContext, services)
}
