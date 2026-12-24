import com.helltar.aibot.openai.KtorOpenAiClient.Companion.openAiDefaults
import com.helltar.aibot.openai.OpenAiClient
import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.client.plugins.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.serialization.json.*

/* Uses the setup of KtorOpenAiClient (same Json config, content negotiation, retries) but sends the
   requests to a MockEngine, capturing them for assertions.
   Every response after the last one in [responses] repeats it. */
class FakeOpenAiClient(private val responses: List<FakeResponse>) : OpenAiClient {

    constructor(vararg responses: FakeResponse) : this(responses.toList())

    class FakeResponse(val json: String, val status: HttpStatusCode = HttpStatusCode.OK, val headers: Map<String, String> = emptyMap())

    companion object {
        fun answer(text: String, inputTokens: Int = 100) =
            FakeResponse(
                buildJsonObject {
                    put("model", "gpt-test")
                    put("status", "completed")
                    putJsonArray("output") {
                        addJsonObject {
                            put("type", "message")
                            putJsonArray("content") { addJsonObject { put("type", "output_text"); put("text", text) } }
                        }
                    }
                    putJsonObject("usage") { put("input_tokens", inputTokens); put("output_tokens", 1); put("total_tokens", inputTokens + 1) }
                }.toString()
            )

        fun error(status: HttpStatusCode, message: String = "no", param: String? = null) =
            FakeResponse(buildJsonObject { putJsonObject("error") { put("message", message); put("param", param) } }.toString(), status)
    }

    val requests = mutableListOf<Pair<String, JsonObject>>()

    val lastRequest: JsonObject
        get() = requests.last().second

    // role to text, an image is left out
    val lastInput: List<Pair<String, String>>
        get() = lastRequest["input"]!!.jsonArray.map { message ->
            val content = message.jsonObject["content"]!!
            val text = if (content is JsonArray) content.first().jsonObject["text"]!! else content
            message.jsonObject["role"]!!.jsonPrimitive.content to text.jsonPrimitive.content
        }

    private val client =
        HttpClient(
            MockEngine { request ->
                val response = responses.getOrElse(requests.size) { responses.last() }
                requests += request.url.encodedPath to Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
                respond(response.json, response.status, headers {
                    append(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    response.headers.forEach { (name, value) -> append(name, value) }
                })
            }
        ) {
            openAiDefaults()

            install(HttpRequestRetry) {
                delay { } // no backoff in tests
            }
        }

    override suspend fun post(endpoint: String, request: Any): HttpResponse =
        client.post("https://api.openai.test/v1$endpoint") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
}
