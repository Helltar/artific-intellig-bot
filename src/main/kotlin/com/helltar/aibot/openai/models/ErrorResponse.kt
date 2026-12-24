package com.helltar.aibot.openai.models

import kotlinx.serialization.Serializable

/* https://developers.openai.com/api/docs/guides/error-codes */

@Serializable
data class ErrorResponseData(
    val error: ErrorData? = null
)

@Serializable
data class ErrorData(
    val message: String? = null,
    val param: String? = null
)
