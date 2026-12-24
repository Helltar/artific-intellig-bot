package com.helltar.aibot.chat

import java.time.Instant

data class ChatMessage(val role: String, val content: String)

interface ChatHistoryStorage {

    suspend fun insert(userId: Long, message: ChatMessage): Boolean

    suspend fun loadHistory(userId: Long): List<Pair<ChatMessage, Instant>>

    // returns how many messages were deleted
    suspend fun deleteOldest(userId: Long, count: Int): Int

    suspend fun clearHistory(userId: Long): Boolean
}
