package com.helltar.aibot.command

import com.annimon.tgbotsmodule.commands.context.MessageContext
import com.helltar.aibot.BotServices

class BotCommandContext(val messageContext: MessageContext, val services: BotServices)
