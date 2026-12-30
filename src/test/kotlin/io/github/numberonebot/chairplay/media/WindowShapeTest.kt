package io.github.numberonebot.chairplay.media

import io.github.numberonebot.chairplay.config.WindowSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.*

/** VideoWindow.setKeepsShape on a real window: free sides, and the picture's shape taken back. */
class WindowShapeTest {
    private val picture = WindowSize(800, 320) // wider than a screen, so a maximized window fitted to it would lose height

    @Test
    fun `free, the window keeps the size it has and any it is given`() = withWindow { owner, window ->
        owner.applyKeepsShape(window, false)
        glfwSetWindowSize(window, 700, 600)
        glfwPollEvents()

        assertEquals(null, owner.aspect)
        assertEquals(WindowSize(700, 600), size(window))
    }

    @Test
    fun `keeping the shape again fits the window to the picture by its width`() = withWindow { owner, window ->
        owner.applyKeepsShape(window, false)
        glfwSetWindowSize(window, 700, 600)
        glfwPollEvents()

        owner.applyKeepsShape(window, true)
        glfwPollEvents()

        assertEquals(picture, owner.aspect)
        assertEquals(WindowSize(700, 280), size(window))
    }

    // The settings page is in this window, so the switch is often turned with it maximized.
    @Test
    fun `a maximized window keeps filling the screen`() = withWindow { owner, window ->
        owner.applyKeepsShape(window, false)
        glfwMaximizeWindow(window)
        glfwPollEvents()
        val full = size(window)

        owner.applyKeepsShape(window, true)
        glfwPollEvents()

        assertEquals(GLFW_TRUE, glfwGetWindowAttrib(window, GLFW_MAXIMIZED))
        assertEquals(full, size(window))
    }

    // Another app's display can change the picture's size while the window is maximized.
    @Test
    fun `a maximized window keeps filling the screen as the picture changes shape`() = withWindow { owner, window ->
        glfwMaximizeWindow(window)
        glfwPollEvents()
        val full = size(window)

        owner.applyStream(window, WindowSize(1200, 400))
        glfwPollEvents()

        assertEquals(WindowSize(1200, 400), owner.aspect)
        assertEquals(full, size(window))
    }

    // A game's screen can have pixels lower than wide: the iPhone draws for them, so the window shows them so too.
    @Test
    fun `a picture of the same size with lower pixels makes the window lower`() = withWindow { owner, window ->
        owner.applyStream(window, picture, pixelAspect = 0.75)
        glfwPollEvents()

        assertEquals(picture, owner.stream)
        assertEquals(WindowSize(800, 240), owner.aspect)
        assertEquals(WindowSize(800, 240), size(window))

        owner.applyStream(window, picture)
        glfwPollEvents()

        assertEquals(picture, size(window))
    }

    private fun size(window: Long): WindowSize {
        val w = IntArray(1)
        val h = IntArray(1)
        glfwGetWindowSize(window, w, h)
        return WindowSize(w[0], h[0])
    }

    private fun withWindow(test: (VideoWindow, Long) -> Unit) {
        assertTrue(glfwInit())
        try {
            glfwDefaultWindowHints()
            glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)
            val window = glfwCreateWindow(picture.width, picture.height, "Shape test", 0, 0)
            assertNotEquals(0L, window)
            try {
                glfwSetWindowAspectRatio(window, picture.width, picture.height)
                test(VideoWindow(picture.width, picture.height, aspect = picture, stream = picture), window)
            } finally {
                glfwDestroyWindow(window)
            }
        } finally {
            glfwTerminate()
        }
    }
}
