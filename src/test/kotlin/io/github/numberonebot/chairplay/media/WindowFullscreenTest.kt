package io.github.numberonebot.chairplay.media

import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinUser
import io.github.numberonebot.chairplay.config.ScreenArea
import io.github.numberonebot.chairplay.config.WindowPlacement
import io.github.numberonebot.chairplay.input.Size
import io.github.numberonebot.chairplay.platform.windows.WindowsWindowHooks
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.glfw.Callbacks.glfwFreeCallbacks

class WindowFullscreenTest {
    private val hooks = WindowsWindowHooks()

    private fun size(window: Long): Size {
        val w = IntArray(1)
        val h = IntArray(1)
        glfwGetWindowSize(window, w, h)
        return Size(w[0], h[0])
    }

    private fun topmost(window: Long): Boolean =
        User32.INSTANCE.GetWindowLong(HWND(Pointer(hooks.nativeHandle(window))), WinUser.GWL_EXSTYLE) and WS_EX_TOPMOST != 0

    @Test fun `uses display containing most of the window`() {
        val screens = listOf(ScreenArea(-1920, 0, 1920, 1080), ScreenArea(0, 0, 2560, 1440))
        assertEquals(0, fullscreenMonitor(ScreenArea(-900, 100, 1000, 600), screens))
        assertEquals(1, fullscreenMonitor(ScreenArea(-100, 100, 1000, 600), screens))
        assertNull(fullscreenMonitor(ScreenArea(0, 0, 800, 480), emptyList()))
    }

    // The graphics driver shows a GL window that covers its monitor exactly past Windows, without the page in it. One
    // pixel more and Windows puts them together. CarPlay's picture needs no page and keeps the monitor's own size.
    @Test fun `full screen holds the page a pixel past the monitor, and CarPlay exactly on it`() = withWindow { window, tracker ->
        glfwPollEvents()
        val saved = tracker.placement()
        val fullscreen = WindowFullscreen(hooks)
        fullscreen.toggle()
        fullscreen.update(window, tracker, uiShown = true)
        glfwPollEvents()
        val monitor = glfwGetVideoMode(glfwGetWindowMonitor(window))!!
        val exact = Size(monitor.width(), monitor.height())
        assertEquals(exact.copy(height = exact.height + 1), size(window))

        fullscreen.update(window, tracker, uiShown = false)
        glfwPollEvents()
        assertEquals(exact, size(window))

        fullscreen.update(window, tracker, uiShown = true)
        glfwPollEvents()
        assertNotEquals("the settings stay in full screen", 0L, glfwGetWindowMonitor(window))
        assertEquals(exact.copy(height = exact.height + 1), size(window))

        fullscreen.toggle()
        fullscreen.update(window, tracker, uiShown = true)
        glfwPollEvents()
        assertEquals(0L, glfwGetWindowMonitor(window))
        assertEquals(saved, tracker.placement())
        assertEquals(Size(saved.width, saved.height), size(window))
    }

    // A link or folder opened from the page comes up over it; CarPlay stays above other windows.
    @Test fun `full screen lets other windows over the page, not over CarPlay`() = withWindow { window, tracker ->
        val fullscreen = WindowFullscreen(hooks)
        fullscreen.toggle()
        fullscreen.update(window, tracker, uiShown = true)
        assertFalse(topmost(window))
        fullscreen.update(window, tracker, uiShown = false)
        assertTrue(topmost(window))
        glfwSetWindowAttrib(window, GLFW_FLOATING, GLFW_TRUE)
        fullscreen.update(window, tracker, uiShown = true)
        assertTrue("Always on top holds over the page too", topmost(window))
    }

    @Test fun `a window left in full screen goes back there at once, once`() = withWindow { window, tracker ->
        glfwShowWindow(window)
        glfwPollEvents()
        val fullscreen = WindowFullscreen(hooks)
        fullscreen.reopen()
        assertTrue("closed before it went back, it still opens in full screen next time", fullscreen.kept(window))
        fullscreen.update(window, tracker, uiShown = true)
        glfwPollEvents()
        assertNotEquals(0L, glfwGetWindowMonitor(window))
        assertTrue(fullscreen.kept(window))

        fullscreen.toggle()
        fullscreen.update(window, tracker)
        fullscreen.update(window, tracker)
        glfwPollEvents()
        assertEquals(0L, glfwGetWindowMonitor(window))
        assertFalse(fullscreen.kept(window))
    }

