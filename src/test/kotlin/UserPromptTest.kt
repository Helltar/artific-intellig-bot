import FakeTelegram.Companion.BOT
import FakeTelegram.Companion.BOT_USERNAME
import FakeTelegram.Companion.group
import FakeTelegram.Companion.message
import FakeTelegram.Companion.user
import com.helltar.aibot.chat.ChatMessage
import com.helltar.aibot.chat.UserPrompt
import com.helltar.aibot.chat.UserPrompt.Problem
import com.helltar.aibot.openai.ApiConfig.ChatRole
import org.telegram.telegrambots.meta.api.objects.TextQuote
import org.telegram.telegrambots.meta.api.objects.forum.ForumTopicCreated
import org.telegram.telegrambots.meta.api.objects.message.Message
import org.telegram.telegrambots.meta.api.objects.photo.PhotoSize
import kotlin.test.*

class UserPromptTest {

    private val chat = group(-1)
    private val alice = user(1)
    private val bob = user(2)

    private fun prompt(question: String, replyTo: Message? = null, quote: String? = null, username: String = BOT_USERNAME): Pair<UserPrompt, Message> {
        val message = message(alice, chat, "/chat $question", replyTo)
        quote?.let { message.quote = TextQuote.builder().text(it).position(0).build() }
        return UserPrompt(message, question, username) to message
    }

    private fun photo(id: String, side: Int, bytes: Int?) =
        PhotoSize.builder().fileId(id).fileUniqueId(id).width(side).height(side).fileSize(bytes).build()

    @Test
    fun `a question of its own`() {
        val (prompt, message) = prompt(" why? ")

        assertNull(prompt.problem)
        assertEquals("why?", prompt.text(emptyList()))
        assertEquals(message.messageId, prompt.answeredMessageId)
    }

    @Test
    fun `nothing to answer`() {
        assertEquals(Problem.EMPTY, prompt("").first.problem)
        assertEquals(Problem.EMPTY, prompt("", message(BOT, chat, "hello")).first.problem)
        assertEquals(Problem.REPLIED_WITHOUT_TEXT, prompt("", message(bob, chat)).first.problem)
        assertEquals(Problem.TOO_LONG, prompt("x".repeat(4001)).first.problem)
    }

    @Test
    fun `a bare command under a message of somebody answers that message`() {
        val replied = message(bob, chat, "what is kotlin?")
        val (prompt, _) = prompt("", replied)

        assertEquals("what is kotlin?", prompt.text(emptyList()))
        assertEquals(replied.messageId, prompt.answeredMessageId)

        val anonymous = message(BOT, chat, "what is kotlin?").apply { senderChat = chat }
        assertEquals(anonymous.messageId, prompt("", anonymous).first.answeredMessageId, "the account behind anonymous admins is a bot")
    }

    @Test
    fun `a question about a message carries that message, or the part picked for the quote`() {
        val replied = message(bob, chat, "first. second.")

        val whole = prompt("translate", replied).first.text(emptyList())
        assertTrue(whole.startsWith("translate") && "first. second." in whole)

        val part = prompt("translate", replied, quote = "second.").first.text(emptyList())
        assertTrue("second." in part && "first." !in part)
    }

    @Test
    fun `an answer of the bot is repeated only when the dialog does not have it`() {
        val replied = message(BOT, chat, "Use a < b, not a > b")
        val history = listOf(ChatMessage(ChatRole.USER, "how?"), ChatMessage(ChatRole.ASSISTANT, "Use <code>a &lt; b</code>,\nnot <code>a &gt; b</code>"))

        assertEquals("why?", prompt("why?", replied).first.text(history))
        assertTrue("Use a < b" in prompt("why?", replied).first.text(emptyList()), "somebody else got that answer")
        assertEquals("why?", prompt("why?", replied, username = "Test_BOT").first.text(history), "a username has no case")
    }

    @Test
    fun `the message that opened a forum topic is not a reply`() {
        val opened = message(bob, chat).apply { forumTopicCreated = ForumTopicCreated.builder().name("Topic").iconColor(1).build() }

        assertEquals(Problem.EMPTY, prompt("", opened).first.problem)
        assertEquals("why?", prompt("why?", opened).first.text(emptyList()))
    }

    @Test
    fun `a photo is taken in the largest size that fits`() {
        val replied = message(bob, chat).apply { photo = listOf(photo("small", 90, 1_000), photo("large", 1280, 900_000), photo("huge", 2560, 3_000_000)) }
        val (prompt, _) = prompt("", replied)

        assertNull(prompt.problem)
        assertEquals("large", prompt.photoFileId)
        assertEquals("What's in this image?", prompt.text(emptyList()))
    }

    @Test
    fun `a photo without a known size does not fail`() {
        val replied = message(bob, chat).apply { photo = listOf(photo("unknown", 90, null)) }
        assertEquals("unknown", prompt("who?", replied).first.photoFileId)
    }
}
