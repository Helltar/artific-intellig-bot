import com.helltar.aibot.BotConfig
import kotlin.test.*

class ConfigTest {

    private val env =
        mapOf(
            "CREATOR_ID" to "1", "BOT_TOKEN" to "1:secret-token", "BOT_USERNAME" to "@My_Bot", "OPENAI_API_KEY" to "sk-secret",
            "POSTGRESQL_HOST" to "postgres", "DATABASE_NAME" to "db", "DATABASE_USER" to "user", "DATABASE_PASSWORD" to "secret-password"
        )

    @Test
    fun `an environment of an earlier version is enough`() {
        val config = BotConfig.from(env::get)

        assertEquals(5432, config.postgresqlPort)
        assertEquals("My_Bot", config.telegramBotUsername, "the at sign is not a part of the username")
        assertNull(config.personalityFile)
    }

    @Test
    fun `the port can be set, a wrong one is an error`() {
        assertEquals(6432, BotConfig.from((env + ("POSTGRESQL_PORT" to "6432"))::get).postgresqlPort)
        assertFailsWith<IllegalArgumentException> { BotConfig.from((env + ("POSTGRESQL_PORT" to "abc"))::get) }
    }

    @Test
    fun `a missing variable is named`() {
        val error = assertFailsWith<IllegalArgumentException> { BotConfig.from((env - "BOT_TOKEN")::get) }
        assertContains(error.message.orEmpty(), "BOT_TOKEN")
    }

    @Test
    fun `the password is taken as it is`() {
        assertEquals(" pass ", BotConfig.from((env + ("DATABASE_PASSWORD" to " pass "))::get).databasePassword)
        assertFailsWith<IllegalArgumentException> { BotConfig.from((env + ("DATABASE_PASSWORD" to " "))::get) }
    }

    @Test
    fun `the secrets do not get into a log`() {
        assertFalse("secret" in BotConfig.from(env::get).toString())
    }
}
