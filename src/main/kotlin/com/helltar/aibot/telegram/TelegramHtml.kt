package com.helltar.aibot.telegram

import io.ktor.util.*

// room at the end of a piece for closing the tags still open there
private const val CLOSING_TAGS_ROOM = 120

// https://core.telegram.org/bots/api#html-style
private val TELEGRAM_TAGS =
    setOf("b", "strong", "i", "em", "u", "ins", "s", "strike", "del", "code", "pre", "a", "blockquote", "tg-spoiler", "span", "tg-emoji", "tg-time")

// what a model writes out of habit, although telegram knows nothing of it
private val OTHER_HTML_TAGS =
    setOf("h1", "h2", "h3", "h4", "h5", "h6", "p", "div", "ul", "ol", "li", "hr", "table", "thead", "tbody", "tr", "td", "th")

private val HTML_TAG = Regex("""<(/?)(${TELEGRAM_TAGS.joinToString("|")})(?:\s[^<>]*)?>""", RegexOption.IGNORE_CASE)
private val TAG_OR_BRACKET = Regex("""</?([a-zA-Z][\w-]*)(?:\s[^<>]*)?/?>|<""")
private val HTML_ENTITY = Regex("""&(?:[a-zA-Z]+|#\d+|#x[0-9a-fA-F]+);""")
private val BARE_AMPERSAND = Regex("""&(?!(?:[a-zA-Z]+|#\d+|#x[0-9a-fA-F]+);)""")
private val BR_TAG = Regex("""</?br\s*/?>""", RegexOption.IGNORE_CASE)
private val HTML_CODE = Regex("""(<pre>\s*<code[^<>]*>|<pre[^<>]*>|<code[^<>]*>)(.*?)(</code>\s*</pre>|</pre>|</code>)""", RegexOption.DOT_MATCHES_ALL)

// the fence goes first, so a backtick inside a block is never read as a span
private val MARKDOWN_CODE =
    Regex("""```([\w+#.-]*)[^\S\n]*\n(.*?)\n?```|(?<!`)`([^`\n]+)`(?!`)""", RegexOption.DOT_MATCHES_ALL)

private class OpenTag(val name: String, val markup: String)

/** Text that did not come from this bot, a name or a title for example, made safe to put into a telegram html message. */
fun String.asHtmlText(): String =
    escapeHTML()

/**
 * Turns the answer of a model into html telegram takes. Despite the prompt a model leaves a `<` of its code
 * unescaped, answers in markdown code or uses a tag telegram does not have, and telegram rejects the whole message
 * over it. What is code stays code to the last character, and in the text around it only the markup is lost.
 */
fun String.withModelMarkupRepaired(): String {
    val html = replaceOutsideCode { it.replace(MARKDOWN_CODE, ::markdownCodeAsHtml) }

    return html.replaceOutsideCode { text ->
        text.replace(BR_TAG, "\n").replace(TAG_OR_BRACKET) { tag ->
            when (tag.groupValues[1].lowercase()) {
                in TELEGRAM_TAGS -> tag.value
                in OTHER_HTML_TAGS -> ""
                else -> tag.value.replace("<", "&lt;").replace(">", "&gt;")
            }
        }
    }
}

// the code itself is escaped on the way: whatever is in there, it is no markup
private fun String.replaceOutsideCode(transform: (String) -> String): String {
    val source = this

    return buildString {
        var rest = 0

        HTML_CODE.findAll(source).forEach { block ->
            val (opening, code, closing) = block.destructured
            append(transform(source.substring(rest, block.range.first)))
            append(opening, code.escapeCode(), closing)
            rest = block.range.last + 1
        }

        append(transform(source.substring(rest)))
    }
}

private fun markdownCodeAsHtml(match: MatchResult): String {
    val (language, block, span) = match.destructured

    return when {
        span.isNotEmpty() -> "<code>${span.escapeCode()}</code>"
        language.isNotEmpty() -> "<pre><code class=\"language-$language\">${block.escapeCode()}</code></pre>"
        else -> "<pre>${block.escapeCode()}</pre>"
    }
}

// the model may have escaped a part of it already
private fun String.escapeCode(): String =
    replace(BARE_AMPERSAND, "&amp;").replace("<", "&lt;").replace(">", "&gt;")

/** The words of a telegram html message without the markup, for when telegram rejects the markup. */
fun String.withoutHtmlMarkup(): String =
    replace(HTML_TAG, "")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#x27;", "'")
        .replace("&#39;", "'")
        .replace("&amp;", "&") // the last one, so that `&amp;lt;` stays the `&lt;` it stands for

/**
 * Cuts telegram html into pieces of at most [maxLength], between paragraphs where it can, else lines, else words.
 * A tag open at a cut is closed there and opened again in the next piece, so each piece stands on its own.
 */
fun String.splitTelegramHtml(maxLength: Int): List<String> {
    val pieces = mutableListOf<String>()
    var open = emptyList<OpenTag>()
    var rest = this

    while (true) {
        val opening = open.joinToString("") { it.markup }

        if (opening.length + rest.length <= maxLength) {
            pieces += opening + rest
            return pieces.filter { it.withoutHtmlMarkup().isNotBlank() }
        }

        val room = (maxLength - opening.length - CLOSING_TAGS_ROOM).coerceAtLeast(maxLength / 2).coerceAtMost(rest.length)
        val cut = rest.cutWithin(room)
        val head = rest.take(cut).trimEnd()

        open = head.openTagsAfter(open)
        pieces += opening + head + open.asReversed().joinToString("") { "</${it.name}>" }

        // only the separator goes: the indentation inside a code block is content
        rest = rest.drop(cut).let { if (it.startsWith('\n')) it.trimStart('\n') else it.removePrefix(" ") }
    }
}

private fun String.cutWithin(room: Int): Int {
    // a tag and an entity are no place to cut
    val markup = listOf(HTML_TAG, HTML_ENTITY).flatMap { kind -> kind.findAll(this).map { it.range }.takeWhile { it.first <= room } }

    fun markupAt(index: Int): IntRange? = markup.firstOrNull { index > it.first && index <= it.last }

    for (separator in listOf("\n\n", "\n", " ")) {
        generateSequence(lastIndexOf(separator, room)) { lastIndexOf(separator, it - 1) }
            .takeWhile { it >= room / 2 }
            .firstOrNull { markupAt(it) == null }
            ?.let { return it }
    }

    val hard = markupAt(room)?.first?.takeIf { it > 0 } ?: room

    return if (hard > 1 && this[hard - 1].isHighSurrogate()) hard - 1 else hard
}

private fun String.openTagsAfter(before: List<OpenTag>): List<OpenTag> {
    val open = before.toMutableList()

    HTML_TAG.findAll(this).forEach { tag ->
        val (slash, name) = tag.destructured

        if (slash.isEmpty())
            open += OpenTag(name, tag.value)
        else
            open.indexOfLast { it.name.equals(name, ignoreCase = true) }.takeIf { it >= 0 }?.let(open::removeAt)
    }

    return open
}
