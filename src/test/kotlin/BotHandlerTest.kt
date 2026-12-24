import FakeTelegram.Companion.BOT
import FakeTelegram.Companion.CREATOR_ID
import FakeTelegram.Companion.group
import FakeTelegram.Companion.message
import FakeTelegram.Companion.privateChat
import FakeTelegram.Companion.user
import com.helltar.aibot.bot.ArtificIntelligBotHandler
import com.helltar.aibot.database.dao.chatAllowlistDao
import com.helltar.aibot.database.dao.sudoersDao
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod
import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import org.telegram.telegrambots.meta.api.objects.EntityType
import org.telegram.telegrambots.meta.api.objects.MessageEntity
import org.telegram.telegrambots.meta.api.objects.Update
import org.telegram.telegrambots.meta.api.objects.message.Message
import java.io.Serializable
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.*
import kotlin.time.Duration.Companion.seconds

/* What the real bot does with an update: which command answers it, and to whom. */
class BotHandlerTest {

    private companion object {
        val database by lazy {
            TestPostgres.current.run {
                createDatabase("handler_db")
                initBot("handler_db")
            }
        }

        val ANYONE = listOf("start", "about", "myid")
        val MEMBER = listOf("chat", "imgen", "chatctx", "chatrm")
        val ADMIN = listOf("enable", "disable", "ban", "unban", "banlist", "rmadmin", "sudoers", "chats")
        val OWNER = listOf("addadmin", "slowmode", "chatmodel", "imgmodel", "effort", "addchat")

        val nextId = AtomicLong(5_000_000)
    }

    private class TestBot(val openAi: FakeOpenAiClient) : ArtificIntelligBotHandler(FakeTelegram.services(openAi)) {
        val sent = CopyOnWriteArrayList<String>()

        @Suppress("UNCHECKED_CAST")
        override fun <T : Serializable, Method : BotApiMethod<T>> execute(method: Method): T {
            if (method !is SendMessage) return true as T
            sent += method.text
            return message(BOT, group(1)) as T
        }

        fun handle(message: Message) {
            onUpdate(Update().apply { this.message = message })
        }

        // the answers to one message
        fun answers(message: Message): List<String> {
            sent.clear()
            handle(message)
            runBlocking { awaitRunningCommands(20.seconds) }
            return sent.toList()
        }
    }

    private val bot = TestBot(FakeOpenAiClient(FakeOpenAiClient.answer("ok")))
    private val userId = nextId.addAndGet(10)
    private val member = user(userId)
    private val chat = group(-userId)

    @BeforeTest
    fun connect() {
        TestPostgres.assumeDocker()
        TransactionManager.defaultDatabase = database // the daos run in the default database
        runBlocking { chatAllowlistDao.add(chat.id, "test") }
    }

    private fun answered(from: Long, commands: List<String>) =
        commands.filter { bot.answers(message(user(from), privateChat(from), "/$it")).isNotEmpty() }

    @Test
    fun `every command answers those it is for, and nobody else`() {
        val adminId = userId + 1
        runBlocking { sudoersDao.add(adminId, null) }

        assertEquals(ANYONE, answered(userId, ANYONE + ADMIN + OWNER))
        assertEquals(ANYONE + MEMBER + ADMIN, answered(adminId, ANYONE + MEMBER + ADMIN + OWNER))
        assertEquals(ANYONE + MEMBER + ADMIN + OWNER, answered(CREATOR_ID, ANYONE + MEMBER + ADMIN + OWNER))

        val refusals = MEMBER.map { bot.answers(message(user(userId + 2), privateChat(userId + 2), "/$it")) }
        assertEquals(1, refusals.flatten().size, "outside of the allowlist it is one refusal for all of them")
        assertTrue(bot.openAi.requests.isEmpty())
    }

    @Test
    fun `a stranger does not hear of the admin commands, however fast they repeat them`() {
        repeat(20) { bot.handle(message(member, privateChat(userId), "/ban")) }
        runBlocking { bot.awaitRunningCommands(20.seconds) }
        assertEquals(emptyList(), bot.sent)
    }

    @Test
    fun `a reply to the bot goes on with the dialog without a command`() {
        assertEquals(listOf("ok"), bot.answers(message(member, chat, "why?", replyTo = message(BOT, chat, "because"))))
        assertEquals(emptyList(), bot.answers(message(member, chat, "why?", replyTo = message(user(5), chat, "because"))))
        assertEquals(emptyList(), bot.answers(message(member, chat, "just talking")))
    }

    @Test
    fun `a reply that turns to somebody else is left alone`() {
        fun reply(name: String) =
            message(member, chat, "$name look", replyTo = message(BOT, chat, "because"))
                .apply { entities = listOf(MessageEntity.builder().type(EntityType.MENTION).offset(0).length(name.length).build()) }

        assertEquals(emptyList(), bot.answers(reply("@somebody")))
        assertEquals(listOf("ok"), bot.answers(reply("@Test_Bot")))
    }

    @Test
    fun `nothing is started once the bot is stopping`() {
        bot.stopHandlingUpdates()
        assertEquals(emptyList(), bot.answers(message(member, chat, "/chat hi")))
    }
}
