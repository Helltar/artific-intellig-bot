package com.helltar.aibot

import com.helltar.aibot.chat.SystemPrompt
import com.helltar.aibot.openai.KtorOpenAiClient
import com.helltar.aibot.openai.OpenAiClient
import com.helltar.aibot.openai.service.ChatService
import com.helltar.aibot.openai.service.ImageGenService

/** What the commands work with: made once at startup, and with a fake [OpenAiClient] in the tests. */
class BotServices(
    val config: BotConfig,
    val systemPrompt: SystemPrompt,
    openAiClient: OpenAiClient = KtorOpenAiClient(config.openaiApiKey)
) {
    val chatService = ChatService(openAiClient)
    val imageGenService = ImageGenService(openAiClient)
}
