package com.helltar.aibot.openai.models.image

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/* https://developers.openai.com/api/reference/resources/images/methods/generate */

@Serializable
data class ImageGenRequestData(
    val model: String,
    val prompt: String,
    val n: Int,
    val size: String,
    val quality: String,

    @SerialName("output_format")
    val outputFormat: String,

    @SerialName("safety_identifier")
    val safetyIdentifier: String
)
