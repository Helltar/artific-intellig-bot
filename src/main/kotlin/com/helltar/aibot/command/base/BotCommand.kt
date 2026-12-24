package com.helltar.aibot.command.base

import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.support.CommandAccessSupport
import com.helltar.aibot.command.support.CommandMessageSupport
import org.telegram.telegrambots.meta.api.methods.ActionType
import org.telegram.telegrambots.meta.api.objects.message.Message
import java.io.File

abstract class BotCommand(commandContext: BotCommandContext) : BaseCommand(commandContext) {

    protected open val chatAction: ActionType = ActionType.TYPING

    protected val services = commandContext.services
    private val accessSupport = CommandAccessSupport(ctx, userId, services.config.creatorId, services.config.telegramBotUsername)
    private val messageSupport = CommandMessageSupport(ctx, message, replyMessage)

    suspend fun isCommandDisabled(command: String) =
        accessSupport.isCommandDisabled(command)

    suspend fun isChatInAllowlist() =
        accessSupport.isChatInAllowlist()

    suspend fun isUserBanned(userId: Long) =
        accessSupport.isUserBanned(userId)

    suspend fun isAdmin() =
        accessSupport.isAdmin()

    protected fun isCreator(userId: Long) =
        accessSupport.isCreator(userId)

    protected fun isNotMyMessage(message: Message?) =
        accessSupport.isNotMyMessage(message)

    fun replyToMessage(text: String, messageId: Int = message.messageId, webPagePreview: Boolean = false) {
        messageSupport.replyToMessage(text, messageId, webPagePreview)
    }

    fun sendChatAction() =
        messageSupport.sendChatAction(chatAction)

    protected fun replyToMessageWithPhoto(bytes: ByteArray, caption: String, messageId: Int? = message.messageId): Message =
        messageSupport.replyToMessageWithPhoto(bytes, caption, messageId)

    protected fun replyWithHtmlDocument(text: String, caption: String): Int =
        messageSupport.replyWithHtmlDocument(text, caption)

    protected fun downloadPhoto(message: Message? = replyMessage, limitBytes: Int): File? =
        messageSupport.downloadPhoto(message, limitBytes)
}
