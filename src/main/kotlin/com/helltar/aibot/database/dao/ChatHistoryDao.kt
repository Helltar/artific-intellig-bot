package com.helltar.aibot.database.dao

import com.helltar.aibot.chat.ChatHistoryStorage
import com.helltar.aibot.chat.ChatMessage
import com.helltar.aibot.database.Database.dbTransaction
import com.helltar.aibot.database.tables.ChatMessagesTable
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inSubQuery
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import java.time.Instant

class ChatHistoryDao : ChatHistoryStorage {

    override suspend fun insert(userId: Long, message: ChatMessage): Boolean = dbTransaction {
        ChatMessagesTable
            .insert {
                it[this.userId] = userId
                it[role] = message.role
                it[content] = message.content
            }.insertedCount > 0
    }

    override suspend fun loadHistory(userId: Long): List<Pair<ChatMessage, Instant>> = dbTransaction {
        ChatMessagesTable
            .select(ChatMessagesTable.role, ChatMessagesTable.content, ChatMessagesTable.createdAt)
            .where { ChatMessagesTable.userId eq userId }
            .orderBy(ChatMessagesTable.id)
            .map {
                ChatMessage(
                    it[ChatMessagesTable.role],
                    it[ChatMessagesTable.content]
                ) to it[ChatMessagesTable.createdAt].toInstant()
            }
    }

    // one statement for the whole cut: delete ... where id in (select ... order by id limit count)
    override suspend fun deleteOldest(userId: Long, count: Int): Int = dbTransaction {
        val oldest =
            ChatMessagesTable
                .select(ChatMessagesTable.id)
                .where { ChatMessagesTable.userId eq userId }
                .orderBy(ChatMessagesTable.id)
                .limit(count)

        ChatMessagesTable.deleteWhere { id inSubQuery oldest }
    }

    override suspend fun clearHistory(userId: Long): Boolean = dbTransaction {
        ChatMessagesTable
            .deleteWhere { ChatMessagesTable.userId eq userId } > 0
    }
}

val chatHistoryDao = ChatHistoryDao()
