import FakeOpenAiClient.Companion.answer
import FakeOpenAiClient.Companion.error
import FakeOpenAiClient.FakeResponse
import FakeTelegram.Companion.BOT
import FakeTelegram.Companion.CREATOR_ID
import FakeTelegram.Companion.badMarkup
import FakeTelegram.Companion.floodLimit
import FakeTelegram.Companion.group
import FakeTelegram.Companion.message
import FakeTelegram.Companion.privateChat
import FakeTelegram.Companion.user
import com.helltar.aibot.chat.DialogId
import com.helltar.aibot.command.*
import com.helltar.aibot.command.admin.moderation.BanUser
import com.helltar.aibot.command.admin.moderation.Banlist
import com.helltar.aibot.command.admin.sudoers.AdminList
import com.helltar.aibot.command.chat.Chat
import com.helltar.aibot.command.chat.ChatCtx
import com.helltar.aibot.command.general.MyId
import com.helltar.aibot.command.media.ImageGen
import com.helltar.aibot.database.dao.*
import io.ktor.http.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import org.telegram.telegrambots.meta.api.objects.chat.Chat as TelegramChat
import org.telegram.telegrambots.meta.api.objects.forum.ForumTopicCreated
import org.telegram.telegrambots.meta.api.objects.message.Message
import org.telegram.telegrambots.meta.api.objects.photo.PhotoSize
import java.util.*
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.*
import kotlin.time.Duration.Companion.seconds

/* The commands from a telegram message to what the bot sends back, with a real database behind them. */
class CommandsTest {

    private companion object {
        val AI = CommandOptions(Access.MEMBER, isAi = true)
        val ADMIN = CommandOptions(Access.ADMIN)

        val database by lazy {
            TestPostgres.current.run {
                createDatabase("commands_db")
                initBot("commands_db")
            }
        }

        /* the daos and their caches are shared, so every test takes ids of its own */
        val nextId = AtomicLong(1_000_000)
    }

    private val userId = nextId.addAndGet(10)
    private val member = user(userId, username = "member$userId")
    private val chat = group(-userId)
    private val telegram = FakeTelegram()
    private val executor = CommandExecutor(CREATOR_ID)

    @BeforeTest
    fun connect() {
        TestPostgres.assumeDocker()
        TransactionManager.defaultDatabase = database // the daos run in the default database
        runBlocking { chatAllowlistDao.add(chat.id, "test") }
    }

    private fun run(message: Message, options: CommandOptions, openAi: FakeOpenAiClient = FakeOpenAiClient(answer("ok")), command: (BotCommandContext) -> BotCommand) {
        executor.execute(command(telegram.context(message, openAi)), options)
        runBlocking { executor.awaitRunning(20.seconds) }
    }

    private fun history(chatId: Long = chat.id) =
        runBlocking { chatHistoryDao.load(DialogId(chatId, userId)).map { it.message.content } }

    // access

    @Test
    fun `a member is answered in a chat of the allowlist only`() {
        run(message(member, chat, "/chat hi"), AI, command = ::Chat)
        run(message(member, group(-userId - 1), "/chat hi"), AI, command = ::Chat)
        run(message(member, privateChat(userId), "/chat hi"), AI, command = ::Chat)

        assertEquals("ok", telegram.sent[0].text)
        assertContains(telegram.sent[1].text, "not available in this chat")
        assertContains(telegram.sent[2].text, "not available in this chat")
    }

    @Test
    fun `the admin commands are for the admins, without a word to the others`() {
        run(message(member, chat, "/banlist"), ADMIN, command = ::Banlist)
        assertTrue(telegram.sent.isEmpty())

        runBlocking { sudoersDao.add(userId, null) }
        run(message(member, chat, "/banlist"), ADMIN, command = ::Banlist)
        assertEquals(1, telegram.sent.size)

        run(message(member, chat, "/addadmin"), CommandOptions(Access.OWNER), command = ::MyId)
        assertEquals(1, telegram.sent.size, "an admin is not the owner")

        run(message(user(CREATOR_ID), chat, "/addadmin"), CommandOptions(Access.OWNER), command = ::MyId)
        assertEquals(2, telegram.sent.size)
    }

    @Test
    fun `a private command stays silent in a group`() {
        run(message(user(CREATOR_ID), chat, "/sudoers"), CommandOptions(Access.ADMIN, privateChatOnly = true), command = ::AdminList)
        assertTrue(telegram.sent.isEmpty())
    }

