import com.helltar.aibot.bot.TolerantGetUpdates
import org.telegram.telegrambots.meta.exceptions.TelegramApiRequestException
import tools.jackson.databind.json.JsonMapper
import kotlin.test.*

class TolerantGetUpdatesTest {

    private companion object {
        /* an expandable quote as bot api 10.5 sends it; the library of 10.4 fails on it for want of `text` */
        const val UNREADABLE = """"rich_message":{"blocks":[{"type":"expandable_blockquote","blocks":[{"type":"paragraph","text":"hi"}]}]}"""
    }

    private fun update(id: Int, content: String) =
        """{"update_id":$id,"message":{"message_id":$id,"date":1,"chat":{"id":-100,"type":"supergroup","title":"g"},"from":{"id":5,"is_bot":false,"first_name":"A"},$content}}"""

    @Test
    fun `an unreadable update does not take the others with it, and the offset moves past it`() {
        val answer = """{"ok":true,"result":[${update(1, "\"text\":\"one\"")},${update(2, UNREADABLE)},${update(3, "\"text\":\"three\"")},${update(4, UNREADABLE)}]}"""

        val updates = TolerantGetUpdates(0).deserializeResponse(answer)

        assertEquals(listOf(1, 2, 3, 4), updates.map { it.updateId }, "the next offset is taken from the last id")
        assertEquals(listOf("one", null, "three", null), updates.map { it.message?.text })
        assertFalse(updates[1].hasMessage())
    }

    @Test
    fun `an error of telegram is still an error`() {
        assertFailsWith<TelegramApiRequestException> {
            TolerantGetUpdates(0).deserializeResponse("""{"ok":false,"error_code":409,"description":"Conflict"}""")
        }
    }

    @Test
    fun `the request asks for the messages after the last update`() {
        val request = JsonMapper().readTree(JsonMapper().writeValueAsString(TolerantGetUpdates(41)))

        assertEquals(42, request.path("offset").asInt())
        assertEquals(50, request.path("timeout").asInt())
        assertEquals("message", request.path("allowed_updates").path(0).asString())
    }
}
