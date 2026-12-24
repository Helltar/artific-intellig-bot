import com.helltar.aibot.chat.*
import com.helltar.aibot.openai.ApiConfig.ChatRole
import kotlinx.coroutines.runBlocking
import java.time.Instant
import kotlin.test.*

private class FakeChatHistoryStorage : ChatHistoryStorage {

    val stored = mutableListOf<ChatMessage>()
    var deleteCalls = 0

    override suspend fun insert(dialog: DialogId, messages: List<ChatMessage>) {
        stored += messages
    }

    override suspend fun load(dialog: DialogId): List<StoredMessage> =
        stored.map { StoredMessage(it, Instant.now()) }

    override suspend fun deleteOldest(dialog: DialogId, count: Int): Int {
        deleteCalls++
        stored.subList(0, count).clear()
        return count
    }

    override suspend fun clear(dialog: DialogId): Boolean =
        stored.isNotEmpty().also { stored.clear() }
}

class ChatHistoryTest {

    private val dialog = DialogId(-1, 1)
    private val storage = FakeChatHistoryStorage()
    private val history = ChatHistory(storage)

    private suspend fun fill(exchanges: Int, length: Int) =
        repeat(exchanges) { history.saveExchange(dialog, "q$it".padEnd(length, 'q'), "a$it".padEnd(length, 'a')) }

    private fun chars() = storage.stored.sumOf { it.content.length }

    @Test
    fun `an exchange is a question and its answer`() = runBlocking {
        history.saveExchange(dialog, "one", "reply")
        assertEquals(listOf(ChatMessage(ChatRole.USER, "one"), ChatMessage(ChatRole.ASSISTANT, "reply")), history.messages(dialog))
    }

    @Test
    fun `a history within the token budget is not trimmed`() = runBlocking {
        fill(exchanges = 3, length = 10_000)
        history.fitTokenBudget(dialog, requestTokens = 20_000, requestChars = 61_000)

        assertEquals(6, storage.stored.size)
        assertEquals(0, storage.deleteCalls)
    }

    @Test
    fun `a history over the token budget is cut to about a half at once`() = runBlocking {
        fill(exchanges = 10, length = 2_000)

        /* 1 token per char: 40k tokens, over the 32k budget */
        history.fitTokenBudget(dialog, requestTokens = chars(), requestChars = chars())

        assertTrue(chars() in 12_001..16_000, "the history must be cut to half of the budget and not much further, left ${chars()}")
        assertEquals(ChatRole.USER, storage.stored.first().role, "an answer must not become the first message")
        assertTrue(storage.stored.last().content.startsWith("a9"), "the latest messages must be kept")
        assertEquals(1, storage.deleteCalls, "the whole cut must be one delete")
    }

    @Test
    fun `the cut follows the tokens per character of the request`() = runBlocking {
        fill(exchanges = 10, length = 1_000)

        /* 2 tokens per char, as in a dense language: 16k tokens is only 8000 chars of history */
        history.fitTokenBudget(dialog, requestTokens = 40_000, requestChars = 20_000)

        assertEquals(8_000, chars())
    }

    @Test
    fun `a single question over the budget goes along with its answer`() = runBlocking {
        history.saveExchange(dialog, "u".repeat(40_000), "a".repeat(100))
        history.fitTokenBudget(dialog, requestTokens = 40_100, requestChars = 40_100)

        assertTrue(storage.stored.isEmpty())
    }
}
