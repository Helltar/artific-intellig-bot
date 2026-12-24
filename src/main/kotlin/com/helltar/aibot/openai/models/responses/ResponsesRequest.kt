package com.helltar.aibot.openai.models.responses

import com.helltar.aibot.openai.ApiConfig.InputContentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/* https://developers.openai.com/api/reference/resources/responses/methods/create */

@Serializable
data class ResponsesRequestData(
    val model: String,
    val input: List<InputMessageData>,

    @SerialName("safety_identifier")
    val safetyIdentifier: String? = null,

    @SerialName("max_output_tokens")
    val maxOutputTokens: Int? = null,

    val reasoning: ReasoningData? = null,

    val store: Boolean = false
)

@Serializable
data class ReasoningData(
    val effort: String
)

/** [content] is a string, or an array of parts when there is an image among them. */
@Serializable
data class InputMessageData(
    val role: String,
    val content: JsonElement
) {

    constructor(role: String, text: String) : this(role, JsonPrimitive(text))

    constructor(role: String, text: String, imageUrl: String) : this(
        role,
        buildJsonArray {
            addJsonObject { put("type", InputContentType.TEXT); put("text", text) }
            addJsonObject { put("type", InputContentType.IMAGE); put("image_url", imageUrl) }
        }
    )
}
