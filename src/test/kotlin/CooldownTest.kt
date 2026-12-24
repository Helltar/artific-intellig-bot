import com.helltar.aibot.command.Cooldown
import kotlin.test.*
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class CooldownTest {

    @Test
    fun `a key passes once per period, the others do not wait for it`() {
        val time = TestTimeSource()
        val cooldown = Cooldown<String>(60.seconds, time)

        assertTrue(cooldown.tryPass("a"))
        assertFalse(cooldown.tryPass("a"))
        assertTrue(cooldown.tryPass("b"))

        time += 59.seconds
        assertFalse(cooldown.tryPass("a"))

        time += 1.seconds
        assertTrue(cooldown.tryPass("a"), "a refused try must not start the period anew")
    }
}
