package com.helltar.aibot.messages

import com.helltar.aibot.command.CommandNames.Admin.CMD_BAN_USER
import com.helltar.aibot.command.CommandNames.Admin.CMD_RM_ADMIN
import com.helltar.aibot.command.CommandNames.Admin.CMD_RM_CHAT
import com.helltar.aibot.command.CommandNames.Admin.CMD_UNBAN_USER
import com.helltar.aibot.command.CommandNames.Creator.CMD_ADD_ADMIN
import com.helltar.aibot.command.CommandNames.Creator.CMD_ADD_CHAT
import com.helltar.aibot.command.CommandNames.Creator.CMD_SLOWMODE
import com.helltar.aibot.command.CommandNames.Creator.CMD_UPDATE_CHAT_MODEL
import com.helltar.aibot.command.CommandNames.Creator.CMD_UPDATE_IMAGE_GEN_MODEL
import com.helltar.aibot.command.CommandNames.Creator.CMD_UPDATE_REASONING_EFFORT
import com.helltar.aibot.command.CommandNames.User.CMD_CHAT
import com.helltar.aibot.command.CommandNames.User.CMD_IMAGE_GEN
import com.helltar.aibot.openai.ApiConfig.ReasoningEffort
import com.helltar.aibot.telegram.asHtmlText
import java.time.Duration

/** The texts of the bot, telegram html. What comes from outside, a name or a reason, is escaped here. */
object BotMessages {

    object General {
        fun start() = """
            👋 Welcome to AI Bot!

            How to start:
            • Reply to one of my messages with a question.
            • Use <code>/$CMD_CHAT</code> with your prompt.
            • Use <code>/$CMD_IMAGE_GEN</code> with an image prompt.

            I'm ready when you are.
        """.trimIndent()

        fun about() = """
            <a href="https://github.com/Helltar/artific-intellig-bot">AI Bot on GitHub</a>
            Contact: https://helltar.com
        """.trimIndent()
    }

    object Command {
        const val NOT_SUPPORTED_IN_CHAT = "This command is not available in this chat 🙈"
        const val TEMPORARILY_DISABLED = "This command is temporarily disabled 👀"
        const val MANY_REQUEST = "Please wait for your previous request to finish 😊"
        const val WRITTEN_AS_CHANNEL = "Please write from your own account, not as a channel 🙂"
        const val ADMIN_ONLY = "Only admins can use this command ✋"
        const val CREATOR_CONTEXT_CANNOT_BE_VIEWED = "You can't view the creator's context ✋"
        const val CREATOR_CONTEXT_CANNOT_BE_DELETED = "You can't delete the creator's context ✋"

        fun alreadyDisabled(commandName: String) =
            "✅ Command <b>$commandName</b> is already disabled"

        fun alreadyEnabled(commandName: String) =
            "✅ Command <b>$commandName</b> is already enabled"

        fun disabled(commandName: String) =
            "✅ Disabled command <b>$commandName</b>"

        fun enabled(commandName: String) =
            "✅ Enabled command <b>$commandName</b>"

        fun notAvailable(commandName: String, availableCommands: String) =
            "Command <b>${commandName.asHtmlText()}</b> is not available. Available commands: $availableCommands"

        fun manyCharacters(maxCharacters: Int) =
            "Max <b>$maxCharacters</b> characters 👀"
    }

    object Chat {
        const val CONTEXT_EMPTY = "▫️ No context yet"
        const val CONTEXT_REMOVED = "Context cleared 👌"
        const val EXCEPTION = "Something went wrong 🫡"
        const val HELLO = "👋 Send <code>/$CMD_CHAT your text</code> or reply to one of my messages to continue the conversation"
        const val MESSAGE_TEXT_NOT_FOUND = "That message has no text 🤔"

        // the name is of somebody else, when an admin looks after the context of a user
        fun contextEmpty(userName: String?) =
            CONTEXT_EMPTY + nameSuffix(userName)

        fun contextRemoved(userName: String?) =
            CONTEXT_REMOVED + nameSuffix(userName)

        private fun nameSuffix(userName: String?) =
            userName?.let { " (<b>${it.asHtmlText()}</b>)" }.orEmpty()
    }

    object Moderation {
        const val USER_ALREADY_BANNED = "✅ This user is already banned"
        const val USER_BANNED = "❌ User banned"
        const val USER_NOT_BANNED = "✅ This user is not banned"
        const val USER_UNBANNED = "✅ User unbanned"

        const val ADMIN_CANNOT_BE_BANNED = "✋ An admin can't be banned"

