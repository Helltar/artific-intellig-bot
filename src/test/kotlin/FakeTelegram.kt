import com.annimon.tgbotsmodule.commands.context.MessageContext
import com.annimon.tgbotsmodule.services.CommonAbsSender
import com.helltar.aibot.BotConfig
import com.helltar.aibot.BotServices
import com.helltar.aibot.chat.SystemPrompt
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.openai.OpenAiClient
import org.telegram.telegrambots.meta.api.methods.GetFile
import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod
import org.telegram.telegrambots.meta.api.methods.send.SendMessage
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto
import org.telegram.telegrambots.meta.api.objects.ApiResponse
import org.telegram.telegrambots.meta.api.objects.File
import org.telegram.telegrambots.meta.api.objects.Update
import org.telegram.telegrambots.meta.api.objects.User
import org.telegram.telegrambots.meta.api.objects.chat.Chat
import org.telegram.telegrambots.meta.api.objects.message.Message
import org.telegram.telegrambots.meta.exceptions.TelegramApiException
import org.telegram.telegrambots.meta.exceptions.TelegramApiRequestException
import tools.jackson.databind.json.JsonMapper
import java.io.Serializable
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/* Stands in for the Bot API: remembers what the bot sends, and refuses a send when [failures] has an error for it. */
class FakeTelegram : CommonAbsSender("1:test") {

    companion object {
        const val BOT_USERNAME = "test_bot"
        const val CREATOR_ID = TestPostgres.CREATOR_ID

        val BOT: User = User.builder().id(777).firstName("Bot").userName(BOT_USERNAME).isBot(true).build()

        fun badMarkup() = apiError("""{"ok":false,"error_code":400,"description":"Bad Request: can't parse entities: Unsupported start tag"}""")

        fun floodLimit(seconds: Int) = apiError("""{"ok":false,"error_code":429,"description":"Too Many Requests","parameters":{"retry_after":$seconds}}""")

        private fun apiError(answer: String) =
            TelegramApiRequestException("Error", JsonMapper().readValue(answer, ApiResponse::class.java))

        fun user(id: Long, firstName: String = "User $id", username: String? = null): User =
            User.builder().id(id).firstName(firstName).userName(username).isBot(false).build()

        fun group(id: Long): Chat = Chat.builder().id(id).type("supergroup").title("Group $id").build()

        fun privateChat(userId: Long): Chat = Chat.builder().id(userId).type("private").build()

        fun services(openAi: OpenAiClient) =
            BotServices(
                BotConfig(CREATOR_ID, "1:test", BOT_USERNAME, "sk-test", "localhost", 5432, "db", "user", "password", personalityFile = null),
                SystemPrompt.load(null),
                openAi
            )

        private val nextMessageId = AtomicInteger(1000)

        fun message(from: User, chat: Chat, text: String? = null, replyTo: Message? = null): Message =
            Message.builder().messageId(nextMessageId.incrementAndGet()).from(from).chat(chat).date(1).text(text).replyToMessage(replyTo).build()
    }

    class Sent(val text: String, val parseMode: String?, val replyTo: Int?)

    val sent = CopyOnWriteArrayList<Sent>()
    val photos = CopyOnWriteArrayList<SendPhoto>()
    val failures = ArrayDeque<TelegramApiException?>()

    fun context(message: Message, openAi: OpenAiClient = FakeOpenAiClient(FakeOpenAiClient.answer("ok"))): BotCommandContext {
        val arguments = message.text.orEmpty().let { if (it.startsWith("/")) it.substringAfter(' ', "") else it }
        return BotCommandContext(MessageContext(this, Update().apply { this.message = message }, arguments), services(openAi))
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Serializable, Method : BotApiMethod<T>> execute(method: Method): T =
        when (method) {
            is SendMessage -> {
                failures.removeFirstOrNull()?.let { throw it }
                sent += Sent(method.text, method.parseMode, method.replyParameters?.messageId ?: method.replyToMessageId)
                message(BOT, group(1))
            }

            is GetFile -> File().apply { fileId = method.fileId }
            else -> true
        } as T

    override fun execute(method: SendPhoto): Message {
        failures.removeFirstOrNull()?.let { throw it }
        photos += method
        return message(BOT, group(1))
    }

    override fun downloadFile(file: File): java.io.File =
        java.io.File.createTempFile("photo", ".jpg").apply { writeText("content of ${file.fileId}") }

    override fun handleTelegramApiException(e: TelegramApiException) {
        throw e
    }
}
