package com.helltar.aibot.chat

import com.helltar.aibot.database.dao.chatHistoryDao
import com.helltar.aibot.openai.ApiConfig.ChatRole
import io.github.oshai.kotlinlogging.KotlinLogging
import java.time.Instant

/**
 * One dialog with the bot: a user in a chat. What somebody writes to the bot in private or in one group
 * must not come up in another.
 */
data class DialogId(val chatId: Long, val userId: Long)

data class ChatMessage(val role: String, val content: String)

data class StoredMessage(val message: ChatMessage, val createdAt: Instant)

interface ChatHistoryStorage {

    /** Saves [messages] all together or not at all. */
    suspend fun insert(dialog: DialogId, messages: List<ChatMessage>)

    suspend fun load(dialog: DialogId): List<StoredMessage>

    // returns how many messages were deleted
    suspend fun deleteOldest(dialog: DialogId, count: Int): Int

    suspend fun clear(dialog: DialogId): Boolean
}

/**
 * The history of the dialogs: user and assistant messages only. The system prompt is not a part of it, it is
 * built per request by [SystemPrompt].
 *
 * A history is limited in tokens, as the API counted them for the last request (see [fitTokenBudget]).
 * It grows until a request crosses [MAX_REQUEST_TOKENS] and is then cut to about a half at once:
 * between the cuts the beginning of the dialog stays the same, so the API keeps serving it from the
 * prompt cache. Dropping one old message per request would change that prefix on every request.
 */
class ChatHistory(private val storage: ChatHistoryStorage = chatHistoryDao) {

    private companion object {
        const val MAX_REQUEST_TOKENS = 32_000
        const val TRIMMED_HISTORY_TOKENS = MAX_REQUEST_TOKENS / 2
        val log = KotlinLogging.logger {}
    }

    suspend fun load(dialog: DialogId): List<StoredMessage> =
        storage.load(dialog)

    suspend fun messages(dialog: DialogId): List<ChatMessage> =
        storage.load(dialog).map { it.message }

    /** Only an answered question gets into the history: one that failed would be sent again with every next one, and fail them too. */
    suspend fun saveExchange(dialog: DialogId, question: String, answer: String) =
        storage.insert(dialog, listOf(ChatMessage(ChatRole.USER, question), ChatMessage(ChatRole.ASSISTANT, answer)))

    suspend fun clear(dialog: DialogId): Boolean =
        storage.clear(dialog)

    /**
     * Cuts the oldest messages once a request crossed the token budget.
     *
     * [requestTokens] is `usage.input_tokens` of the request and [requestChars] the length of all the text
     * it sent. Their ratio turns the budget into characters, so no local tokenizer is needed and the
     * estimate follows the language of the dialog.
     */
    suspend fun fitTokenBudget(dialog: DialogId, requestTokens: Int, requestChars: Int) {
        if (requestTokens <= MAX_REQUEST_TOKENS || requestChars <= 0) return

        val tokensPerChar = requestTokens.toDouble() / requestChars
        val history = messages(dialog)

        var count = 0
        var chars = history.sumOf { it.content.length }

        // never let the history start with an assistant message, an answer without its question only confuses the model
        while (count < history.size &&
            (chars * tokensPerChar > TRIMMED_HISTORY_TOKENS || history[count].role == ChatRole.ASSISTANT)
        ) {
            chars -= history[count].content.length
            count++
        }

        if (count == 0) return

        val deleted = storage.deleteOldest(dialog, count)

        log.info { "request took $requestTokens input tokens, $deleted oldest messages dropped from the history" }
    }
}
