package com.helltar.aibot

import io.github.cdimascio.dotenv.dotenv
import java.io.File

data class BotConfig(
    val creatorId: Long,
    val telegramBotToken: String,
    val telegramBotUsername: String,
    val openaiApiKey: String,
    val postgresqlHost: String,
    val postgresqlPort: Int,
    val databaseName: String,
    val databaseUser: String,
    val databasePassword: String,
    val personalityFile: String?
) {

    // the generated one would print the token, the key and the password
    override fun toString() =
        "BotConfig(creatorId=$creatorId, telegramBotUsername=$telegramBotUsername)"

    companion object {

        private const val DEFAULT_POSTGRESQL_PORT = 5432

        fun fromEnvironment(): BotConfig {
            val dotenv = dotenv { ignoreIfMissing = true }
            return from { dotenv[it] }
        }

        internal fun from(env: (String) -> String?): BotConfig {
            fun optional(name: String) = env(name)?.trim()?.takeIf { it.isNotEmpty() }
            fun required(name: String) = requireNotNull(optional(name)) { "environment variable $name is missing or blank" }

            return BotConfig(
                creatorId = requireNotNull(required("CREATOR_ID").toLongOrNull()) { "invalid CREATOR_ID environment variable" },
                telegramBotToken = required("BOT_TOKEN"),
                telegramBotUsername = required("BOT_USERNAME").removePrefix("@"),
                openaiApiKey = required("OPENAI_API_KEY"),
                postgresqlHost = required("POSTGRESQL_HOST"),
                postgresqlPort = optional("POSTGRESQL_PORT")
                    ?.let { requireNotNull(it.toIntOrNull()) { "invalid POSTGRESQL_PORT environment variable" } }
                    ?: DEFAULT_POSTGRESQL_PORT,
                databaseName = required("DATABASE_NAME"),
                databaseUser = required("DATABASE_USER"),
                databasePassword = required("DATABASE_PASSWORD").let { env("DATABASE_PASSWORD")!! }, // as it is, a space may be a part of it
                personalityFile = optional("PERSONALITY_FILE")?.also { path ->
                    require(File(path).canRead()) { "personality file is missing or not readable: $path" }
                }
            )
        }
    }
}
