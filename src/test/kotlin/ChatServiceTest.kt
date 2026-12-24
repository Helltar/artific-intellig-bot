import FakeOpenAiClient.Companion.answer
import FakeOpenAiClient.Companion.error
import FakeOpenAiClient.FakeResponse
import com.helltar.aibot.chat.ChatMessage
import com.helltar.aibot.openai.ApiConfig.ChatRole
import com.helltar.aibot.openai.ApiConfig.ReasoningEffort
import com.helltar.aibot.openai.service.ChatRequest
import com.helltar.aibot.openai.service.ChatService
import io.ktor.client.plugins.*
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import java.util.*
import kotlin.test.*

class ChatServiceTest {

    private companion object {
        const val USER_ID = 1234567890L

        val REQUEST =
            ChatRequest(
                userId = USER_ID,
                instructions = "you are a bot",
                history = listOf(ChatMessage(ChatRole.USER, "hello"), ChatMessage(ChatRole.ASSISTANT, "hi")),
                question = "how are you?",
                context = "# Context"
            )
    }

    private fun ask(client: FakeOpenAiClient, request: ChatRequest = REQUEST, effort: String = "low") =
        runBlocking { ChatService(client).answer("gpt-test", effort, request) }

    private fun JsonObject.string(key: String) = get(key)?.jsonPrimitive?.content

    @Test
    fun `the static prompt goes first and the context last, so the dialog between them is served from the cache`() {
        val client = FakeOpenAiClient(answer("Hi!"))

        assertEquals("Hi!", ask(client).text)

        assertEquals("/v1/responses", client.requests.single().first)
        assertEquals(
            listOf("developer" to "you are a bot", "user" to "hello", "assistant" to "hi", "user" to "how are you?", "developer" to "# Context"),
            client.lastInput
        )
        assertNull(client.lastRequest["instructions"], "since gpt-6.2 the api puts the field after the input and never caches it")
        assertEquals("false", client.lastRequest.string("store"))
        assertNotNull(client.lastRequest["max_output_tokens"])
    }

    @Test
    fun `a photo goes along with its question`() {
        val client = FakeOpenAiClient(answer("A cat."))
        val photo = "jpeg bytes".toByteArray()

        ask(client, REQUEST.copy(question = "what is this?", photo = photo))

        val question = client.lastRequest["input"]!!.jsonArray[3].jsonObject
        val (text, image) = question["content"]!!.jsonArray.map { it.jsonObject }

        assertEquals("user", question.string("role"))
        assertEquals("input_text" to "what is this?", text.string("type") to text.string("text"))
        assertEquals("input_image", image.string("type"))
        assertEquals("data:image/jpeg;base64,${Base64.getEncoder().encodeToString(photo)}", image.string("image_url"))
    }

    @Test
    fun `the user is identified by a hash, a stable one of their own`() {
        val client = FakeOpenAiClient(answer("ok"))

        ask(client)
        ask(client)
        ask(client, REQUEST.copy(userId = USER_ID + 1))

        val identifiers = client.requests.map { assertNotNull(it.second.string("safety_identifier")) }

        assertEquals(identifiers[0], identifiers[1])
        assertNotEquals(identifiers[0], identifiers[2])
        assertFalse(identifiers[0].contains(USER_ID.toString()), "the telegram id must not be sent as is")
        assertTrue(identifiers[0].length <= 64, "safety_identifier is limited to 64 characters")
        assertTrue(client.requests.none { "prompt_cache_key" in it.second }, "a key per user keeps them from sharing the cached prompt")
    }

    @Test
    fun `the reasoning effort is sent unless it is left to the model`() {
        val client = FakeOpenAiClient(answer("ok"))

        ask(client, effort = "high")
        assertEquals("high", client.lastRequest["reasoning"]!!.jsonObject.string("effort"))

        ask(client, effort = ReasoningEffort.MODEL_DEFAULT)
        assertNull(client.lastRequest["reasoning"])
    }

    @Test
    fun `an effort the model does not take is left to the model`() {
        val client = FakeOpenAiClient(error(HttpStatusCode.BadRequest, "Unsupported value: 'none'", "reasoning.effort"), answer("ok"))

        assertEquals("ok", ask(client, effort = "none").text)
        assertEquals(2, client.requests.size)
        assertNull(client.lastRequest["reasoning"])
    }

    @Test
    fun `any other bad request is not repeated`() {
        val client = FakeOpenAiClient(error(HttpStatusCode.BadRequest, "no such model", "model"))

        assertFailsWith<ClientRequestException> { ask(client) }
        assertEquals(1, client.requests.size)
    }

    @Test
    fun `the usage is returned, the history is trimmed by its input tokens`() {
        assertEquals(1200, ask(FakeOpenAiClient(answer("ok", inputTokens = 1200))).usage?.inputTokens)
        assertEquals("you are a bot".length + "hello".length + "hi".length + "how are you?".length + "# Context".length, REQUEST.textLength)
    }

    @Test
    fun `a response without text fails with the reason instead of an empty answer`() {
        val incomplete = """
            {
              "model": "gpt-test",
              "status": "incomplete",
              "incomplete_details": { "reason": "max_output_tokens" },
              "output": [ { "type": "reasoning", "summary": [] } ]
            }
        """

        val error = assertFailsWith<IllegalStateException> { ask(FakeOpenAiClient(FakeResponse(incomplete))) }
        assertTrue(error.message!!.contains("max_output_tokens"), "the reason must get to the log")
    }

    @Test
    fun `transient errors are retried, twice at most`() {
        val recovering = FakeOpenAiClient(error(HttpStatusCode.TooManyRequests), error(HttpStatusCode.InternalServerError), answer("ok"))
        assertEquals("ok", ask(recovering).text)
        assertEquals(3, recovering.requests.size)

        val down = FakeOpenAiClient(error(HttpStatusCode.ServiceUnavailable))
        assertFailsWith<ServerResponseException> { ask(down) }
        assertEquals(3, down.requests.size)
    }

    @Test
    fun `an error that asks to wait for long is not waited out`() {
        val limited = FakeOpenAiClient(FakeResponse("{}", HttpStatusCode.TooManyRequests, mapOf(HttpHeaders.RetryAfter to "3600")))

        assertFailsWith<ClientRequestException> { ask(limited) }
        assertEquals(1, limited.requests.size)
    }
}
