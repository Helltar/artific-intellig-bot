import com.helltar.aibot.telegram.splitTelegramHtml
import com.helltar.aibot.telegram.withModelMarkupRepaired
import com.helltar.aibot.telegram.withoutHtmlMarkup
import kotlin.test.*

class TelegramHtmlTest {

    private companion object {
        val TAG = Regex("""<(/?)([\w-]+)[^>]*>""")
    }

    // what telegram checks: every tag is closed, in the reverse order
    private fun assertWellFormed(html: String) {
        val open = ArrayDeque<String>()

        TAG.findAll(html).forEach {
            val (slash, name) = it.destructured
            if (slash.isEmpty()) open.addLast(name) else assertEquals(open.removeLastOrNull(), name, "in: $html")
        }

        assertTrue(open.isEmpty(), "left open: $open")
        assertFalse(Regex("&[#\\w]*$").containsMatchIn(html), "an entity is cut in half")
    }

    @Test
    fun `a short text stays as it is`() {
        assertEquals(listOf("<b>hi</b>"), "<b>hi</b>".splitTelegramHtml(100))
        assertEquals(emptyList(), "<b> </b>".splitTelegramHtml(100), "telegram refuses an empty message")
    }

    @Test
    fun `a long code block is closed and opened again with its language`() {
        val line = "if (a &lt; b &amp;&amp; c &gt; d) println(\"x\")\n"
        val html = "<b>Title</b>\n\n<pre><code class=\"language-kotlin\">" + line.repeat(300) + "</code></pre>\n\n<i>end</i>"

        val pieces = html.splitTelegramHtml(4096)

        assertTrue(pieces.size > 2)
        pieces.forEach {
            assertTrue(it.length <= 4096)
            assertWellFormed(it)
        }
        assertTrue(pieces.drop(1).all { it.startsWith("<pre><code class=\"language-kotlin\">") })
        assertEquals(
            html.withoutHtmlMarkup().filterNot { it.isWhitespace() },
            pieces.joinToString("") { it.withoutHtmlMarkup() }.filterNot { it.isWhitespace() },
            "no word may get lost"
        )
    }

    @Test
    fun `a text without a place to cut is cut between characters, not inside an entity or an emoji`() {
        for (html in listOf("&lt;".repeat(3000), "😀".repeat(5000), "x".repeat(9000), "<a href=\"https://example.com/a b\">link</a>".repeat(300))) {
            val pieces = html.splitTelegramHtml(4096)

            pieces.forEach {
                assertTrue(it.length <= 4096)
                assertWellFormed(it)
                assertFalse(it.last().isHighSurrogate())
            }
            assertEquals(html.withoutHtmlMarkup(), pieces.joinToString("") { it.withoutHtmlMarkup() })
        }
    }

    @Test
    fun `tags nobody closes do not break the cut`() {
        val html = "<blockquote>".repeat(200) + "x".repeat(2100)
        val pieces = html.splitTelegramHtml(4096)
        assertEquals(2100, pieces.sumOf { it.withoutHtmlMarkup().length })
    }

    @Test
    fun `markup a model gets wrong is repaired`() {
        assertEquals("a\nb", "a<br/>b".withModelMarkupRepaired())
        assertEquals("run <code>a &lt; b</code>", "run `a < b`".withModelMarkupRepaired())
        assertEquals("<pre><code class=\"language-kotlin\">val a = b&lt;Int&gt;()</code></pre>", "```kotlin\nval a = b<Int>()\n```".withModelMarkupRepaired())
        assertEquals("<pre>echo `date`</pre>", "<pre>echo `date`</pre>".withModelMarkupRepaired(), "backticks in code are code")
    }

    @Test
    fun `code the model forgot to escape stays whole`() {
        assertEquals(
            "<pre><code class=\"language-cpp\">#include &lt;iostream&gt;\n&lt;b&gt;x&lt;/b&gt; &lt;div&gt; a &amp;&amp; b &lt; c</code></pre>",
            "<pre><code class=\"language-cpp\">#include <iostream>\n<b>x</b> <div> a && b &lt; c</code></pre>".withModelMarkupRepaired()
        )
        assertEquals("use List&lt;String&gt; or Map&lt;K, V> when a &lt; b", "use List<String> or Map<K, V> when a < b".withModelMarkupRepaired())
        assertEquals("Title\n<b>one</b> <a href=\"https://x.y\">two</a>", "<h1>Title</h1>\n<ul><li><b>one</b> <a href=\"https://x.y\">two</a></li></ul>".withModelMarkupRepaired())
    }

    @Test
    fun `plain text keeps the code too`() {
        assertEquals("#include <iostream>", "<pre>#include <iostream></pre>".withoutHtmlMarkup())
    }

    @Test
    fun `plain text keeps the words and drops the markup`() {
        assertEquals("a < b & c &lt; \"d\"", "<b>a</b> &lt; <i>b</i> &amp; c &amp;lt; &quot;d&quot;".withoutHtmlMarkup())
    }
}
