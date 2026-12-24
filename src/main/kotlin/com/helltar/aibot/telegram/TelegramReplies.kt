package com.helltar.aibot.telegram

import com.annimon.tgbotsmodule.api.methods.Methods
import com.annimon.tgbotsmodule.commands.context.MessageContext
import com.helltar.aibot.utils.StringUtils.truncated
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.delay
import org.telegram.telegrambots.meta.api.methods.ActionType
import org.telegram.telegrambots.meta.api.methods.ParseMode
import org.telegram.telegrambots.meta.api.objects.message.Message
import org.telegram.telegrambots.meta.exceptions.TelegramApiRequestException
import java.io.ByteArrayInputStream
import kotlin.time.Duration.Companion.seconds

/** Sends the answers of a command to the chat its message came from. */
class TelegramReplies(private val ctx: MessageContext) {

    private companion object {
        const val MESSAGE_LENGTH_LIMIT = 4096
        const val CAPTION_LENGTH_LIMIT = 1024
        const val MAX_FLOOD_WAIT_SECONDS = 60
        val log = KotlinLogging.logger {}
    }

    /** Sends [html] in as many messages as it takes, each one a reply to the one before. */
    suspend fun sendText(html: String, replyTo: Int = ctx.messageId(), webPagePreview: Boolean = false) {
        html.splitTelegramHtml(MESSAGE_LENGTH_LIMIT)
            .fold(replyTo) { previous, piece -> sendPiece(piece, previous, webPagePreview) }
    }

    /** [caption] is plain text, cut to the length telegram takes. */
    suspend fun sendPhoto(image: ByteArray, caption: String): Message =
        retryingFloodLimit {
            ctx.replyToMessageWithPhoto()
                .setFile("image.jpg", ByteArrayInputStream(image))
                .setCaption(caption.truncated(CAPTION_LENGTH_LIMIT))
                .call(ctx.sender)
        }

    fun sendChatAction(action: ActionType) {
        Methods.sendChatAction(ctx.chatId(), action)
            .setMessageThreadId(ctx.messageThreadIdForReplies())
            .call(ctx.sender)
    }

    fun downloadPhoto(fileId: String): ByteArray {
        val file = ctx.sender.downloadFile(Methods.getFile(fileId).call(ctx.sender))

        return try {
            file.readBytes()
        } finally {
            file.delete()
        }
    }

    private suspend fun sendPiece(html: String, replyTo: Int, webPagePreview: Boolean): Int {
        suspend fun send(text: String, parseMode: String?) =
            retryingFloodLimit {
                ctx.replyToMessage(text)
                    .setReplyToMessageId(replyTo)
                    .setParseMode(parseMode)
                    .setWebPagePreviewEnabled(webPagePreview)
                    .call(ctx.sender)
            }.messageId

        return try {
            send(html, ParseMode.HTML)
        } catch (e: TelegramApiRequestException) {
            if (!e.isMarkupRejected()) throw e

            // the words matter more than the formatting
            log.warn { "telegram rejected the markup of an answer, sending it as plain text: ${e.message}" }
            send(html.withoutHtmlMarkup(), parseMode = null)
        }
    }

    // a group takes 20 messages of a bot per minute; an answer over that is already paid for, so it waits its turn
    private suspend fun <T> retryingFloodLimit(call: () -> T): T =
        try {
            call()
        } catch (e: TelegramApiRequestException) {
            val seconds = e.parameters?.retryAfter?.takeIf { it <= MAX_FLOOD_WAIT_SECONDS } ?: throw e
            log.warn { "telegram asks to wait $seconds seconds before the next message" }
            delay(seconds.seconds)
            call()
        }

    // telegram has no code of its own for it: a plain 400 "Bad Request: can't parse entities: ..."
    private fun TelegramApiRequestException.isMarkupRejected(): Boolean =
        errorCode == 400 && message?.contains("can't parse entities", ignoreCase = true) == true
}
