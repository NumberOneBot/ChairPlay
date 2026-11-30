package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.*

class JoystickCaptureTest {
    private val wheel = "030000006d04000072c2000000000000"
    private val padGuid = "0300000045e0000000000000"

    private class Fake(var present: List<Joystick> = emptyList()) : JoystickSource {
        override fun present() = present
    }

    private fun pad(guid: String, vararg down: Int, axes: FloatArray = floatArrayOf(0f, 0f, 0f, 0f, -1f, -1f)) =
        Joystick(guid, "Pad", true, BooleanArray(15) { it in down }, IntArray(0), axes)

    private fun raw(guid: String, vararg down: Int, axes: FloatArray = FloatArray(0), hats: IntArray = IntArray(0)) =
        Joystick(guid, "Wheel", false, BooleanArray(96) { it in down }, hats, axes)

    @Test
    fun `the next fresh press is named and ends the wait`() {
        val source = Fake(listOf(raw(wheel)))
        val inputs = JoystickInputs(source)
        inputs.pass()
        val future = inputs.capture()
        inputs.pass()
        assertFalse(future.isDone)
        source.present = listOf(raw(wheel, 4))
        inputs.pass()
        assertEquals("Joy $wheel Button 4", future.getNow("none"))
    }

    @Test
    fun `a held button is not taken until pressed again`() {
        val source = Fake(listOf(raw(wheel, 4)))
        val inputs = JoystickInputs(source)
        inputs.pass()
        val future = inputs.capture()
        inputs.pass()
        assertFalse(future.isDone)
        source.present = listOf(raw(wheel))
        inputs.pass()
        assertFalse(future.isDone)
        source.present = listOf(raw(wheel, 4))
        inputs.pass()
        assertEquals("Joy $wheel Button 4", future.getNow("none"))
    }

    @Test
    fun `a pedal is named with its rest`() {
        val source = Fake(listOf(raw(wheel, axes = floatArrayOf(0f, 0f, 0f, -1f))))
        val inputs = JoystickInputs(source)
        val future = inputs.capture()
        inputs.pass()
        source.present = listOf(raw(wheel, axes = floatArrayOf(0f, 0f, 0f, 0.2f)))
        inputs.pass()
        assertEquals("Joy $wheel Axis 3+ rest -1", future.getNow("none"))
    }

    @Test
    fun `a pedal held when the wait starts is not taken when let go, but a fresh press then is`() {
        for (held in listOf(0.8f, -0.6f)) {
            // 0.8 and -0.6 are far from -1, 0 and 1: the pedal is not at rest, so it gives no rest to name until it settles.
            val source = Fake(listOf(raw(wheel, axes = floatArrayOf(0f, 0f, 0f, held))))
            val inputs = JoystickInputs(source)
            val future = inputs.capture()
            inputs.pass()
            source.present = listOf(raw(wheel, axes = floatArrayOf(0f, 0f, 0f, -1f)))
            inputs.pass()
            assertFalse("held at $held", future.isDone)
            source.present = listOf(raw(wheel, axes = floatArrayOf(0f, 0f, 0f, 0.2f)))
            inputs.pass()
            assertEquals("Joy $wheel Axis 3+ rest -1", future.getNow("none"))
        }
    }

    @Test
    fun `a stick axis pushed down is named by its direction`() {
        val source = Fake(listOf(raw(wheel, axes = floatArrayOf(0f, 0f))))
        val inputs = JoystickInputs(source)
        val future = inputs.capture()
        inputs.pass()
        source.present = listOf(raw(wheel, axes = floatArrayOf(0f, -0.9f)))
        inputs.pass()
        assertEquals("Joy $wheel Axis 1- rest 0", future.getNow("none"))
    }

    @Test
    fun `a mapped gamepad is named as a pad alone`() {
        val source = Fake(listOf(pad(padGuid), raw(padGuid)))
        val inputs = JoystickInputs(source)
        val button = inputs.capture()
        inputs.pass()
        source.present = listOf(pad(padGuid, GLFW_GAMEPAD_BUTTON_A), raw(padGuid, 0))
        inputs.pass()
        assertEquals("Pad A", button.getNow("none"))

        val trigger = inputs.capture()
        source.present = listOf(pad(padGuid), raw(padGuid))
        inputs.pass()
        source.present = listOf(pad(padGuid, axes = floatArrayOf(0f, 0f, 0f, 0f, -1f, 1f)), raw(padGuid, axes = floatArrayOf(0f, 0f, 0f, 0f, -1f, 1f)))
        inputs.pass()
        assertEquals("Pad RT", trigger.getNow("none"))
    }

    @Test
    fun `nothing acts while capturing and a held press does not fire after`() {
        val source = Fake(listOf(pad(padGuid)))
        val inputs = JoystickInputs(source)
        inputs.pass()
        val future = inputs.capture()
        inputs.pass()
        source.present = listOf(pad(padGuid, GLFW_GAMEPAD_BUTTON_A))
        val during = inputs.pass()
        assertEquals("Pad A", future.getNow("none"))
        assertTrue(during.changes.isEmpty())
        assertTrue(during.axes.isEmpty())
        assertTrue(inputs.pass().changes.isEmpty())
        source.present = listOf(pad(padGuid))
        assertTrue(inputs.pass().changes.none { it.second })
        source.present = listOf(pad(padGuid, GLFW_GAMEPAD_BUTTON_A))
        assertEquals(listOf(PadButton(GLFW_GAMEPAD_BUTTON_A) to true), inputs.pass().changes)
    }

    @Test
    fun `a button held before the wait is still let go for the action that had it`() {
        val source = Fake(listOf(pad(padGuid, GLFW_GAMEPAD_BUTTON_A)))
        val inputs = JoystickInputs(source)
        assertEquals(listOf(PadButton(GLFW_GAMEPAD_BUTTON_A) to true), inputs.pass().changes)
        inputs.capture()
        source.present = listOf(pad(padGuid))
        assertEquals(listOf(PadButton(GLFW_GAMEPAD_BUTTON_A) to false), inputs.pass().changes)
    }

    @Test
    fun `cancel and a new capture end the old wait with no name`() {
        val inputs = JoystickInputs(Fake())
        val first = inputs.capture()
        val second = inputs.capture()
        assertNull(first.getNow("none"))
        assertFalse(second.isDone)
        inputs.cancel()
        assertNull(second.getNow("none"))
    }
}
