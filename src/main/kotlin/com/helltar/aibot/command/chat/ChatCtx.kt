package com.helltar.aibot.command.chat

import com.helltar.aibot.chat.ChatHistory
import com.helltar.aibot.chat.DialogId
import com.helltar.aibot.chat.StoredMessage
import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.sudoersDao
import com.helltar.aibot.messages.BotMessages
import com.helltar.aibot.openai.ApiConfig.ChatRole
import com.helltar.aibot.telegram.asHtmlText
import com.helltar.aibot.telegram.authorId
import com.helltar.aibot.utils.StringUtils.singleLineTruncated
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class ChatCtx(context: BotCommandContext) : BotCommand(context) {

    private companion object {
        val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(ZoneId.systemDefault())
    }

    override suspend fun run() {
        val targetId = repliedMessage?.authorId ?: authorId

        val text =
            when {
                targetId != authorId && !sudoersDao.isAdmin(authorId) -> BotMessages.Command.ADMIN_ONLY
                isCreator(targetId) && !isCreator(authorId) -> BotMessages.Command.CREATOR_CONTEXT_CANNOT_BE_VIEWED
                else -> format(ChatHistory().load(DialogId(message.chatId, targetId)))
            }

        reply(text)
    }

    override fun commandName() =
        CommandNames.User.CMD_CHATCTX

    private fun format(history: List<StoredMessage>): String =
        history
            .filter { it.message.role == ChatRole.USER }
            .joinToString("\n\n") { "▫️ <b>${dateFormatter.format(it.createdAt)}</b>\n${it.message.content.singleLineTruncated(100).asHtmlText()}" }
            .ifEmpty { BotMessages.Chat.CONTEXT_EMPTY }
}
