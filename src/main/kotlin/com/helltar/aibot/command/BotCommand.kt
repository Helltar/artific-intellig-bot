package com.helltar.aibot.command

import com.helltar.aibot.telegram.TelegramReplies
import com.helltar.aibot.telegram.authorId
import com.helltar.aibot.telegram.repliedMessage
import org.telegram.telegrambots.meta.api.methods.ActionType
import org.telegram.telegrambots.meta.api.objects.message.Message

abstract class BotCommand(context: BotCommandContext) {

    protected val services = context.services
    protected val replies = TelegramReplies(context.messageContext)

    val message: Message = context.messageContext.message()
    val authorId: Long = message.authorId

    protected val repliedMessage: Message? = message.repliedMessage
    protected val arguments: Array<String> = context.messageContext.arguments()
    protected val argumentsString: String = context.messageContext.argumentsAsString()

    protected open val chatAction: ActionType = ActionType.TYPING

    abstract fun commandName(): String

    /** What to answer instead of running when the command was called in a wrong way, null when it can run. */
    open fun inputProblem(): String? = null

    abstract suspend fun run()

    suspend fun reply(html: String, webPagePreview: Boolean = false) {
        replies.sendText(html, webPagePreview = webPagePreview)
    }

    fun sendChatAction() {
        replies.sendChatAction(chatAction)
    }

    protected fun isCreator(userId: Long): Boolean =
        userId == services.config.creatorId
}
