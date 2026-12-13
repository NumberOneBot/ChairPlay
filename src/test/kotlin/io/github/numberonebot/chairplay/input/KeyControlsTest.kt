package io.github.numberonebot.chairplay.input

import io.github.numberonebot.chairplay.phone.KnobInput
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_A
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_START
import org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE
import org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER
import org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE
import org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE
import org.lwjgl.glfw.GLFW.GLFW_KEY_Q
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_4
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT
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

    // A mouse button in a ChairPlay window acts by its binding, as a key (owner, 2026-12-12): the back button goes back by
    // default, the right one does nothing until bound.
    @Test
    fun `a window's mouse button acts by its binding`() {
        val keys = KeyControls(window = true) { ControlsConfig.DEFAULT }
        assertEquals(Control.Knob(KnobInput(back = true), false), keys.key(MouseButton.key(GLFW_MOUSE_BUTTON_4), GLFW_PRESS, 0))
        assertEquals(Control.Knob(KnobInput(), false), keys.key(MouseButton.key(GLFW_MOUSE_BUTTON_4), GLFW_RELEASE, 0))
        assertNull(keys.key(MouseButton.key(GLFW_MOUSE_BUTTON_RIGHT), GLFW_PRESS, 0))
        val bound = KeyControls(window = true) { ControlsConfig(mapOf(MouseButton(GLFW_MOUSE_BUTTON_RIGHT) to ControlAction.HOME)) }
        assertEquals(Control.Knob(KnobInput(home = true), false), bound.key(MouseButton.key(GLFW_MOUSE_BUTTON_RIGHT), GLFW_PRESS, 0))
    }

    // The game screens' brightness (owner, 2026-12-12): a step a press, and on every third repeat as the volume's.
    @Test
    fun `brightness keys step as the volume's do`() {
        val f9 = KeyBinding(org.lwjgl.glfw.GLFW.GLFW_KEY_F9, 0)
        val keys = KeyControls(ControlsConfig(mapOf(f9 to ControlAction.BRIGHTNESS_DOWN)))
        assertEquals(Control.BrightnessStep(-1), keys.key(f9.key, GLFW_PRESS, 0))
        assertNull(keys.key(f9.key, GLFW_REPEAT, 0))
        assertNull(keys.key(f9.key, GLFW_REPEAT, 0))
        assertEquals(Control.BrightnessStep(-1), keys.key(f9.key, GLFW_REPEAT, 0))
    }

    // Owner 2026-12-12: a binding shows or hides the controls window, as the settings' key does the settings.
    @Test
    fun `the controls window's key toggles it once a press`() {
        val f8 = KeyBinding(org.lwjgl.glfw.GLFW.GLFW_KEY_F8, 0)
        val keys = KeyControls(ControlsConfig(mapOf(f8 to ControlAction.CONTROLS)))
        assertEquals(Control.ControlsWindow, keys.key(f8.key, GLFW_PRESS, 0))
        assertNull(keys.key(f8.key, GLFW_REPEAT, 0))
        val alt = KeyControls(ControlsConfig(mapOf(f8 to ControlAction.ALTSCREEN_WINDOW)))
        assertEquals(Control.AltscreenWindow, alt.key(f8.key, GLFW_PRESS, 0))
    }

    // The cockpit cursor is the game's hook's (owner, 2026-12-12): its inputs do nothing in ChairPlay.
    @Test
    fun `the cockpit cursor's inputs do nothing in ChairPlay`() {
        val rb = PadButton(GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER)
        val keys = KeyControls(window = true) {
            ControlsConfig(mapOf(rb to ControlAction.CURSOR, MouseButton(GLFW_MOUSE_BUTTON_RIGHT) to ControlAction.CURSOR_TAP))
        }
        assertNull(keys.input(rb, true))
        assertNull(keys.key(MouseButton.key(GLFW_MOUSE_BUTTON_RIGHT), GLFW_PRESS, 0))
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

    // Owner 2026-12-13: a key to turn 3D audio on and off in a game.
    @Test
    fun `the 3D audio action presses its toggle`() {
        assertEquals(Control.HeadToggle, pressControl(ControlAction.HEAD))
    }
}
