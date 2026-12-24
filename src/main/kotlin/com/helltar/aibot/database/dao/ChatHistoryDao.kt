package com.helltar.aibot.database.dao

import com.helltar.aibot.chat.ChatHistoryStorage
import com.helltar.aibot.chat.ChatMessage
import com.helltar.aibot.chat.DialogId
import com.helltar.aibot.chat.StoredMessage
import com.helltar.aibot.database.Database.dbTransaction
import com.helltar.aibot.database.tables.ChatMessagesTable
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.select

class ChatHistoryDao : ChatHistoryStorage {

    override suspend fun insert(dialog: DialogId, messages: List<ChatMessage>) {
        dbTransaction {
            ChatMessagesTable.batchInsert(messages, shouldReturnGeneratedValues = false) {
                this[ChatMessagesTable.chatId] = dialog.chatId
                this[ChatMessagesTable.userId] = dialog.userId
                this[ChatMessagesTable.role] = it.role
                this[ChatMessagesTable.content] = it.content
            }
        }
    }

    override suspend fun load(dialog: DialogId): List<StoredMessage> = dbTransaction {
        ChatMessagesTable
            .select(ChatMessagesTable.role, ChatMessagesTable.content, ChatMessagesTable.createdAt)
            .where { dialog.condition() }
            .orderBy(ChatMessagesTable.id)
            .map {
                StoredMessage(
                    ChatMessage(it[ChatMessagesTable.role], it[ChatMessagesTable.content]),
                    it[ChatMessagesTable.createdAt].toInstant()
                )
            }
    }

    // one statement for the whole cut: delete ... where id in (select ... order by id limit count)
    override suspend fun deleteOldest(dialog: DialogId, count: Int): Int = dbTransaction {
        val oldest =
            ChatMessagesTable
                .select(ChatMessagesTable.id)
                .where { dialog.condition() }
                .orderBy(ChatMessagesTable.id)
                .limit(count)

        ChatMessagesTable.deleteWhere { id inSubQuery oldest }
    }

    override suspend fun clear(dialog: DialogId): Boolean = dbTransaction {
        ChatMessagesTable.deleteWhere { dialog.condition() } > 0
    }

    private fun DialogId.condition() =
        (ChatMessagesTable.chatId eq chatId) and (ChatMessagesTable.userId eq userId)
}

val chatHistoryDao = ChatHistoryDao()
