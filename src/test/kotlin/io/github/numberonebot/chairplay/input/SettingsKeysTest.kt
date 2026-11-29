package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE
import org.lwjgl.glfw.GLFW.GLFW_KEY_F1
import org.lwjgl.glfw.GLFW.GLFW_KEY_F2
import org.lwjgl.glfw.GLFW.GLFW_KEY_F12
import org.lwjgl.glfw.GLFW.GLFW_PRESS
import org.lwjgl.glfw.GLFW.GLFW_RELEASE

/** The settings' key: the way to them with the car button off (car.button). */
class SettingsKeysTest {
    @Test
    fun `F1 asks for the settings once per press`() {
        val keys = KeyControls()
        assertEquals(Control.Settings, keys.key(GLFW_KEY_F1, GLFW_PRESS, 0))
        assertNull(keys.key(GLFW_KEY_F1, GLFW_RELEASE, 0))
    }

    // Global shortcuts: F1 in a game is the game's help; the settings' key stays with ChairPlay's windows (owner, 2026-11-29).
    @Test
    fun `the settings' key is never a global shortcut, wherever it is bound`() {
        assertFalse(ControlsConfig.DEFAULT.globalKey(GLFW_KEY_F1, 0))
        assertTrue(ControlsConfig.DEFAULT.globalKey(GLFW_KEY_F12, 0))
        assertFalse(ControlsConfig.DEFAULT.globalKey(GLFW_KEY_ESCAPE, 0))
        val moved = ControlsConfig.parse("key.settings=F2")
        assertFalse(moved.globalKey(GLFW_KEY_F2, 0))
        assertTrue(moved.globalKey(GLFW_KEY_F1, 0))
    }

    // A file written before the action existed keeps its own F1.
    @Test
    fun `a file binding F1 elsewhere keeps it`() {
        val config = ControlsConfig.parse("key.siri=F1")
        assertEquals(Control.Siri, KeyControls(config).key(GLFW_KEY_F1, GLFW_PRESS, 0))
        assertEquals(emptyList<String>(), config.keys(ControlAction.SETTINGS))
    }
}
