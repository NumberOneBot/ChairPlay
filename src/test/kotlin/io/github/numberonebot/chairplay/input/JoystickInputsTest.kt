package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.phone.KnobInput
import org.lwjgl.glfw.GLFW.*
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class JoystickInputsTest {
    private val wheel = "030000006d04000072c2000000000000"
    private val padGuid = "0300000045e0000000000000"

    private class Fake(var present: List<Joystick> = emptyList()) : JoystickSource {
        override fun present() = present
    }

    private fun pad(guid: String, vararg down: Int, axes: FloatArray = FloatArray(6)) =
        Joystick(guid, "Pad", true, BooleanArray(15) { it in down }, IntArray(0), axes)

    private fun raw(guid: String, vararg down: Int, axes: FloatArray = FloatArray(0), hats: IntArray = IntArray(0)) =
        Joystick(guid, "Wheel", false, BooleanArray(96) { it in down }, hats, axes)

    @Test
    fun `a gamepad's A selects and lets go`() {
        val source = Fake()
        val inputs = JoystickInputs(source)
        val keys = KeyControls(ControlsConfig.DEFAULT)
        fun send() = inputs.pass().changes.mapNotNull { (binding, down) -> keys.input(binding, down) }
        source.present = listOf(pad(padGuid))
        assertEquals(emptyList<Any>(), send())
        source.present = listOf(pad(padGuid, GLFW_GAMEPAD_BUTTON_A))
        assertEquals(listOf(Control.Knob(KnobInput(select = true), false)), send())
        assertEquals(emptyList<Any>(), send())
        source.present = listOf(pad(padGuid))
        assertEquals(listOf(Control.Knob(KnobInput(), false)), send())
    }

    @Test
    fun `an unplugged joystick lets go of what it held`() {
        val source = Fake(listOf(pad(padGuid, GLFW_GAMEPAD_BUTTON_A)))
        val inputs = JoystickInputs(source)
        assertEquals(listOf(PadButton(GLFW_GAMEPAD_BUTTON_A) to true), inputs.pass().changes)
        source.present = emptyList()
        assertEquals(listOf(PadButton(GLFW_GAMEPAD_BUTTON_A) to false), inputs.pass().changes)
        assertFalse(inputs.any)
    }

    @Test
    fun `a mapped wheel acts once`() {
        // GLFW lists a mapped device as its gamepad state and as its raw buttons: each binding fires once.
        // Pad A selects, Joy button 0 goes back, Joy button 1 is bound to nothing.
        val bindings = ControlsConfig.DEFAULT.bindings.filterKeys { it !is PadButton || it.button != GLFW_GAMEPAD_BUTTON_A } +
            (PadButton(GLFW_GAMEPAD_BUTTON_A) to ControlAction.SELECT) + (JoyButton(wheel, 0) to ControlAction.BACK)
        val keys = KeyControls(ControlsConfig(bindings))
        val source = Fake(listOf(pad(wheel, GLFW_GAMEPAD_BUTTON_A), raw(wheel, 0, 1)))
        val inputs = JoystickInputs(source)
        fun send() = inputs.pass().changes.mapNotNull { (binding, down) -> keys.input(binding, down) }
        val first = send()
        assertEquals(2, first.size)
        assertEquals(setOf(Control.Knob(KnobInput(select = true), false), Control.Knob(KnobInput(back = true), false)), first.toSet())
        assertEquals(emptyList<Any>(), send())
    }

    @Test
    fun `two gamepads pressing A are one press until both let go`() {
        val source = Fake(listOf(pad("a", GLFW_GAMEPAD_BUTTON_A), pad("b", GLFW_GAMEPAD_BUTTON_A)))
        val inputs = JoystickInputs(source)
        assertEquals(listOf(PadButton(GLFW_GAMEPAD_BUTTON_A) to true), inputs.pass().changes)
        source.present = listOf(pad("a"), pad("b", GLFW_GAMEPAD_BUTTON_A))
        assertEquals(emptyList<Any>(), inputs.pass().changes)
        source.present = listOf(pad("a"), pad("b"))
        assertEquals(listOf(PadButton(GLFW_GAMEPAD_BUTTON_A) to false), inputs.pass().changes)
    }

    @Test
    // A wheel's paddles read 0 until first moved after the app starts, half way for their rest at -1 (owner, 2026-12-01).
    fun `an axis not moved since its device appeared is at rest`() {
        val paddle = JoyAxis(wheel, 6, 1, -1f)
        val source = Fake(listOf(raw(wheel, axes = FloatArray(8))))
        val inputs = JoystickInputs(source, { listOf(paddle) })
        repeat(3) {
            val still = inputs.pass()
            assertEquals(emptyList<Any>(), still.changes)
            assertEquals(0f, still.axes.getValue(paddle))
        }
        source.present = listOf(raw(wheel, axes = FloatArray(8) { if (it == 6) -1f else 0f }))
        assertEquals(emptyList<Any>(), inputs.pass().changes)
        source.present = listOf(raw(wheel, axes = FloatArray(8) { if (it == 6) 0.6f else 0f }))
        assertEquals(listOf(paddle to true), inputs.pass().changes)
    }

    @Test
    fun `a pedal at rest minus one presses past half and the devices are listed`() {
        val pedal = JoyAxis(wheel, 2, 1, -1f)
        val source = Fake(listOf(raw(wheel, axes = floatArrayOf(0f, -1f, -1f))))
        val inputs = JoystickInputs(source, { listOf(pedal) })
        val rest = inputs.pass()
        assertEquals(emptyList<Any>(), rest.changes)
        assertEquals(0f, rest.axes.getValue(pedal))
        source.present = listOf(raw(wheel, axes = floatArrayOf(0f, -1f, 0.2f)))
        val pressed = inputs.pass()
        assertEquals(listOf(pedal to true), pressed.changes)
        assertTrue(pressed.axes.getValue(pedal) > 0.5f)
        assertEquals(mapOf(wheel to "Wheel"), inputs.devices())
        assertTrue(inputs.any)
    }

    @Test
    fun `a hat direction is a press of its own`() {
        val source = Fake(listOf(raw(wheel, hats = intArrayOf(GLFW_HAT_UP or GLFW_HAT_RIGHT))))
        val inputs = JoystickInputs(source)
        assertEquals(setOf(JoyHat(wheel, 0, GLFW_HAT_UP) to true, JoyHat(wheel, 0, GLFW_HAT_RIGHT) to true), inputs.pass().changes.toSet())
    }
}
