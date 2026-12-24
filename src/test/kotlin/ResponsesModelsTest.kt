import com.helltar.aibot.openai.ApiConfig.ChatRole
import com.helltar.aibot.openai.KtorOpenAiClient
import com.helltar.aibot.openai.models.responses.InputMessageData
import com.helltar.aibot.openai.models.responses.ResponsesRequestData
import com.helltar.aibot.openai.models.responses.ResponsesResponseData
import kotlinx.serialization.json.*
import kotlin.test.*

class ResponsesModelsTest {

    /* the exact Json instance used by KtorOpenAiClient, so tests verify the real wire format */
    private val json = KtorOpenAiClient.json

    @Test
    fun `optional request fields are omitted when not set, store is always sent`() {
        val request = ResponsesRequestData("gpt-test", listOf(InputMessageData(ChatRole.USER, "hello")))
        val body = json.encodeToJsonElement(ResponsesRequestData.serializer(), request).jsonObject

        assertEquals(setOf("model", "input", "store"), body.keys)
        assertEquals(false, body["store"]?.jsonPrimitive?.boolean, "left out, the api would keep the dialog")
    }

    @Test
    fun `response parsing extracts text and skips reasoning items`() {
        /* realistic payload: reasoning item before the message, plus fields the models don't declare */
        val payload = """
            {
              "id": "resp_123",
              "object": "response",
              "created_at": 1741476542,
              "status": "completed",
              "model": "gpt-test",
              "output": [
                { "type": "reasoning", "id": "rs_1", "summary": [] },
                {
                  "type": "message",
                  "id": "msg_1",
                  "status": "completed",
                  "role": "assistant",
                  "content": [ { "type": "output_text", "text": "Hello there!", "annotations": [] } ]
                }
              ],
              "parallel_tool_calls": true,
              "previous_response_id": null,
              "store": false,
              "usage": {
                "input_tokens": 36,
                "input_tokens_details": { "cached_tokens": 0 },
                "output_tokens": 87,
                "output_tokens_details": { "reasoning_tokens": 0 },
                "total_tokens": 123
              }
            }
        """

        val response = json.decodeFromString<ResponsesResponseData>(payload)

        assertEquals("Hello there!", response.outputText())
        assertEquals(36, response.usage?.inputTokens)
        assertEquals(87, response.usage?.outputTokens)
        assertEquals(123, response.usage?.totalTokens)
    }

    @Test
    fun `outputText joins multiple text parts and messages`() {
        val payload = """
            {
              "model": "gpt-test",
              "output": [
                { "type": "message", "role": "assistant", "content": [
                  { "type": "output_text", "text": "part one, " },
                  { "type": "refusal", "refusal": "ignored" },
                  { "type": "output_text", "text": "part two" }
                ] }
              ]
            }
        """

        assertEquals("part one, part two", json.decodeFromString<ResponsesResponseData>(payload).outputText())
    }

    @Test
    fun `outputText is empty when output contains no message items`() {
        val payload = """{ "model": "gpt-test", "output": [ { "type": "reasoning", "summary": [] } ] }"""
        assertEquals("", json.decodeFromString<ResponsesResponseData>(payload).outputText())
    }

    @Test
    fun `answerText falls back to the refusal`() {
        val payload = """
            {
              "model": "gpt-test",
              "status": "completed",
              "output": [
                { "type": "message", "role": "assistant", "content": [ { "type": "refusal", "refusal": "I can't help with that." } ] }
              ]
            }
        """

        assertEquals("I can't help with that.", json.decodeFromString<ResponsesResponseData>(payload).answerText())
    }

    @Test
    fun `answerText keeps the text of an incomplete response`() {
        val payload = """
            {
              "model": "gpt-test",
              "status": "incomplete",
              "incomplete_details": { "reason": "content_filter" },
              "output": [
                { "type": "message", "role": "assistant", "content": [ { "type": "output_text", "text": "partial" } ] }
              ]
            }
        """

        assertEquals("partial", json.decodeFromString<ResponsesResponseData>(payload).answerText())
    }

    @Test
    fun `answerText fails when there is nothing to show`() {
        val payload = """{ "model": "gpt-test", "status": "completed", "output": [ { "type": "reasoning", "summary": [] } ] }"""
        assertFailsWith<IllegalStateException> { json.decodeFromString<ResponsesResponseData>(payload).answerText() }
    }

    @Test
    fun `usage details are optional`() {
        val payload = """
            {
              "model": "gpt-test",
              "output": [],
              "usage": { "input_tokens": 5, "output_tokens": 7, "total_tokens": 12 }
            }
        """

        val usage = assertNotNull(json.decodeFromString<ResponsesResponseData>(payload).usage)
        assertEquals("input=5 (cached=0, cache_write=0), output=7 (reasoning=0)", usage.summary())
    }
}