        fun banned(reason: String?) =
            "❌ You are banned. Reason: <b>${reason?.asHtmlText() ?: "🤷‍♂️"}</b>"
    }

    object Admins {
        const val ADDED = "✅ Admin added"
        const val EXISTS = "✅ Admin already exists"
        const val REMOVED = "✅ Admin removed"
        const val NOT_EXISTS = "❌ Admin not found"
        const val CREATOR_CANNOT_BE_REMOVED = "✋ The owner can't be removed"
    }

    object Allowlist {
        const val CHAT_ADDED = "✅ Chat added"
        const val CHAT_EXISTS = "✅ Chat already exists"
        const val CHAT_REMOVED = "✅ Chat removed"
        const val CHAT_NOT_EXISTS = "❌ Chat not found"
    }

    object Slowmode {
        fun pleaseWait(wait: Duration) =
            if (wait.toMinutes() > 0)
                "✋ Slow mode is active. Try again in <b>${wait.toMinutes()}</b> min"
            else
                "✋ Slow mode is active. Try again in <b>${wait.toSeconds() + 1}</b> seconds"

        fun updated(requestsPerHour: Int) =
            "✅ Slow mode is now <b>$requestsPerHour</b> requests per hour per user"
    }

    object Models {
        const val BAD_MODEL_NAME = "❌ This does not look like a model name"
        const val BAD_REASONING_EFFORT = "❌ Unknown reasoning effort"

        fun chatSuccessUpdate(modelName: String) =
            "✅ Chat model updated to <b>$modelName</b>"

        fun imagesSuccessUpdate(modelName: String) =
            "✅ Image generation model updated to <b>$modelName</b>"

        fun reasoningEffortSuccessUpdate(effort: String) =
            "✅ Reasoning effort updated to <b>$effort</b>"
    }

    object Ui {
        const val LIST_IS_EMPTY = "◻️ The list is empty"
    }

    object Usage {
        fun ban() = "ℹ️ Reply to a message of the user with <code>/$CMD_BAN_USER</code> &lt;reason&gt;"
        fun unban() = "ℹ️ Reply to a message of the user with <code>/$CMD_UNBAN_USER</code>, or use <code>/$CMD_UNBAN_USER</code> &lt;user-id&gt;"
        fun addAdmin() = "ℹ️ Usage: <code>/$CMD_ADD_ADMIN</code> &lt;user-id&gt; &lt;username&gt;"
        fun removeAdmin() = "ℹ️ Usage: <code>/$CMD_RM_ADMIN</code> &lt;user-id&gt;"
        fun addChat() = "ℹ️ Use <code>/$CMD_ADD_CHAT</code> in the chat, or <code>/$CMD_ADD_CHAT</code> &lt;chat-id&gt; &lt;title&gt;"
        fun removeChat() = "ℹ️ Use <code>/$CMD_RM_CHAT</code> in the chat, or <code>/$CMD_RM_CHAT</code> &lt;chat-id&gt;"

        fun updateChatModel(currentModel: String) = """
            ℹ️ Current chat model: <b>$currentModel</b>
            
            To change it, use:
            <code>/$CMD_UPDATE_CHAT_MODEL</code> &lt;chat-model&gt;
        """.trimIndent()

        fun updateImageGenModel(currentModel: String) = """
            ℹ️ Current image generation model: <b>$currentModel</b>
            
            To change it, use:
            <code>/$CMD_UPDATE_IMAGE_GEN_MODEL</code> &lt;image-model&gt;
        """.trimIndent()

        fun updateReasoningEffort(currentEffort: String) = """
            ℹ️ Current reasoning effort for chat and vision: <b>$currentEffort</b>
            
            To change it, use:
            <code>/$CMD_UPDATE_REASONING_EFFORT</code> &lt;${ReasoningEffort.VALUES.joinToString("|")}|${ReasoningEffort.MODEL_DEFAULT}&gt;
            
            Supported values depend on the model; <b>${ReasoningEffort.MODEL_DEFAULT}</b> leaves the choice to the model.
        """.trimIndent()

        fun slowmode(maxUsageCount: Int) = """
            ℹ️ Current slow mode: <b>$maxUsageCount</b> requests per hour per user.
            
            To change it, use a number from 1 up:
            <code>/$CMD_SLOWMODE</code> 15
        """.trimIndent()

        fun imageGen() = """
            ℹ️ Usage:
            
            <code>/$CMD_IMAGE_GEN</code> &lt;image prompt&gt;
        """.trimIndent()
    }
}
