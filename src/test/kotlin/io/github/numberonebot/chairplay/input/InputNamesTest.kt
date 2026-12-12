package io.github.numberonebot.chairplay.input

import org.lwjgl.glfw.GLFW.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InputNamesTest {
    private val guid = "030000006d04000072c2000000000000"

    @Test
    fun `every name reads back as written`() {
        val names = listOf(
            "Pad A", "Pad Start", "Pad Left", "Pad LT", "Pad RT", "Pad LeftX+", "Pad LeftY-", "Pad RightX", "Pad LeftStick", "Pad RightStick",
            "Joy $guid Button 3", "Joy $guid Hat 0 Up", "Joy $guid Axis 2+ rest -1", "Joy $guid Axis 1- rest 0", "Joy $guid Axis 4 rest 0",
        )
        for (name in names) {
            val binding = InputNames.parse(name) ?: error("no binding for $name")
            assertEquals(name, InputNames.name(binding))
        }
        assertEquals(JoyAxis(guid, 2, 1, -1f), InputNames.parse("joy $guid axis 2+ REST -1"))
        // The mouse's buttons but the left one, which touches (owner, 2026-12-12).
        for (name in listOf("Mouse Right", "Mouse Middle", "Mouse Back", "Mouse Forward")) {
            assertEquals(name, InputNames.name(InputNames.parse(name) ?: error("no binding for $name")))
        }
        assertEquals(MouseButton(GLFW_MOUSE_BUTTON_4), InputNames.parse("mouse back"))
        assertNull(InputNames.parse("Mouse Left"))
        assertNull(InputNames.parse("Mouse 6"))
        val key = InputNames.parse("Ctrl+F5") ?: error("no key")
        assertEquals(key, InputNames.parse(InputNames.name(key)))
    }

    @Test
    fun `a pedal resting at -1 is not pressed at rest`() {
        assertEquals(0f, axisProgress(-1f, -1f, 1))
        assertTrue(axisProgress(0.1f, -1f, 1) > 0.5f)
        assertEquals(-0.5f, axisProgress(-0.5f, 0f, 0))
    }

    @Test
    fun `an axis button presses past half and lets go below 40 percent`() {
        val button = AxisButton()
        assertEquals(listOf(null, true, null, false), listOf(0.3f, 0.55f, 0.45f, 0.39f).map(button::update))
    }

    @Test
    fun `an unknown word is no input`() {
        assertNull(InputNames.parse("Pad Z"))
        assertNull(InputNames.parse("Joy x Button"))
    }
}
