package com.helltar.aibot.openai.service

import com.helltar.aibot.openai.ApiConfig.Endpoints
import com.helltar.aibot.openai.ApiUser
import com.helltar.aibot.openai.OpenAiClient
import com.helltar.aibot.openai.models.image.ImageGenRequestData
import com.helltar.aibot.openai.models.image.ImageGenResponseData
import io.ktor.client.call.*
import java.util.*

class ImageGenService(private val client: OpenAiClient) {

    private companion object {
        const val SIZE = "1024x1024"

        // left to the model it is the highest one, which takes twice the money and three times as long for a picture
        // that telegram recompresses anyway
        const val QUALITY = "medium"
        const val OUTPUT_FORMAT = "jpeg"
    }

    suspend fun generateImage(model: String, prompt: String, userId: Long): ByteArray {
        val request =
            ImageGenRequestData(
                model = model,
                prompt = prompt,
                n = 1,
                size = SIZE,
                quality = QUALITY,
                outputFormat = OUTPUT_FORMAT,
                safetyIdentifier = ApiUser.safetyIdentifier(userId)
            )

        val response: ImageGenResponseData = client.post(Endpoints.IMAGES_GENERATIONS, request).body()
        val b64Json = response.data.first().b64Json ?: error("image API returned null b64_json")

        return Base64.getDecoder().decode(b64Json)
    }
}