    // GLFW shows a hidden window as it takes full screen: an AltScreen turned off, or a window in the tray, would pop up.
    @Test fun `a hidden or minimized window waits to be shown before it goes back to full screen`() = withWindow { window, tracker ->
        val fullscreen = WindowFullscreen(hooks)
        fullscreen.reopen()
        fullscreen.update(window, tracker)
        assertEquals(0L, glfwGetWindowMonitor(window))

        glfwShowWindow(window)
        glfwIconifyWindow(window)
        glfwPollEvents()
        fullscreen.update(window, tracker)
        assertEquals(0L, glfwGetWindowMonitor(window))

        glfwRestoreWindow(window)
        glfwPollEvents()
        fullscreen.update(window, tracker)
        assertNotEquals(0L, glfwGetWindowMonitor(window))
    }

    @Test fun `a window opens in the full screen it was left in, and hands it over as it closes`() {
        assumeOpenGl()
        val window = VideoWindow(800, 480, WindowPlacement(100, 100, 800, 480, maximized = false, fullscreen = true))
        var left: WindowPlacement? = null
        window.onPlacement = { left = it }
        var passes = 0
        runWindows(window, pass = { if (++passes == 5) window.close(); 0.01 })

        assertNotEquals(Size(800, 480), window.framebufferSize)
        assertEquals(window.placement, left)
    }

    // A window that stays hidden leaves ChairPlay running unseen, and the next start says it is already running.
    @Test fun `a window shows as it opens, however it was left`() {
        assumeOpenGl()
        val seen = listOf(false to false, true to false, false to true, true to true).associateWith { (maximized, fullscreen) ->
            val window = VideoWindow(800, 480, WindowPlacement(100, 100, 800, 480, maximized, fullscreen))
            var left: WindowPlacement? = null
            window.onPlacement = { left = it }
            var passes = 0
            var shows = false
            runWindows(window, pass = {
                if (++passes == 5) {
                    shows = User32.INSTANCE.IsWindowVisible(HWND(Pointer(window.commands.nativeWindow)))
                    window.close()
                }
                0.01
            })
            assertEquals("still maximized, or in full screen, as it closes", window.placement, left)
            shows
        }
        assertEquals("(maximized, fullscreen) to shown", emptySet<Any>(), seen.filterValues { !it }.keys)
    }

    /** Skips the test where the picture's window cannot open, as on a build server with no graphics card. */
    private fun assumeOpenGl() {
        assumeTrue("no GLFW", glfwInit())
        try {
            glfwDefaultWindowHints()
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3)
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3)
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE)
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)
            val window = glfwCreateWindow(64, 64, "OpenGL test", 0, 0)
            assumeTrue("no OpenGL 3.3 core window", window != 0L)
            glfwDestroyWindow(window)
        } finally {
            glfwTerminate()
        }
    }

    private fun withWindow(test:(Long, PlacementTracker) -> Unit) {
        assertTrue(glfwInit())
        try {
            glfwDefaultWindowHints()
            glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)
            val window = glfwCreateWindow(800, 480, "Fullscreen test", 0, 0)
            assertNotEquals(0L, window)
            try {
                glfwSetWindowPos(window, 100, 100)
                test(window, PlacementTracker(window, false))
            } finally {
                glfwFreeCallbacks(window)
                glfwDestroyWindow(window)
            }
        } finally {
            glfwTerminate()
        }
    }

    @Test fun `native fullscreen preserves normal and maximized placement`() {
        assertTrue(glfwInit())
        try {
            for (maximized in listOf(false, true)) {
                glfwDefaultWindowHints()
                glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
                glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)
                val window = glfwCreateWindow(800, 480, "Fullscreen test", 0, 0)
                assertNotEquals(0L, window)
                try {
                    glfwSetWindowPos(window, 100, 100)
                    val tracker = PlacementTracker(window, false)
                    if (maximized) glfwMaximizeWindow(window)
                    glfwPollEvents()
                    val saved = tracker.placement()
                    val fullscreen = WindowFullscreen(hooks)
                    fullscreen.toggle()
                    fullscreen.update(window, tracker)
                    glfwPollEvents()
                    assertNotEquals(0L, glfwGetWindowMonitor(window))
                    assertEquals(saved, tracker.placement())
                    fullscreen.toggle()
                    fullscreen.update(window, tracker)
                    glfwPollEvents()
                    assertEquals(0L, glfwGetWindowMonitor(window))
                    assertEquals(saved, tracker.placement())
                    assertEquals(if (maximized) GLFW_TRUE else GLFW_FALSE, glfwGetWindowAttrib(window, GLFW_MAXIMIZED))
                } finally {
                    glfwFreeCallbacks(window)
                    glfwDestroyWindow(window)
                }
            }
        } finally {
            glfwTerminate()
        }
    }
}

private const val WS_EX_TOPMOST = 0x0008
