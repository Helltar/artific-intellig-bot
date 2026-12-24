package com.helltar.aibot.openai

import io.ktor.client.statement.*

interface OpenAiClient {

    suspend fun post(endpoint: String, request: Any): HttpResponse
}
