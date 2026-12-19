package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.*
import java.nio.file.Files
import java.nio.file.Path

class ControlsConfigDevicesTest {
    private fun dirWith(vararg lines: String): Path = Files.createTempDirectory("chairplay-controls").also {
        if (lines.isNotEmpty()) Files.writeString(it.resolve(ControlsConfig.FILE), lines.joinToString("") { line -> "$line\n" })
    }

    @Test
    fun `gamepad defaults are bindings`() {
        assertEquals(ControlAction.SELECT, ControlsConfig.DEFAULT.bindings[PadButton(GLFW_GAMEPAD_BUTTON_A)])
        assertEquals(ControlAction.ALTSCREEN_ZOOM_IN, ControlsConfig.DEFAULT.bindings[PadButton(GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER)])
        assertEquals(ControlAction.GAUGES, ControlsConfig.DEFAULT.bindings[PadButton(GLFW_GAMEPAD_BUTTON_BACK)])
        assertEquals(ControlAction.THROTTLE, ControlsConfig.DEFAULT.driveBindings[PadAxis(GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER, 1)])
        assertEquals(ControlAction.STEERING, ControlsConfig.DEFAULT.driveBindings[PadAxis(GLFW_GAMEPAD_AXIS_LEFT_X, 0)])
    }

    @Test
    fun `a drive action shares the arrows with the knob`() {
        val up = KeyBinding(GLFW_KEY_UP, 0)

        assertEquals(ControlAction.KNOB_UP, ControlsConfig.DEFAULT.bindings[up])
        assertEquals(ControlAction.THROTTLE, ControlsConfig.DEFAULT.driveBindings[up])
        assertEquals(ControlAction.DRIVE, ControlsConfig.DEFAULT.bindings[KeyBinding(GLFW_KEY_F5, 0)])
    }

    // Drive mode on F5, the controls window on F2 (owner, 2026-12-19)
    @Test
    fun `the controls window shows or hides on F2`() {
        assertEquals(ControlAction.CONTROLS, ControlsConfig.DEFAULT.bindings[KeyBinding(GLFW_KEY_F2, 0)])
    }

    @Test
    fun `steering takes only an axis`() {
        val error = runCatching { ControlsConfig.load(dirWith("key.steering = Space")) }.exceptionOrNull()

        assertTrue(error?.message.orEmpty(), "key.steering" in error?.message.orEmpty())
        val sign0 = runCatching { ControlsConfig.load(dirWith("key.throttle = Pad LeftX")) }.exceptionOrNull()
        assertTrue(sign0?.message.orEmpty(), "key.throttle" in sign0?.message.orEmpty())
    }

    // A game's cockpit cursor (owner, 2026-12-12): its inputs come from a game's profile, none by default; Move takes a
    // whole stick, both its axes in one input.
    @Test
    fun `the cockpit cursor's actions load from a game's profile`() {
        val loaded = ControlsConfig.load(
            dirWith("key.cursor = Mouse Right, Pad RB", "key.cursor.tap = Pad RS", "key.cursor.move = Pad RightStick"),
        )

        assertEquals(ControlAction.CURSOR, loaded.bindings[MouseButton(GLFW_MOUSE_BUTTON_RIGHT)])
        assertEquals(ControlAction.CURSOR, loaded.bindings[PadButton(GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER)])
        assertEquals(ControlAction.CURSOR_TAP, loaded.bindings[PadButton(GLFW_GAMEPAD_BUTTON_RIGHT_THUMB)])
        assertEquals(ControlAction.CURSOR_MOVE, loaded.bindings[PadStick(PadStick.RIGHT)])
        assertTrue(runCatching { ControlsConfig.load(dirWith("key.cursor.move = Pad A")) }.isFailure)
        assertTrue(runCatching { ControlsConfig.load(dirWith("key.select = Pad RightStick")) }.isFailure)
        for (action in listOf(ControlAction.CURSOR, ControlAction.CURSOR_TAP, ControlAction.CURSOR_MOVE)) {
            assertEquals(emptyList<String>(), ControlsConfig.DEFAULT.keys(action))
        }
    }

    // A game's actions are a profile's, not Default's: input.properties leaves them out (owner, 2026-12-12).
    @Test
    fun `a game's actions are written in a profile's file, not in input_properties`() {
        val keys = { template: io.github.numberonebot.chairplay.config.ConfigTemplate -> template.blocks.flatMap { it.entries.map { (key) -> key } } }
        assertTrue("key.cursor" !in keys(CONTROLS_TEMPLATE))
        assertTrue(listOf("key.cursor", "key.cursor.tap", "key.cursor.move").all { it in keys(PROFILE_TEMPLATE) })
        assertTrue("key.select" in keys(PROFILE_TEMPLATE))
    }

    @Test
    fun `a wheel's names load`() {
        val guid = "030000006d04000072c2000000000000"
        val loaded = ControlsConfig.load(dirWith("key.select = Joy $guid Button 5", "key.steering = Joy $guid Axis 0 rest 0"))

        assertEquals(ControlAction.SELECT, loaded.bindings[JoyButton(guid, 5)])
        assertEquals(ControlAction.STEERING, loaded.driveBindings[JoyAxis(guid, 0, 0, 0f)])
    }

    @Test
    fun `one input twice in one map stops the start but not across the two`() {
        assertTrue(runCatching { ControlsConfig.load(dirWith("key.throttle = Pad RT", "key.brake = Pad RT")) }.isFailure)
        assertTrue(runCatching { ControlsConfig.load(dirWith("key.siri = Pad X", "key.home = Pad X")) }.isFailure)
        val loaded = ControlsConfig.load(dirWith("key.siri = Pad X", "key.throttle = Pad X"))
        assertEquals(ControlAction.THROTTLE, loaded.driveBindings[PadButton(GLFW_GAMEPAD_BUTTON_X)])
    }

    @Test
    fun `the gauges and car screen actions press their controls, the drive inputs none`() {
        assertEquals(Control.GaugesShow, pressControl(ControlAction.GAUGES_SHOW))
        assertEquals(Control.CarScreenToggle, pressControl(ControlAction.CAR_SCREEN))
        assertNull(pressControl(ControlAction.THROTTLE))
    }
}