    @Test
    fun `a banned user hears it once a minute, with the reason as text`() {
        runBlocking { banlistDao.ban(userId, null, "Spam", "<b>ads") }
        val openAi = FakeOpenAiClient(answer("ok"))

        repeat(5) { run(message(member, chat, "/chat hi"), AI, openAi, ::Chat) }

        assertContains(telegram.sent.single().text, "&lt;b&gt;ads")
        assertTrue(openAi.requests.isEmpty())
    }

    @Test
    fun `a channel is not a way around a ban, an anonymous admin is answered`() {
        val asChannel = message(member, chat, "/chat hi").apply { senderChat = TelegramChat.builder().id(-userId - 5).type("channel").title("Mine").build() }
        val asGroup = message(member, chat, "/chat hi").apply { senderChat = chat }

        run(asChannel, AI, command = ::Chat)
        run(asGroup, AI, command = ::Chat)

        assertContains(telegram.sent[0].text, "your own account")
        assertEquals("ok", telegram.sent[1].text)
        assertEquals(2, runBlocking { chatHistoryDao.load(DialogId(chat.id, chat.id)) }.size, "the history belongs to the group, not to the account behind all anonymous admins")
    }

    @Test
    fun `a request over the limit is refused, a wrong one does not count`() {
        runBlocking { configurationsDao.updateSlowmodeMaxUsageCount(10) }
        val openAi = FakeOpenAiClient(answer("ok"))

        run(message(member, chat, "/chat"), AI, openAi, ::Chat)
        run(message(member, chat, "/imgen"), AI, openAi, ::ImageGen)
        run(message(member, chat, "/chat " + "x".repeat(4001)), AI, openAi, ::Chat)
        assertEquals(3, telegram.sent.size, "each problem is a refusal of its own")
        assertTrue(openAi.requests.isEmpty())

        repeat(12) { run(message(member, chat, "/chat hi"), AI, openAi, ::Chat) }
        assertContains(telegram.sent.last().text, "Slow mode")
        assertEquals(10, openAi.requests.size)
    }

    @Test
    fun `a disabled command is refused to the members`() {
        runBlocking { commandsDao.changeState("imgen", true) }

        try {
            run(message(member, chat, "/imgen a cat"), AI, command = ::ImageGen)
            assertContains(telegram.sent.single().text, "temporarily disabled")
        } finally {
            runBlocking { commandsDao.changeState("imgen", false) }
        }
    }

    @Test
    fun `a second run waits for the first one, and is told so once`() {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()

        class Slow(context: BotCommandContext) : BotCommand(context) {
            override fun commandName() = "slow"
            override suspend fun run() {
                started.complete(Unit)
                finish.await()
                reply("done")
            }
        }

        fun start() = executor.execute(Slow(telegram.context(message(member, chat, "/slow"))), CommandOptions(Access.ANYONE, isAi = true))

        runBlocking {
            start()
            started.await()
            repeat(5) { start() }
            waitUntil { telegram.sent.isNotEmpty() }
            finish.complete(Unit)
            executor.awaitRunning(20.seconds)
        }

        assertEquals(listOf(true, false), telegram.sent.map { "wait for your previous" in it.text })
    }

    // chat

    @Test
    fun `an exchange is saved for this chat only`() {
        run(message(member, chat, "/chat hi"), AI, FakeOpenAiClient(answer("<b>hello</b>")), ::Chat)

        assertEquals(listOf("hi", "<b>hello</b>"), history())
        assertTrue(history(chatId = userId).isEmpty())
    }

    @Test
    fun `a failed question is not saved, the next one goes without it`() {
        run(message(member, chat, "/chat bad"), AI, FakeOpenAiClient(error(HttpStatusCode.BadRequest, "invalid prompt")), ::Chat)
        assertContains(telegram.sent.single().text, "Something went wrong")
        assertTrue(history().isEmpty())

        val openAi = FakeOpenAiClient(answer("ok"))
        run(message(member, chat, "/chat good"), AI, openAi, ::Chat)
        assertFalse(openAi.lastInput.any { it.second == "bad" })
    }

    @Test
    fun `the dialog goes on with the history, the photo and the context in their places`() {
        run(message(member, chat, "/chat first"), AI, FakeOpenAiClient(answer("one")), ::Chat)

        val withPhoto = message(user(5), chat).apply { photo = listOf(PhotoSize.builder().fileId("cat").fileUniqueId("c").width(9).height(9).fileSize(9).build()) }
        val openAi = FakeOpenAiClient(answer("a cat"))
        run(message(member, chat, "/chat who is it", withPhoto), AI, openAi, ::Chat)

        assertEquals(listOf("developer", "user", "assistant", "user", "developer"), openAi.lastInput.map { it.first })
        assertEquals(listOf("first", "one", "who is it"), openAi.lastInput.subList(1, 4).map { it.second })
        assertContains(openAi.lastRequest.toString(), Base64.getEncoder().encodeToString("content of cat".toByteArray()))
        assertEquals(listOf("first", "one", "who is it", "a cat"), history(), "the picture itself is not kept")
    }

