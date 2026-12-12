package io.github.numberonebot.chairplay.media

import io.github.numberonebot.chairplay.input.MouseButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_4
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_5
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_6
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_MIDDLE
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT

class WindowInputTest {
    // The mouse's right, middle, back, and forward buttons go to the bindings as keys do (owner, 2026-12-12); the left
    // button touches, and Windows reports no others.
    @Test
    fun `the mouse's buttons but the left one go to the bindings`() {
        for (button in listOf(GLFW_MOUSE_BUTTON_RIGHT, GLFW_MOUSE_BUTTON_MIDDLE, GLFW_MOUSE_BUTTON_4, GLFW_MOUSE_BUTTON_5)) {
            assertEquals("$button", MouseButton.key(button), mouseButtonKey(button))
        }
        assertNull(mouseButtonKey(GLFW_MOUSE_BUTTON_LEFT))
        assertNull(mouseButtonKey(GLFW_MOUSE_BUTTON_6))
    }
}
