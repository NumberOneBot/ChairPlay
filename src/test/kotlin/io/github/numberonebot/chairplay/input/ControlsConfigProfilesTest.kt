package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_A
import org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER
import org.lwjgl.glfw.GLFW.GLFW_KEY_F6
import org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER
import org.lwjgl.glfw.GLFW.GLFW_KEY_INSERT
import org.lwjgl.glfw.GLFW.GLFW_KEY_S
import java.nio.file.Files
import java.nio.file.Path

// The bindings in force are a profile's: the one another app holds, else the one chosen.
// Every other setting comes from input.properties.
class ControlsConfigProfilesTest {
    private val dir: Path = Files.createTempDirectory("chairplay-profile-config")

    private fun write(name: String, text: String) = Files.writeString(dir.resolve(name), text)

    @Test
    fun `the chosen profile binds the keys, input properties keeps the rest`() {
        write("input.properties", "input.profile=ets2\nkey.siri=F6\nwheel.action=none\n")
        write("input.ETS2.properties", "key.siri=Insert\n")

        val config = ControlsConfig.load(dir, gameProfile = null)

        assertEquals("ETS2", config.profile)
        assertFalse(config.fromGame)
        assertEquals(ControlAction.SIRI, config.bindings[KeyBinding(GLFW_KEY_INSERT, 0)])
        assertNull(config.bindings[KeyBinding(GLFW_KEY_F6, 0)])
        assertEquals(WheelAction.NONE, config.wheel)
    }

    @Test
    fun `a profile another app holds is in force, with both global switches on`() {
        write("input.properties", "global.enabled=false\nglobal.joysticks=false\n")
        write("input.ETS2.properties", "key.siri=Insert\n")

        val config = ControlsConfig.load(dir, gameProfile = "ETS2")

        assertEquals("ETS2", config.profile)
        assertTrue(config.fromGame)
        assertTrue(config.globalEnabled)
        assertTrue(config.globalJoysticks)
        assertEquals(ControlAction.SIRI, config.bindings[KeyBinding(GLFW_KEY_INSERT, 0)])
    }

    @Test
    fun `a profile with no file changes nothing`() {
        write("input.properties", "input.profile=Gone\nkey.siri=F6\n")

        val config = ControlsConfig.load(dir, gameProfile = "Nope")

        assertEquals("Default", config.profile)
        assertFalse(config.fromGame)
        assertFalse(config.globalEnabled)
        assertEquals(ControlAction.SIRI, config.bindings[KeyBinding(GLFW_KEY_F6, 0)])
    }

    @Test
    fun `a profile leaves an action it doesn't name at its defaults, and ignores other settings`() {
        write("input.properties", "input.profile=ETS2\nkey.home=F6\n")
        write("input.ETS2.properties", "wheel.action=none\n")

        val config = ControlsConfig.load(dir, gameProfile = null)

        assertEquals(ControlAction.SIRI, config.bindings[KeyBinding(GLFW_KEY_S, 0)])
        assertNull(config.bindings[KeyBinding(GLFW_KEY_F6, 0)])
        assertEquals(WheelAction.KNOB, config.wheel)
        assertEquals(listOf("wheel.action"), config.ignored)
    }

    // A cockpit cursor's profile held over a game's adds to it, its own inputs winning.
    // What the player bound for the game works with the cursor too, and the cursor's profile keeps no copy.
    @Test
    fun `a profile held over a game's adds to it, its own inputs first`() {
        write("input.properties", "")
        write("input.ETS2.properties", "key.select=KP_Enter\nkey.siri=Pad A\n")
        write("input.ETS2 Cursor.properties", "key.cursor=Pad RB\nkey.select=Pad A\n")
        val bindings = java.util.concurrent.atomic.AtomicReference(ControlsConfig.DEFAULT)
        try {
            GameProfile.select("ETS2", "ETS2 Cursor", dir, bindings::set) {}
            val both = bindings.get()
            assertEquals("ETS2 Cursor", both.profile)
            assertEquals("ETS2 Cursor", GameProfile.name)
            assertEquals(ControlAction.SELECT, both.bindings[KeyBinding(GLFW_KEY_KP_ENTER, 0)])
            assertEquals(ControlAction.SELECT, both.bindings[PadButton(GLFW_GAMEPAD_BUTTON_A)])
            assertEquals(ControlAction.CURSOR, both.bindings[PadButton(GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER)])
            assertEquals(listOf("Pad A"), both.keys(ControlAction.SELECT))  // the page shows the profile's own
            GameProfile.select("ETS2", null, dir, bindings::set) {}
            assertTrue(bindings.get().bindings[PadButton(GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER)] != ControlAction.CURSOR)
        } finally {
            GameProfile.select(null, null, dir, bindings::set) {}
        }
    }
}
