package com.helltar.aibot.chat

import com.helltar.aibot.telegram.isWrittenBy
import com.helltar.aibot.telegram.isWrittenByBot
import com.helltar.aibot.telegram.photoWithin
import com.helltar.aibot.telegram.repliedMessage
import com.helltar.aibot.telegram.withoutHtmlMarkup
import com.helltar.aibot.utils.StringUtils.truncated
import org.telegram.telegrambots.meta.api.objects.message.Message

/**
 * What a message asks the bot: the text the user wrote and the message it is a reply to.
 *
 * [question] is what the user wrote themselves, without the command; empty when they only replied with it.
 */
class UserPrompt(message: Message, private val question: String, botUsername: String) {

    companion object {
        const val QUESTION_LENGTH_LIMIT = 4000
        const val IMAGE_SIZE_LIMIT_BYTES = 1024 * 1024
        private const val DEFAULT_IMAGE_QUESTION = "What's in this image?"
        private val WHITESPACE = Regex("\\s+")
    }

    enum class Problem { EMPTY, TOO_LONG, REPLIED_WITHOUT_TEXT }

    private val replied = message.repliedMessage
    private val isReplyToBot = replied?.isWrittenBy(botUsername) == true

    // a part of the message may be picked for the quote
    private val quote =
        replied?.let { (message.quote?.text ?: it.text ?: it.caption).orEmpty().trim().truncated(QUESTION_LENGTH_LIMIT) }.orEmpty()

    val photoFileId: String? =
        replied?.photoWithin(IMAGE_SIZE_LIMIT_BYTES)?.fileId

    val problem: Problem? =
        when {
            question.length > QUESTION_LENGTH_LIMIT -> Problem.TOO_LONG
            question.isNotBlank() || photoFileId != null -> null
            replied == null || isReplyToBot -> Problem.EMPTY
            quote.isEmpty() -> Problem.REPLIED_WITHOUT_TEXT
            else -> null
        }

    // a bare command under somebody's message asks to answer that message, not the command
    val answeredMessageId: Int =
        if (replied != null && question.isBlank() && photoFileId == null && !replied.isWrittenByBot) replied.messageId else message.messageId

    /** The text for the model. An answer of the bot that is already in [history] is not repeated. */
    fun text(history: List<ChatMessage>): String {
        val ownText = question.trim().ifEmpty { if (photoFileId != null) DEFAULT_IMAGE_QUESTION else "" }

        return when {
            quote.isEmpty() || (isReplyToBot && history.contain(quote)) -> ownText
            ownText.isEmpty() -> quote
            else -> "$ownText\n\nIn reply to the message:\n\"\"\"\n$quote\n\"\"\""
        }
    }

    // telegram gives the text of a message without the markup it was sent with
    private fun List<ChatMessage>.contain(text: String): Boolean {
        val words = text.removeSuffix("…").onlyWords()
        return any { words in it.content.withoutHtmlMarkup().onlyWords() }
    }

    private fun String.onlyWords() =
        replace(WHITESPACE, " ").trim()
}
