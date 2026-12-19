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

    private fun axis(vararg value: Float) = raw(wheel, axes = floatArrayOf(0f, 0f, 0f, *value))

    /** One poll per value, the way the window loop reads a device. */
    private fun JoystickInputs.polls(source: Fake, vararg values: Float) = values.forEach { source.present = listOf(axis(it)); pass() }

    private fun Fake.armed(value: Float): Pair<JoystickInputs, java.util.concurrent.CompletableFuture<String?>> {
        present = listOf(axis(value))
        val inputs = JoystickInputs(this)
        return inputs to inputs.capture().also { inputs.pass() }
    }

    @Test
    fun `a pedal is named with its rest once it has settled`() {
        val source = Fake()
        val (inputs, future) = source.armed(-1f)
        inputs.polls(source, -1f, -1f, -1f)
        assertFalse(future.isDone)
        inputs.polls(source, 0.2f)
        assertEquals("Joy $wheel Axis 3+ rest -1", future.getNow("none"))
    }

    @Test
    fun `a pedal released from held is not taken on the way, and a fresh press after it settled is`() {
        val source = Fake()
        val (inputs, future) = source.armed(0.8f)
        inputs.polls(source, 0.8f, 0.4f, 0f, -0.5f, -1f)
        assertFalse(future.isDone)
        inputs.polls(source, -1f, -1f, -1f)
        assertFalse(future.isDone)
        inputs.polls(source, 0.2f)
        assertEquals("Joy $wheel Axis 3+ rest -1", future.getNow("none"))
    }

    // A Logitech G29's pedals rest at +1 and go to -1 when pressed.
    @Test
    fun `a pedal resting at plus one is named with that rest`() {
        val source = Fake()
        val (inputs, future) = source.armed(1f)
        inputs.polls(source, 1f, 1f, 1f)
        assertFalse(future.isDone)
        inputs.polls(source, -0.2f)
        assertEquals("Joy $wheel Axis 3- rest 1", future.getNow("none"))
    }

    @Test
    fun `a stick resting off centre and a pedal resting short of its end settle to their rests`() {
        val stick = Fake()
        val (stickInputs, stickFuture) = stick.armed(0.11f)
        stickInputs.polls(stick, 0.11f, 0.11f, 0.11f, 0.9f)
        assertEquals("Joy $wheel Axis 3+ rest 0", stickFuture.getNow("none"))
        val pedal = Fake()
        val (pedalInputs, pedalFuture) = pedal.armed(-0.85f)
        pedalInputs.polls(pedal, -0.85f, -0.85f, -0.85f, 0.3f)
        assertEquals("Joy $wheel Axis 3+ rest -1", pedalFuture.getNow("none"))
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
        source.present = listOf(
            pad(padGuid, axes = floatArrayOf(0f, 0f, 0f, 0f, -1f, 1f)),
            raw(padGuid, axes = floatArrayOf(0f, 0f, 0f, 0f, -1f, 1f)),
        )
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
