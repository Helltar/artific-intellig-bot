package com.helltar.aibot.command.media

import com.helltar.aibot.command.BotCommand
import com.helltar.aibot.command.BotCommandContext
import com.helltar.aibot.command.CommandNames
import com.helltar.aibot.database.dao.configurationsDao
import com.helltar.aibot.messages.BotMessages
import io.github.oshai.kotlinlogging.KotlinLogging
import org.telegram.telegrambots.meta.api.methods.ActionType

class ImageGen(context: BotCommandContext) : BotCommand(context) {

    private companion object {
        const val PROMPT_LENGTH_LIMIT = 3200
        val log = KotlinLogging.logger {}
    }

    override val chatAction = ActionType.UPLOAD_PHOTO

    override fun commandName() =
        CommandNames.User.CMD_IMAGE_GEN

    override fun inputProblem(): String? =
        when {
            argumentsString.isBlank() -> BotMessages.Usage.imageGen()
            argumentsString.length > PROMPT_LENGTH_LIMIT -> BotMessages.Command.manyCharacters(PROMPT_LENGTH_LIMIT)
            else -> null
        }

    override suspend fun run() {
        try {
            val image = services.imageGenService.generateImage(configurationsDao.imageGenModel(), argumentsString, authorId)
            replies.sendPhoto(image, caption = argumentsString)
        } catch (e: Exception) {
            log.error(e) { "no image for user $authorId" }
            reply(BotMessages.Chat.EXCEPTION)
        }
    }
}
