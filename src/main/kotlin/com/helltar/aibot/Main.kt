package com.helltar.aibot

import com.helltar.aibot.bot.ArtificIntelligBotHandler
import com.helltar.aibot.bot.TolerantGetUpdates
import com.helltar.aibot.chat.SystemPrompt
import com.helltar.aibot.command.CommandNames.toggleableCommands
import com.helltar.aibot.database.Database
import com.helltar.heartbeat.Heartbeat
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.runBlocking
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication
import org.telegram.telegrambots.longpolling.util.ExponentialBackOff
import org.telegram.telegrambots.longpolling.util.TelegramOkHttpClientFactory
import org.telegram.telegrambots.meta.TelegramUrl
import tools.jackson.databind.json.JsonMapper
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.seconds

private val log = KotlinLogging.logger {}

// docker kills the container 10 seconds after asking it to stop
private val SHUTDOWN_TIMEOUT = 8.seconds

fun main() {
    try {
        startBot()
    } catch (e: Exception) {
        // the threads already started would keep a half-started bot alive and idle: exiting hands the retry to the container runtime
        log.error(e) { "startup failed" }
        exitProcess(1)
    }
}

private fun startBot() {
    val config = BotConfig.fromEnvironment()

    Database.init(config, toggleableCommands)

    val services = BotServices(config, SystemPrompt.load(config.personalityFile))
    val handler = ArtificIntelligBotHandler(services)

    // docker only marks a container unhealthy, it never restarts one, so a stalled loop has to end the process itself
    val heartbeat =
        Heartbeat(onStall = {
            log.error { "long polling has stalled, exiting so the container is restarted" }
            exitProcess(1)
        }).start()

    val application = longPollingApplication()

    // the generator is where the heartbeat hooks in, because the session calls it once per poll cycle before every
    // request. the update consumer would not do: the session skips it entirely on an empty batch, so a bot nobody
    // writes to would look dead within minutes.
    application.registerBot(config.telegramBotToken, { TelegramUrl.DEFAULT_URL }, heartbeat.beatOn(::TolerantGetUpdates), handler)

    Runtime.getRuntime().addShutdownHook(
        thread(start = false, name = "shutdown") {
            handler.stopHandlingUpdates()
            runCatching { application.stop() }
            runBlocking { handler.awaitRunningCommands(SHUTDOWN_TIMEOUT) }
            Database.close()
        }
    )

    log.info { "the bot @${config.telegramBotUsername} is running" }
}

/*
 * after 15 minutes without a successful request the default backoff starts to wait 15 minutes between the
 * attempts, so the bot would stay deaf that long after telegram is back: hence no limit to the time. the interval
 * is random, up to one and a half of the maximum, and together with the 100 seconds a hanging request takes to
 * time out it has to stay below the 180 seconds after which the heartbeat calls the loop stalled.
 */
private fun longPollingApplication() =
    TelegramBotsLongPollingApplication(
        ::JsonMapper,
        TelegramOkHttpClientFactory.DefaultOkHttpClientCreator(),
        { Executors.newSingleThreadScheduledExecutor() },
        { ExponentialBackOff.Builder().setMaxIntervalMillis(30_000).setMaxElapsedTimeMillis(Int.MAX_VALUE).build() }
    )
