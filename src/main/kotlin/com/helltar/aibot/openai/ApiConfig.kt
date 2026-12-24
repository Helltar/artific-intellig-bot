package com.helltar.aibot.openai

object ApiConfig {

    const val BASE_URL = "https://api.openai.com/v1"

    object Endpoints {
        const val RESPONSES = "/responses"
        const val IMAGES_GENERATIONS = "/images/generations"
    }

    object ChatRole {
        const val USER = "user"
        const val ASSISTANT = "assistant"
        const val DEVELOPER = "developer"
    }

    object InputContentType {
        const val TEXT = "input_text"
        const val IMAGE = "input_image"
    }

    object OutputType {
        const val MESSAGE = "message"
        const val TEXT = "output_text"
        const val REFUSAL = "refusal"
    }

    /* https://developers.openai.com/api/docs/guides/reasoning#reasoning-effort */
    object ReasoningEffort {
        // not an api value: the reasoning field is omitted and the model uses its own default
        const val MODEL_DEFAULT = "default"

        // not every model takes every one of them, `none` for example; see ChatService for what happens then
        val VALUES = listOf("none", "low", "medium", "high", "xhigh", "max")
    }
}
