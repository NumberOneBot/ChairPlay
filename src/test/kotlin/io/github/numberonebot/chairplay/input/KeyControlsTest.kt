package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.phone.KnobInput
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_A
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_START
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class KeyControlsTest {
    private val start = PadButton(GLFW_GAMEPAD_BUTTON_START)
    private val config = ControlsConfig(ControlsConfig.DEFAULT.bindings + (start to ControlAction.SETTINGS))

    @Test
    fun `a bound input holds and lets go as a key does`() {
        val keys = KeyControls(config)
        assertEquals(Control.Knob(KnobInput(select = true), false), keys.input(PadButton(GLFW_GAMEPAD_BUTTON_A), true))
        assertEquals(Control.Knob(KnobInput(), false), keys.input(PadButton(GLFW_GAMEPAD_BUTTON_A), false))
    }

    @Test
    fun `an input bound to nothing does nothing`() {
        assertNull(KeyControls(config).input(JoyButton("g", 3), true))
    }

    @Test
    fun `the settings' action needs ChairPlay's focus from a joystick`() {
        var focused = false
        val keys = KeyControls(config).apply { windowFocused = { focused } }
        assertNull(keys.input(start, true))
        assertNull(keys.input(start, false))
        focused = true
        assertEquals(Control.Settings, keys.input(start, true))
    }
}
