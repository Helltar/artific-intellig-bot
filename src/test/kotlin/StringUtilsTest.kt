import com.helltar.aibot.utils.StringUtils.singleLineTruncated
import com.helltar.aibot.utils.StringUtils.truncated
import kotlin.test.Test
import kotlin.test.assertEquals

class StringUtilsTest {

    @Test
    fun `collapses whitespace and newlines into single spaces`() {
        assertEquals("one two three", "one\n\ntwo\t  three".singleLineTruncated(100))
    }

    @Test
    fun `trims surrounding whitespace`() {
        assertEquals("text", "  text \n".singleLineTruncated(100))
    }

    @Test
    fun `returns string unchanged when within limit`() {
        assertEquals("short", "short".singleLineTruncated(5))
    }

    @Test
    fun `truncates with ellipsis when over limit`() {
        assertEquals("12345…", "1234567890".singleLineTruncated(5))
    }

    @Test
    fun `truncation applies to length after collapsing whitespace`() {
        assertEquals("a b…", "a\n\n\nb cd".singleLineTruncated(3))
        assertEquals("ab…", "ab😀cd".singleLineTruncated(3), "an emoji is not cut in half")
    }

    @Test
    fun `truncated fits the limit with the ellipsis and never cuts an emoji in half`() {
        assertEquals("12345", "12345".truncated(5))
        assertEquals("1234…", "123456".truncated(5))
        assertEquals("123…", "123😀56".truncated(5))
    }
}
