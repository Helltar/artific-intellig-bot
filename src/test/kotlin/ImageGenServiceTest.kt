import com.helltar.aibot.openai.service.ImageGenService
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import java.util.*
import kotlin.test.*

class ImageGenServiceTest {

    @Test
    fun `the prompt is sent with the price of the image fixed, and the image is decoded`() = runBlocking {
        val imageBytes = "fake jpeg bytes".toByteArray()
        val client = FakeOpenAiClient(FakeOpenAiClient.FakeResponse("""{ "data": [ { "b64_json": "${Base64.getEncoder().encodeToString(imageBytes)}" } ] }"""))

        assertContentEquals(imageBytes, ImageGenService(client).generateImage("gpt-image-test", "a cat", userId = 1234567890))

        val (path, body) = client.requests.single()
        fun string(key: String) = body[key]?.jsonPrimitive?.content

        assertEquals("/v1/images/generations", path)
        assertEquals("gpt-image-test", string("model"))
        assertEquals("a cat", string("prompt"))
        assertEquals("1024x1024", string("size"))
        assertEquals("medium", string("quality"), "left out, the model takes the most expensive one")
        assertEquals("jpeg", string("output_format"))
        assertFalse(assertNotNull(string("safety_identifier")).contains("1234567890"))
    }
}
