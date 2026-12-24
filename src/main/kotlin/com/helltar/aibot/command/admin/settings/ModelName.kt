package com.helltar.aibot.command.admin.settings

private val MODEL_NAME = Regex("""[\w.:-]{3,100}""")

internal fun String.isModelName(): Boolean =
    MODEL_NAME.matches(this)
