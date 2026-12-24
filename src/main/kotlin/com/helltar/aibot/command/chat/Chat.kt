package com.helltar.aibot.command.chat

import com.helltar.aibot.chat.ChatHistory
import com.helltar.aibot.chat.DialogId
import com.helltar.aibot.chat.UserPrompt
import com.helltar.aibot.chat.UserPrompt.Problem
import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.configurationsDao
import com.helltar.aibot.messages.BotMessages
import com.helltar.aibot.openai.service.ChatRequest
import com.helltar.aibot.telegram.asHtmlText
import com.helltar.aibot.telegram.authorName
import com.helltar.aibot.telegram.authorUsername
import com.helltar.aibot.telegram.withModelMarkupRepaired
import com.helltar.aibot.telegram.withoutHtmlMarkup
import io.github.oshai.kotlinlogging.KotlinLogging

class Chat(context: BotCommandContext) : BotCommand(context) {

    private companion object {
        val log = KotlinLogging.logger {}
    }

    private val dialog = DialogId(message.chatId, authorId)
    private val chatHistory = ChatHistory()
    private val prompt = UserPrompt(message, argumentsString, services.config.telegramBotUsername)

    override fun commandName() =
        CommandNames.User.CMD_CHAT

    override fun inputProblem(): String? =
        when (prompt.problem) {
            Problem.EMPTY -> BotMessages.Chat.HELLO
            Problem.TOO_LONG -> BotMessages.Command.manyCharacters(UserPrompt.QUESTION_LENGTH_LIMIT)
            Problem.REPLIED_WITHOUT_TEXT -> BotMessages.Chat.MESSAGE_TEXT_NOT_FOUND
            null -> null
        }

    override suspend fun run() {
        val history = chatHistory.messages(dialog)
        val question = prompt.text(history)

        val request =
            ChatRequest(
                userId = authorId,
                instructions = services.systemPrompt.instructions,
                history = history,
                question = question,
                context = requestContext()
            )

        val answer =
            try {
                val photo = prompt.photoFileId?.let(replies::downloadPhoto)
                services.chatService.answer(configurationsDao.chatModel(), configurationsDao.reasoningEffort(), request.copy(photo = photo))
            } catch (e: Exception) {
                log.error(e) { "no answer for user $authorId" }
                reply(BotMessages.Chat.EXCEPTION)
                return
            }

        // an answer of nothing but markup is shown as it is
        val answerHtml = answer.text.withModelMarkupRepaired().takeIf { it.withoutHtmlMarkup().isNotBlank() } ?: answer.text.asHtmlText()
        replies.sendText(answerHtml, prompt.answeredMessageId)

        // the user has the answer already and does not wait for the database
        chatHistory.saveExchange(dialog, question, answerHtml)
        answer.usage?.let { chatHistory.fitTokenBudget(dialog, it.inputTokens, request.textLength) }
    }

    private fun requestContext(): String {
        val userName = message.authorUsername ?: message.authorName
        return services.systemPrompt.context(roomName = message.chat.title ?: userName, userName, authorId)
    }
}
