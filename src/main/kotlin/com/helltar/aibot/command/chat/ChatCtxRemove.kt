package com.helltar.aibot.command.chat

import com.helltar.aibot.chat.ChatHistory
import com.helltar.aibot.chat.DialogId
import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.sudoersDao
import com.helltar.aibot.messages.BotMessages
import com.helltar.aibot.telegram.authorId
import com.helltar.aibot.telegram.authorName

class ChatCtxRemove(context: BotCommandContext) : BotCommand(context) {

    override suspend fun run() {
        val targetId = repliedMessage?.authorId ?: authorId
        val targetName = repliedMessage?.authorName.takeIf { targetId != authorId }

        val text =
            when {
                targetId != authorId && !sudoersDao.isAdmin(authorId) -> BotMessages.Command.ADMIN_ONLY
                isCreator(targetId) && !isCreator(authorId) -> BotMessages.Command.CREATOR_CONTEXT_CANNOT_BE_DELETED
                ChatHistory().clear(DialogId(message.chatId, targetId)) -> BotMessages.Chat.contextRemoved(targetName)
                else -> BotMessages.Chat.contextEmpty(targetName)
            }

        reply(text)
    }

    override fun commandName() =
        CommandNames.User.CMD_CHAT_CTX_REMOVE
}
