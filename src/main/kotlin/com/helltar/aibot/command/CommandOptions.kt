package com.helltar.aibot.command

/** Who may run a command. */
enum class Access {
    /** Everybody in any chat, a banned user too. */
    ANYONE,

    /** Everybody who is not banned, in the chats of the allowlist; the admins anywhere. */
    MEMBER,

    ADMIN,
    OWNER
}

/** [isAi]: every run is a paid request to the api, so it counts against the slow mode, can be disabled and shows that the bot is busy. */
data class CommandOptions(
    val access: Access,
    val isAi: Boolean = false,
    val privateChatOnly: Boolean = false
)
