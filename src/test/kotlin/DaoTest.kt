import com.helltar.aibot.chat.ChatMessage
import com.helltar.aibot.chat.DialogId
import com.helltar.aibot.database.dao.*
import com.helltar.aibot.database.utcNow
import com.helltar.aibot.openai.ApiConfig.ChatRole
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.*
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.*

class DaoTest {

    private companion object {
        val database by lazy {
            TestPostgres.current.run {
                createDatabase("dao_db")
                initBot("dao_db")
            }
        }

        /* the daos and their caches are shared, so every test takes ids of its own */
        val nextId = AtomicLong(1_000)
    }

    private val id = nextId.addAndGet(10)

    @BeforeTest
    fun connect() {
        TestPostgres.assumeDocker()
        TransactionManager.defaultDatabase = database // the daos run in the default database
    }

    private fun messages(vararg texts: String) = texts.map { ChatMessage(ChatRole.USER, it) }

    private suspend fun texts(dialog: DialogId) = chatHistoryDao.load(dialog).map { it.message.content }

    @Test
    fun `every chat has a history of its own`() = runBlocking {
        val inGroup = DialogId(-id, id)
        val inPrivate = DialogId(id, id)
        val ofAnother = DialogId(-id, id + 1)

        chatHistoryDao.insert(inGroup, messages("g0", "g1", "g2", "g3"))
        chatHistoryDao.insert(inPrivate, messages("private"))
        chatHistoryDao.insert(ofAnother, messages("another"))

        assertEquals(3, chatHistoryDao.deleteOldest(inGroup, 3))
        assertEquals(listOf("g3"), texts(inGroup))

        assertTrue(chatHistoryDao.clear(inGroup))
        assertFalse(chatHistoryDao.clear(inGroup), "there is nothing left to clear")
        assertEquals(listOf("private"), texts(inPrivate))
        assertEquals(listOf("another"), texts(ofAnother))
    }

    @Test
    fun `the slow mode counts an hour from the first request`() = runBlocking {
        val start = utcNow().truncatedTo(ChronoUnit.SECONDS) // postgres keeps microseconds only

        assertNull(slowmodeDao.take(id, limit = 2, now = start))
        assertNull(slowmodeDao.take(id, limit = 2, now = start.plusMinutes(50)))
        assertEquals(Duration.ofMinutes(5), slowmodeDao.take(id, limit = 2, now = start.plusMinutes(55)))

        assertNull(slowmodeDao.take(id, limit = 2, now = start.plusMinutes(60)), "requests spread over the hour must not move its end")
        assertNull(slowmodeDao.take(id, limit = 2, now = start.plusMinutes(61)))
        assertNotNull(slowmodeDao.take(id, limit = 2, now = start.plusMinutes(62)))
        assertNull(slowmodeDao.take(id + 1, limit = 2, now = start), "the limit is per user")
    }

    @Test
    fun `a limit of zero saved by an earlier version lets one request through`() = runBlocking {
        configurationsDao.updateSlowmodeMaxUsageCount(0)
        assertEquals(1, configurationsDao.slowmodeMaxUsageCount())
        configurationsDao.updateSlowmodeMaxUsageCount(10)
    }

    @Test
    fun `requests at once do not get over the slow mode`() = runBlocking {
        val waits = (1..20).map { async { slowmodeDao.take(id, limit = 5) } }.awaitAll()
        assertEquals(5, waits.count { it == null })
    }

    @Test
    fun `a setting is inserted and then updated`() = runBlocking {
        configurationsDao.updateChatModel("model-a")
        configurationsDao.updateChatModel("model-b")
        assertEquals("model-b", configurationsDao.chatModel())
        assertEquals("model-b", ConfigurationsDao().chatModel(), "a new dao has nothing cached, it must read the same from the database")
    }

    @Test
    fun `the startup creates the owner and the commands, and keeps what an admin changed`() = runBlocking {
        assertTrue(sudoersDao.isAdmin(TestPostgres.CREATOR_ID))
        assertFalse(commandsDao.isDisabled("chat"))

        assertTrue(commandsDao.changeState("imgen", true))
        TestPostgres.current.initBot("dao_db") // a restart
        TransactionManager.defaultDatabase = database

        assertEquals(1, sudoersDao.list().count { it.userId == TestPostgres.CREATOR_ID })
        assertTrue(CommandsDao().isDisabled("imgen"), "a new dao has nothing cached, the state must come from the database")
        assertTrue(commandsDao.changeState("imgen", false))
        assertFalse(commandsDao.isDisabled("imgen"))
        assertFalse(commandsDao.changeState("no-such-command", true))
        assertFalse(commandsDao.isDisabled("no-such-command"))
    }

    @Test
    fun `the admin check follows adds and removes`() = runBlocking {
        assertFalse(sudoersDao.isAdmin(id))

        assertTrue(sudoersDao.add(id, "admin"))
        assertFalse(sudoersDao.add(id, "admin"), "a second add must report nothing inserted")
        assertTrue(sudoersDao.isAdmin(id))

        assertTrue(sudoersDao.remove(id))
        assertFalse(sudoersDao.isAdmin(id))
    }

    @Test
    fun `the ban check follows bans and unbans`() = runBlocking {
        assertFalse(banlistDao.isBanned(id))

        assertTrue(banlistDao.ban(id, "spammer", "Spam", "spam"))
        assertTrue(banlistDao.isBanned(id))
        assertEquals("spam", banlistDao.reason(id))

        assertTrue(banlistDao.unban(id))
        assertFalse(banlistDao.isBanned(id))
        assertNull(banlistDao.reason(id))
    }

    @Test
    fun `the allowlist check follows adds and removes`() = runBlocking {
        val chatId = -id

        assertFalse(chatAllowlistDao.contains(chatId))

        assertTrue(chatAllowlistDao.add(chatId, "chat"))
        assertFalse(chatAllowlistDao.add(chatId, "chat"))
        assertTrue(chatAllowlistDao.contains(chatId))

        assertTrue(chatAllowlistDao.remove(chatId))
        assertFalse(chatAllowlistDao.contains(chatId))
    }

    @Test
    fun `free text is cut to its column instead of failing the insert`() = runBlocking {
        assertTrue(banlistDao.ban(id, null, "Spam", "😀".repeat(300)))
        val reason = assertNotNull(banlistDao.reason(id))
        assertEquals(150, reason.codePointCount(0, reason.length))

        assertTrue(sudoersDao.add(id, "u".repeat(100)))
        assertEquals(32, sudoersDao.list().first { it.userId == id }.username?.length)
    }

    @Test
    fun `a timestamp reads back as the same instant in any time zone`() = runBlocking {
        assertTrue(banlistDao.ban(id, null, "Tester", null))

        val bannedAt = banlistDao.list().first { it.userId == id }.bannedAt
        assertTrue(Duration.between(bannedAt, Instant.now()).abs() < Duration.ofMinutes(1))

        val default = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of("Pacific/Kiritimati"))) // utc+14
            assertEquals(bannedAt, banlistDao.list().first { it.userId == id }.bannedAt)
        } finally {
            TimeZone.setDefault(default)
        }
    }
}
