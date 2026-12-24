package com.helltar.aibot.openai.service

import com.helltar.aibot.chat.ChatMessage
import com.helltar.aibot.openai.ApiConfig.ChatRole
import com.helltar.aibot.openai.ApiConfig.Endpoints
import com.helltar.aibot.openai.ApiConfig.ReasoningEffort
import com.helltar.aibot.openai.ApiUser
import com.helltar.aibot.openai.OpenAiClient
import com.helltar.aibot.openai.models.ErrorResponseData
import com.helltar.aibot.openai.models.responses.*
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.client.call.*
import io.ktor.client.plugins.*
import java.util.*

/** Everything that is said to the model in one request. [photo] is a jpeg the question is about. */
data class ChatRequest(
    val userId: Long,
    val instructions: String,
    val history: List<ChatMessage>,
    val question: String,
    val context: String,
    val photo: ByteArray? = null
) {
    val textLength: Int
        get() = instructions.length + history.sumOf { it.content.length } + question.length + context.length
}

data class ChatAnswer(val text: String, val usage: UsageData?)

class ChatService(private val client: OpenAiClient) {

    private companion object {
        // reasoning and answer together: far over any answer fit for a chat, and a limit to what one request can cost
        const val MAX_OUTPUT_TOKENS = 25_000

        const val EFFORT_PARAM = "reasoning.effort"

        val log = KotlinLogging.logger {}
    }

    suspend fun answer(model: String, reasoningEffort: String, request: ChatRequest): ChatAnswer {
        val data =
            ResponsesRequestData(
                model = model,
                input = request.toInput(),
                safetyIdentifier = ApiUser.safetyIdentifier(request.userId),
                maxOutputTokens = MAX_OUTPUT_TOKENS,
                reasoning = reasoningEffort.takeUnless { it == ReasoningEffort.MODEL_DEFAULT }?.let(::ReasoningData)
            )

        val response = post(data)

        log.info { "chat: ${response.model}, status=${response.status}, ${response.usage?.summary()}" }

        return ChatAnswer(response.answerText(), response.usage)
    }

    /*
     * the order is what the prompt cache lives on: the api reuses the longest beginning a request shares with an
     * earlier one, up to the end of a user message. so the static prompt goes first, the growing history after it, and
     * what differs in every request, the time for one, goes last. there is no `prompt_cache_key`: a key per user would
     * keep the users from sharing the static prompt, and each would pay for writing it to the cache anew.
     */
    private fun ChatRequest.toInput(): List<InputMessageData> =
        buildList {
            add(InputMessageData(ChatRole.DEVELOPER, instructions))
            history.forEach { add(InputMessageData(it.role, it.content)) }

            if (photo == null)
                add(InputMessageData(ChatRole.USER, question))
            else
                add(InputMessageData(ChatRole.USER, question, "data:image/jpeg;base64,${Base64.getEncoder().encodeToString(photo)}"))

            add(InputMessageData(ChatRole.DEVELOPER, context))
        }

    // the models differ in the efforts they take: one set for the last model must not leave the bot without answers on the next
    private suspend fun post(request: ResponsesRequestData): ResponsesResponseData =
        try {
            client.post(Endpoints.RESPONSES, request).body()
        } catch (e: ClientRequestException) {
            val error = runCatching { e.response.body<ErrorResponseData>().error }.getOrNull()

            if (request.reasoning == null || error?.param != EFFORT_PARAM) throw e

            log.warn { "leaving the reasoning effort to the model: ${error.message}" }
            client.post(Endpoints.RESPONSES, request.copy(reasoning = null)).body()
        }
}
