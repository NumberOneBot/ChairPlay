package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.phone.KnobInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.*

/** A held input repeats its action: knob tilts press again, turns, zoom and volume step; nothing else repeats. */
class InputRepeatTest {
    private val left = Control.Knob(KnobInput(x = -127), false)
    private val leftAgain = Control.Knob(KnobInput(x = -127), false, again = true)

    private fun KeyControls.repeats(key: Int, times: Int) = (1..times).map { key(key, GLFW_REPEAT, 0) }

    @Test
    fun `a held tilt key presses again on every n-th repeat`() {
        val keys = KeyControls()
        assertEquals(left, keys.key(GLFW_KEY_LEFT, GLFW_PRESS, 0))
        assertEquals(listOf(null, null, leftAgain), keys.repeats(GLFW_KEY_LEFT, 3))
    }

    // Back acts once, as CarPlay takes it on its release (owner, 2026-12-01: its repeat dropped).
    @Test
    fun `a held back does not repeat`() {
        val keys = KeyControls()
        keys.key(GLFW_KEY_BACKSPACE, GLFW_PRESS, 0)
        assertEquals(listOf(null, null, null), keys.repeats(GLFW_KEY_BACKSPACE, 3))
    }

    @Test
    fun `a held select does not repeat`() {
        val keys = KeyControls()
        keys.key(GLFW_KEY_SPACE, GLFW_PRESS, 0)
        assertEquals(listOf(null, null, null), keys.repeats(GLFW_KEY_SPACE, 3))
    }

    private var now = 0L
    private val padLeft = PadButton(GLFW_GAMEPAD_BUTTON_DPAD_LEFT)

    private fun KeyControls.held(untilMillis: Long): List<Control> {
        val out = mutableListOf<Control>()
        while (now < untilMillis * 1_000_000) {
            now += 1_000_000
            out += joystickRepeats().map { it.second }
        }
        return out
    }

    @Test
    fun `a held joystick input repeats as a key after half a second`() {
        val keys = KeyControls().apply { clock = { now } }
        assertEquals(left, keys.input(padLeft, true))
        assertTrue(keys.held(499).isEmpty())
        // Repeats 30 a second from 0.5 s, a tilt pressing again on every third: three by 0.6 s.
        assertEquals(listOf(leftAgain), keys.held(600).filterNotNull().take(1))
    }

    @Test
    fun `the joystick repeat follows its delay and rate`() {
        val dir = java.nio.file.Files.createTempDirectory("joystick-repeat")
        val file = ControlsFile(dir)
        assertEquals(500 to 30, file.read().let { it.joystickRepeatDelay to it.joystickRepeatRate })
        assertTrue(file.save(mapOf("joystick.repeat.delay" to "200", "joystick.repeat.rate" to "10")) is ControlsSave.Saved)
        val keys = KeyControls(file.read()).apply { clock = { now } }
        keys.input(padLeft, true)
        assertTrue(keys.held(199).isEmpty())
        // From 0.2 s, 10 a second: the third repeat, and with it the tilt again, at 0.4 s.
        assertTrue(keys.held(399).filterNotNull().isEmpty())
        assertEquals(listOf(leftAgain), keys.held(400).filterNotNull())
        assertTrue(file.save(mapOf("joystick.repeat.rate" to "0")) is ControlsSave.Refused)
    }

    @Test
    fun `a joystick input let go repeats no more`() {
        val keys = KeyControls().apply { clock = { now } }
        keys.input(padLeft, true)
        keys.input(padLeft, false)
        assertTrue(keys.held(2000).isEmpty())
    }

    @Test
    fun `a repeat lets go of the input's own hold and takes it again, another's hold kept`() {
        val holds = KnobOwners()
        holds.apply("other", Control.Knob(KnobInput(select = true), false))
        holds.apply("mine", left)
        val again = holds.apply("mine", leftAgain)
        assertEquals(listOf(KnobInput(select = true), KnobInput(select = true, x = -127)), again.map { it.input })
        assertNull(again.firstOrNull { it.momentary })
    }
}
