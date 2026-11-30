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

    private val a = PadButton(GLFW_GAMEPAD_BUTTON_A)
    private val wheelButton = JoyButton("g", 5)

    private fun unfocused(globalJoysticks: Boolean) =
        KeyControls(ControlsConfig(config.bindings + (wheelButton to ControlAction.JOYSTICKS_GLOBAL), globalJoysticks = globalJoysticks))
            .apply { windowFocused = { false } }

    @Test
    fun `a joystick does nothing over another app while global joysticks is off`() {
        assertNull(unfocused(false).input(a, true))
    }

    @Test
    fun `a joystick acts over another app while global joysticks is on`() {
        assertEquals(Control.Knob(KnobInput(select = true), false), unfocused(true).input(a, true))
    }

    @Test
    fun `the input that switches global joysticks acts over another app either way`() {
        assertEquals(Control.GlobalJoysticks, unfocused(false).input(wheelButton, true))
        assertEquals(Control.GlobalJoysticks, unfocused(true).input(wheelButton, true))
    }

    @Test
    fun `the settings' action stays out of other apps with global joysticks on`() {
        assertNull(unfocused(true).input(start, true))
    }
}
