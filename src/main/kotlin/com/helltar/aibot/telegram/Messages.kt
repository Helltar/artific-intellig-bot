package com.helltar.aibot.telegram

import org.telegram.telegrambots.meta.api.objects.message.Message
import org.telegram.telegrambots.meta.api.objects.photo.PhotoSize

/**
 * The message this one replies to.
 *
 * In a forum topic every message that replies to nothing still carries the service message that opened the
 * topic as its `reply_to_message`. Nobody replied to that one, so `replyToMessage` is never to be read directly.
 */
val Message.repliedMessage: Message?
    get() = replyToMessage?.takeUnless { it.forumTopicCreated != null || (it.isTopicMessage() && it.messageId == it.messageThreadId) }

/**
 * Who wrote the message. An anonymous admin writes on behalf of the group and a channel owner on behalf of the
 * channel: `from` is then a stand-in account shared by everyone who does so, in every group.
 */
val Message.authorId: Long
    get() = senderChat?.id ?: from.id

val Message.authorName: String
    get() = senderChat?.title ?: from.firstName

val Message.authorUsername: String?
    get() = if (senderChat != null) senderChat.userName else from.userName

// an anonymous admin writes as the group itself, anything else is somebody's channel
val Message.isWrittenAsChannel: Boolean
    get() = senderChat != null && senderChat.id != chatId

// the stand-in accounts of anonymous admins and channels are bots by their flag
val Message.isWrittenByBot: Boolean
    get() = senderChat == null && from?.isBot == true

fun Message.isWrittenBy(botUsername: String): Boolean =
    from?.userName.equals(botUsername, ignoreCase = true)

/** The largest of the sizes telegram keeps of the photo that is not over [limitBytes]. */
fun Message.photoWithin(limitBytes: Int): PhotoSize? =
    photo.orEmpty()
        .filter { (it.fileSize ?: 0) <= limitBytes }
        .maxByOrNull { it.width * it.height }
