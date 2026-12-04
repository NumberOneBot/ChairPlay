package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.phone.KnobInput
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_A
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_START
import org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER
import org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE
import org.lwjgl.glfw.GLFW.GLFW_KEY_Q
import org.lwjgl.glfw.GLFW.GLFW_PRESS
import org.lwjgl.glfw.GLFW.GLFW_RELEASE
import org.lwjgl.glfw.GLFW.GLFW_REPEAT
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

    @Test
    fun `an action holds while any of its keys is down, and each change is told once`() {
        var told = 0
        val keys = KeyControls(config).apply { holdChanged = { told++ } }
        keys.key(GLFW_KEY_Q, GLFW_PRESS, 0)
        assertEquals(emptySet<ControlAction>(), keys.holding)
        keys.key(GLFW_KEY_ENTER, GLFW_PRESS, 0)
        keys.key(GLFW_KEY_ENTER, GLFW_REPEAT, 0)
        keys.key(GLFW_KEY_SPACE, GLFW_PRESS, 0)
        keys.key(GLFW_KEY_ENTER, GLFW_RELEASE, 0)
        assertEquals(setOf(ControlAction.SELECT), keys.holding)
        keys.key(GLFW_KEY_SPACE, GLFW_RELEASE, 0)
        assertEquals(emptySet<ControlAction>(), keys.holding)
        assertEquals(2, told)
    }

    @Test
    fun `a joystick input holds its action until let go, one that does not act holds nothing`() {
        assertEquals(emptySet<ControlAction>(), unfocused(false).apply { input(a, true) }.holding)
        val keys = KeyControls(config)
        keys.input(a, true)
        assertEquals(setOf(ControlAction.SELECT), keys.holding)
        keys.input(a, false)
        assertEquals(emptySet<ControlAction>(), keys.holding)
    }
}
