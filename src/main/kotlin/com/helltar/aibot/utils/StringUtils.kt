package com.helltar.aibot.utils

object StringUtils {

    private val whitespaceRegex = Regex("\\s+")

    /** In one line, at most [maxLength] characters of it and the ellipsis. */
    fun String.singleLineTruncated(maxLength: Int): String {
        val singleLine = replace(whitespaceRegex, " ").trim()
        return singleLine.truncated(maxLength + 1)
    }

    /** At most [maxLength] characters with the ellipsis that marks the cut, never half of an emoji. */
    fun String.truncated(maxLength: Int): String {
        if (length <= maxLength) return this
        val end = maxLength - 1
        return take(if (this[end - 1].isHighSurrogate()) end - 1 else end) + "…"
    }
}
