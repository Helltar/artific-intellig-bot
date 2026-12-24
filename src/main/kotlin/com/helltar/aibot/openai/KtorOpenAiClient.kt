package com.helltar.aibot.openai

import io.ktor.client.*
import io.ktor.client.engine.cio.*
import io.ktor.client.network.sockets.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.io.IOException
import kotlinx.serialization.json.Json

class KtorOpenAiClient(private val apiKey: String) : OpenAiClient {

    companion object {

        private const val CONNECT_TIMEOUT = 15_000L

        // an answer at a high reasoning effort comes in one piece after minutes of silence
        private const val ANSWER_TIMEOUT = 300_000L

        private const val MAX_RETRIES = 2
        private const val MAX_RETRY_AFTER_SECONDS = 30L

        // the statuses the official sdks retry: timeout, conflict, rate limit and server errors
        private val RETRYABLE_STATUSES = setOf(408, 409, 429)

        val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
                explicitNulls = false
            }

        // shared with the tests, so they check the real configuration
        fun HttpClientConfig<*>.openAiDefaults() {
            expectSuccess = true

            install(ContentNegotiation) {
                json(json)
            }

            install(HttpRequestRetry) {
                retryIf(MAX_RETRIES) { _, response ->
                    (response.status.value in RETRYABLE_STATUSES || response.status.value >= 500) && !response.asksToWaitLong()
                }

                // a network failure is retried, a timed out generation is not: it would only double the wait and the cost
                retryOnExceptionIf(MAX_RETRIES) { _, cause ->
                    cause is IOException && cause !is HttpRequestTimeoutException && cause !is SocketTimeoutException
                }

                exponentialDelay()
            }
        }

        // the delay before a retry follows the header, and a user would sit through all of it without a word
        private fun HttpResponse.asksToWaitLong(): Boolean =
            (headers[HttpHeaders.RetryAfter]?.toLongOrNull() ?: 0) > MAX_RETRY_AFTER_SECONDS
    }

    private val client =
        HttpClient(CIO) {
            openAiDefaults()

            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT
                requestTimeoutMillis = ANSWER_TIMEOUT
                socketTimeoutMillis = ANSWER_TIMEOUT
            }
        }

    override suspend fun post(endpoint: String, request: Any): HttpResponse =
        client
            .post(ApiConfig.BASE_URL + endpoint) {
                contentType(ContentType.Application.Json)
                bearerAuth(apiKey)
                setBody(request)
            }
}
