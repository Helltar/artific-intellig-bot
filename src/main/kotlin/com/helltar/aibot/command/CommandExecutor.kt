package com.helltar.aibot.command

import com.helltar.aibot.database.dao.*
import com.helltar.aibot.messages.BotMessages
import com.helltar.aibot.telegram.authorName
import com.helltar.aibot.telegram.authorUsername
import com.helltar.aibot.telegram.isWrittenAsChannel
import com.helltar.aibot.utils.StringUtils.singleLineTruncated
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Runs the commands: checks who may run them, one run of a command per user at a time. */
class CommandExecutor(private val creatorId: Long) {

    private companion object {
        const val LOGGED_TEXT_LENGTH = 500
        val CHAT_ACTION_INTERVAL = 4.seconds
        val REFUSAL_INTERVAL = 1.minutes
        val log = KotlinLogging.logger {}
    }

    // [reason] tells the refusals apart, for a text that is different every time
    private class Refusal(val text: String, val reason: String = text)

    private data class RefusalKey(val chatId: Long, val userId: Long, val reason: String)

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val running = ConcurrentHashMap<String, Job>()

    // a group takes 20 messages of a bot per minute, so one person must not use them up on the same refusal
    private val refusalCooldown = Cooldown<RefusalKey>(REFUSAL_INTERVAL)

    fun execute(command: BotCommand, options: CommandOptions) {
        if (options.privateChatOnly && !command.message.chat.isUserChat) return

        logCommand(command)

        val key = "${command.commandName()}@${command.authorId}"
        val job = scope.launch(start = CoroutineStart.LAZY) { runGuarded(command) { runIfAllowed(command, options) } }

        if (running.putIfAbsent(key, job) == null) {
            job.invokeOnCompletion { running.remove(key, job) }
            job.start()
        } else {
            job.cancel()

            // the other commands take a moment, and whoever may not run them must not hear of them this way
            if (options.isAi) scope.launch { runGuarded(command) { refuse(command, Refusal(BotMessages.Command.MANY_REQUEST)) } }
        }
    }

    suspend fun awaitRunning(timeout: Duration) {
        withTimeoutOrNull(timeout) { running.values.forEach { it.join() } } // not toList(): it fails on a map that changes meanwhile
    }

    private suspend fun runGuarded(command: BotCommand, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error(e) { "failed to execute command /${command.commandName()} for user ${command.authorId}" }
        }
    }

    private suspend fun runIfAllowed(command: BotCommand, options: CommandOptions) {
        val isAdmin = command.authorId == creatorId || sudoersDao.isAdmin(command.authorId)

        val hasAccess =
            when (options.access) {
                Access.ANYONE, Access.MEMBER -> true
                Access.ADMIN -> isAdmin
                Access.OWNER -> command.authorId == creatorId
            }

        // no answer: a member of a group does not have to know about these commands
        if (!hasAccess) {
            log.info { "command /${command.commandName()} not allowed for user ${command.authorId}" }
            return
        }

        val isChecked = options.access == Access.MEMBER && !isAdmin

        // the slow mode goes last, so only a request that is about to be paid for counts
        val refusal =
            (if (isChecked) memberRefusal(command, options) else null)
                ?: command.inputProblem()?.let { Refusal(it) }
                ?: (if (isChecked && options.isAi) slowmodeRefusal(command) else null)

        when {
            refusal != null -> refuse(command, refusal)
            options.isAi -> runShowingChatAction(command)
            else -> command.run()
        }
    }

    private suspend fun memberRefusal(command: BotCommand, options: CommandOptions): Refusal? =
        when {
            // a channel is a second identity: a ban or a used up limit would end with switching to it
            command.message.isWrittenAsChannel ->
                Refusal(BotMessages.Command.WRITTEN_AS_CHANNEL)

            banlistDao.isBanned(command.authorId) ->
                Refusal(BotMessages.Moderation.banned(banlistDao.reason(command.authorId)))

            !chatAllowlistDao.contains(command.message.chatId) ->
                Refusal(BotMessages.Command.NOT_SUPPORTED_IN_CHAT)

            options.isAi && commandsDao.isDisabled(command.commandName()) ->
                Refusal(BotMessages.Command.TEMPORARILY_DISABLED)

            else -> null
        }

    private suspend fun slowmodeRefusal(command: BotCommand): Refusal? =
        slowmodeDao.take(command.authorId, configurationsDao.slowmodeMaxUsageCount())
            ?.let { wait -> Refusal(BotMessages.Slowmode.pleaseWait(wait), reason = "slow mode") }

    private suspend fun refuse(command: BotCommand, refusal: Refusal) {
        if (refusalCooldown.tryPass(RefusalKey(command.message.chatId, command.authorId, refusal.reason)))
            command.reply(refusal.text)
    }

    private suspend fun runShowingChatAction(command: BotCommand) {
        // in the scope of the executor: a child would keep the command running until its last request is answered
        val chatAction =
            scope.launch {
                while (isActive) {
                    try {
                        command.sendChatAction()
                    } catch (e: Exception) {
                        log.warn { "failed to send chat action: ${e.message}" }
                    }

                    delay(CHAT_ACTION_INTERVAL)
                }
            }

        try {
            command.run()
        } finally {
            chatAction.cancel()
        }
    }

    private fun logCommand(command: BotCommand) {
        val message = command.message
        val chat = message.chat
        val chatInfo = chat.title?.let { "${chat.id} '$it'" } ?: chat.id.toString()
        val userInfo = listOfNotNull(command.authorId, message.authorUsername?.let { "@$it" }, message.authorName).joinToString(" ")

        log.info { "/${command.commandName()} | chat: $chatInfo | user: $userInfo | ${message.text.orEmpty().length} characters" }

        // what people write to the bot stays out of the log unless somebody turns it on
        log.debug { "/${command.commandName()} | text: ${message.text.orEmpty().singleLineTruncated(LOGGED_TEXT_LENGTH)}" }
    }
}
