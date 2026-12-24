package com.helltar.aibot.database.tables

import com.helltar.aibot.database.utcNow
import org.jetbrains.exposed.v1.core.dao.id.LongIdTable
import org.jetbrains.exposed.v1.javatime.timestampWithTimeZone

/** One row per message of a dialog, a user in a chat, read and trimmed in the order of [id]. */
object ChatMessagesTable : LongIdTable("chat_messages") {

    val userId = long("user_id")
    val role = varchar("role", 30)
    val content = text("content")
    val createdAt = timestampWithTimeZone("created_at").clientDefault { utcNow() }

    // the default is for an image rolled back to 1.2.0, which knows nothing of the column and must still be able to insert
    val chatId = long("chat_id").default(0)

    init {
        // every query takes the messages of one dialog ordered by id
        index("chat_messages_chat_id_user_id_id", false, chatId, userId, id)
    }
}
