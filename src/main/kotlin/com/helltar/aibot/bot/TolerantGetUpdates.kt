package com.helltar.aibot.bot

import io.github.oshai.kotlinlogging.KotlinLogging
import org.telegram.telegrambots.meta.api.methods.updates.GetUpdates
import org.telegram.telegrambots.meta.api.objects.Update
import org.telegram.telegrambots.meta.exceptions.TelegramApiRequestException
import tools.jackson.core.JacksonException

/**
 * A `getUpdates` request that survives an update the library cannot read.
 *
 * The Bot API moves ahead of the library, and a field it dropped may still be required there: since 10.5 an
 * expandable quote of a rich message fails to parse in telegrambots 10.4. The library reads a batch as a
 * whole, so one such message, or a reply to it, fails the batch; the offset then never moves, telegram
 * sends the same batch again, and the bot stays deaf until the update expires a day later.
 *
 * Here a batch that cannot be read as a whole is read one update at a time. An unreadable update is
 * replaced by an empty one with the same id: nothing handles it, but the offset moves past it.
 */
class TolerantGetUpdates(lastReceivedUpdate: Int) : GetUpdates() {

    private companion object {
        const val UPDATES_LIMIT = 100
        const val POLLING_TIMEOUT_SECONDS = 50
        val log = KotlinLogging.logger {}
    }

    init {
        offset = lastReceivedUpdate + 1
        limit = UPDATES_LIMIT
        timeout = POLLING_TIMEOUT_SECONDS
        allowedUpdates = listOf("message") // the only kind the bot handles
    }

    override fun deserializeResponse(answer: String): ArrayList<Update> =
        try {
            super.deserializeResponse(answer)
        } catch (e: TelegramApiRequestException) {
            readOneByOne(answer) ?: throw e
        }

    // null when the answer is not a batch of updates at all, but an error for example
    private fun readOneByOne(answer: String): ArrayList<Update>? {
        val batch =
            try {
                JSON_MAPPER.readTree(answer).path("result").takeIf { it.isArray } ?: return null
            } catch (_: JacksonException) {
                return null
            }

        return batch.mapTo(ArrayList()) { json ->
            try {
                JSON_MAPPER.treeToValue(json, Update::class.java)
            } catch (e: JacksonException) {
                val id = json.path("update_id").asInt()
                log.warn { "update $id cannot be read, skipping it: ${e.originalMessage}" }
                Update().apply { updateId = id }
            }
        }
    }
}
