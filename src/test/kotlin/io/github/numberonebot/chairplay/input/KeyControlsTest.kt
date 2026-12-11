package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.phone.KnobInput
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_A
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_START
import org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE
import org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER
import org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE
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

    private val a = PadButton(GLFW_GAMEPAD_BUTTON_A)

    private fun unfocused(globalJoysticks: Boolean) =
        KeyControls(ControlsConfig(config.bindings, globalJoysticks = globalJoysticks)).apply { windowFocused = { false } }

    @Test
    fun `a joystick does nothing over another app while global joysticks is off`() {
        assertNull(unfocused(false).input(a, true))
    }

    @Test
    fun `a joystick acts over another app while global joysticks is on`() {
        assertEquals(Control.Knob(KnobInput(select = true), false), unfocused(true).input(a, true))
    }

    // Settings is an action as any other: no exception of its own (owner, 2026-12-11).
    @Test
    fun `the settings' action acts over another app with global joysticks on`() {
        assertEquals(Control.Settings, unfocused(true).input(start, true))
        assertNull(unfocused(false).input(start, true))
    }

    // ChairPlay's windows select with Enter and go back with Esc whatever the bindings say; elsewhere Enter is the bindings'
    // (owner, 2026-12-11).
    @Test
    fun `a window's Enter selects and its Esc goes back whatever the bindings say`() {
        val bound = ControlsConfig.parse("key.siri = Enter\nkey.select = Space\nkey.back = Backspace")
        val window = KeyControls(window = true) { bound }
        assertEquals(KeyControls(bound).key(GLFW_KEY_SPACE, GLFW_PRESS, 0), window.key(GLFW_KEY_ENTER, GLFW_PRESS, 0))
        assertEquals(KeyControls(bound).key(GLFW_KEY_BACKSPACE, GLFW_PRESS, 0), window.key(GLFW_KEY_ESCAPE, GLFW_PRESS, 0))
        assertEquals(Control.Siri, KeyControls(bound).key(GLFW_KEY_ENTER, GLFW_PRESS, 0))
        assertNull(KeyControls().key(GLFW_KEY_ENTER, GLFW_PRESS, 0))
    }

    @Test
    fun `an action holds while any of its keys is down, and each change is told once`() {
        var told = 0
        val keys = KeyControls(window = true) { config }.apply { holdChanged = { told++ } }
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