    @Test
    fun `an answer telegram cannot parse arrives as plain text`() {
        telegram.failures += badMarkup()
        run(message(member, chat, "/chat hi"), AI, FakeOpenAiClient(answer("<b>Title</b> a &lt; b")), ::Chat)

        val sent = telegram.sent.single()
        assertEquals("Title a < b", sent.text)
        assertNull(sent.parseMode)
    }

    @Test
    fun `an answer over the message limit arrives in parts, each a reply to the one before`() {
        run(message(member, chat, "/chat hi"), AI, FakeOpenAiClient(answer("<pre>" + "line of code\n".repeat(700) + "</pre>")), ::Chat)

        assertEquals(3, telegram.sent.size)
        assertTrue(telegram.sent.all { it.text.length <= 4096 && it.text.startsWith("<pre>") && it.text.endsWith("</pre>") })
        assertEquals(3, telegram.sent.map { it.replyTo }.distinct().size)
    }

    @Test
    fun `a paid answer waits out the flood limit`() {
        telegram.failures += floodLimit(seconds = 1)
        run(message(member, chat, "/chat hi"), AI, command = ::Chat)

        assertEquals("ok", telegram.sent.single().text)
        assertEquals(2, history().size)
    }

    @Test
    fun `an answer of markup alone is shown as it is`() {
        run(message(member, chat, "/chat hi"), AI, FakeOpenAiClient(answer("<div></div>")), ::Chat)
        assertEquals("&lt;div&gt;&lt;/div&gt;", telegram.sent.single().text)
    }

    // images

    @Test
    fun `any prompt fits into the caption of its image`() {
        val image = FakeResponse("""{ "data": [ { "b64_json": "${Base64.getEncoder().encodeToString("jpeg".toByteArray())}" } ] }""")
        val prompt = "a cat <3 & <b>dog " + "x".repeat(3000)

        run(message(member, chat, "/imgen $prompt"), AI, FakeOpenAiClient(image), ::ImageGen)

        val photo = telegram.photos.single()
        assertNull(photo.parseMode, "the prompt is text, not markup")
        assertTrue(photo.caption.startsWith("a cat <3 & <b>dog") && photo.caption.length == 1024)
        assertTrue(telegram.sent.isEmpty())
    }

    // moderation

    @Test
    fun `a ban without a reply in a forum topic bans nobody`() {
        runBlocking { sudoersDao.add(userId, null) }
        val opened = message(user(userId + 1), chat).apply { forumTopicCreated = ForumTopicCreated.builder().name("Topic").iconColor(1).build() }

        run(message(member, chat, "/ban", opened), ADMIN, command = ::BanUser)

        assertContains(telegram.sent.single().text, "Reply to a message")
        assertFalse(runBlocking { banlistDao.isBanned(userId + 1) })
    }

    @Test
    fun `an admin cannot be banned, since the bans do not reach the admins`() {
        run(message(user(CREATOR_ID), chat, "/ban", message(user(CREATOR_ID), chat, "hi")), ADMIN, command = ::BanUser)
        assertContains(telegram.sent.single().text, "can't be banned")
    }

    @Test
    fun `a name with markup does not break the ban list`() {
        runBlocking { sudoersDao.add(userId, null) }

        run(message(member, chat, "/ban for <this>`", message(user(userId + 1, firstName = "<3 `Bob"), chat, "spam")), ADMIN, command = ::BanUser)
        run(message(member, chat, "/banlist"), ADMIN, command = ::Banlist)

        val list = telegram.sent.last().text
        assertContains(list, "&lt;3 `Bob</b> <i>")
        assertContains(list, "for &lt;this&gt;")
    }

    @Test
    fun `an admin sees the context of a user in this chat, not from elsewhere`() {
        run(message(member, chat, "/chat <secret> of the group"), AI, command = ::Chat)
        val admin = user(CREATOR_ID)
        val members = CommandOptions(Access.MEMBER)

        run(message(admin, chat, "/chatctx", message(member, chat, "hi")), members, command = ::ChatCtx)
        run(message(admin, group(-userId - 1), "/chatctx", message(member, chat, "hi")), members, command = ::ChatCtx)

        assertContains(telegram.sent[1].text, "&lt;secret&gt; of the group")
        assertContains(telegram.sent[2].text, "No context yet")
    }

    private suspend fun waitUntil(condition: () -> Boolean) =
        kotlinx.coroutines.withTimeout(10.seconds) { while (!condition()) kotlinx.coroutines.delay(10) }
}
