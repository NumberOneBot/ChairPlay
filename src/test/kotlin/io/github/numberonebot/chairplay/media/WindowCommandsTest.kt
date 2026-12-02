package io.github.numberonebot.chairplay.media

import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinUser
import io.github.numberonebot.chairplay.platform.FakeWindowHooks
import io.github.numberonebot.chairplay.platform.TitleBarLook
import org.junit.Assert.*
import org.junit.Test
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window
import org.lwjgl.glfw.Callbacks.glfwFreeCallbacks

class WindowCommandsTest {
    @Test fun `saved and live topmost requests affect only their window without changing its placement`() {
        assertTrue(glfwInit())
        val windows = mutableListOf<Long>()
        try {
            repeat(2) { windows += hiddenWindow() }
            val first = windows[0]
            val second = windows[1]
            val tracker = PlacementTracker(first, false)
            val before = tracker.placement()
            var wakes = 0
            val commands = WindowCommands({ wakes++ }, FakeWindowHooks())
            assertFalse(topmost(first))
            assertFalse(topmost(second))
            commands.setAlwaysOnTop(true)
            commands.open(first)
            assertTrue(topmost(first))
            assertFalse(topmost(second))
            assertEquals(GLFW_FALSE, glfwGetWindowAttrib(first, GLFW_VISIBLE))
            Thread { commands.setAlwaysOnTop(false) }.apply { start(); join() }
            assertTrue(topmost(first))
            commands.apply(first, tracker)
            assertFalse(topmost(first))
            assertEquals(before, tracker.placement())
            assertEquals(2, wakes)
            commands.setAlwaysOnTop(true)
            commands.setAlwaysOnTop(false)
            commands.apply(first, tracker)
            assertFalse(topmost(first))
        } finally {
            windows.forEach { glfwFreeCallbacks(it); glfwDestroyWindow(it) }
            glfwTerminate()
        }
    }

    // Any thread may ask for the flash; the window loop applies it on the GL thread at its next pass, once.
    @Test fun `a flash reaches the hooks on the next pass`() {
        assertTrue(glfwInit())
        val window = hiddenWindow()
        try {
            val hooks = FakeWindowHooks()
            val commands = WindowCommands({}, hooks)
            commands.flash(true)
            assertEquals(emptyList<Pair<Long, Boolean>>(), hooks.flashes)
            commands.apply(window, PlacementTracker(window, false))
            assertEquals(listOf(window to true), hooks.flashes)
            commands.apply(window, PlacementTracker(window, false))
            assertEquals(listOf(window to true), hooks.flashes)
        } finally {
            glfwFreeCallbacks(window)
            glfwDestroyWindow(window)
            glfwTerminate()
        }
    }

    // The title bar takes the page's look only while the settings page shows; over CarPlay it stays dark, and a look
    // saved while the page shows applies at once (owner, 2026-12-02).
    @Test fun `the title bar takes the page's look only while the page shows`() {
        val hooks = FakeWindowHooks()
        val commands = WindowCommands({}, hooks)
        val light = TitleBarLook(ground = 0xF2F2F7)
        commands.titleBar(light)
        commands.showTitleBar(7L, pageShown = false)
        commands.showTitleBar(7L, pageShown = true)
        commands.showTitleBar(7L, pageShown = true)
        commands.titleBar(TitleBarLook.DARK)
        commands.showTitleBar(7L, pageShown = true)
        commands.titleBar(light)
        commands.showTitleBar(7L, pageShown = false)
        assertEquals(
            listOf("titleBarLook(7, ${TitleBarLook.DARK})", "titleBarLook(7, $light)", "titleBarLook(7, ${TitleBarLook.DARK})"),
            hooks.calls,
        )
    }

    // With the flag off the title bar keeps the theme's look over CarPlay too, as before 2026-12-02.
    @Test fun `with dark over CarPlay off the title bar keeps the page's look`() {
        val hooks = FakeWindowHooks()
        val commands = WindowCommands({}, hooks, darkOverCarPlay = false)
        val light = TitleBarLook(ground = 0xF2F2F7)
        commands.titleBar(light)
        commands.showTitleBar(7L, pageShown = true)
        commands.showTitleBar(7L, pageShown = false)
        assertEquals(listOf("titleBarLook(7, $light)"), hooks.calls)
    }

    // A pass gives the window's ground for the picture's clear: the title bar's light ground, black without one.
    @Test fun `a pass gives the title bar's ground, black without one`() {
        assertTrue(glfwInit())
        val window = hiddenWindow()
        try {
            val hooks = FakeWindowHooks()
            val commands = WindowCommands({}, hooks)
            assertEquals(0x000000, commands.apply(window, PlacementTracker(window, false)))
            hooks.ground = 0xF3F3F3
            assertEquals(0xF3F3F3, commands.apply(window, PlacementTracker(window, false), pageShown = true))
            // CarPlay's picture keeps black around it, whatever the title bar shows.
            assertEquals(0x000000, commands.apply(window, PlacementTracker(window, false), pageShown = false))
        } finally {
            glfwFreeCallbacks(window)
            glfwDestroyWindow(window)
            glfwTerminate()
        }
    }

    // A window that opens under the page has the page's title bar and ground from its first frame, before any pass:
    // the web view takes a while to come, and the window started black under a light theme (owner, 2026-12-02).
    @Test fun `a window opening under the page has the page's look at once`() {
        assertTrue(glfwInit())
        val window = hiddenWindow()
        try {
            val hooks = FakeWindowHooks()
            val commands = WindowCommands({}, hooks)
            val light = TitleBarLook(ground = 0xF2F2F7)
            commands.titleBar(light)
            commands.open(window, pageShown = true)
            assertEquals(listOf("titleBarLook($window, $light)"), hooks.calls)
            hooks.ground = 0xF2F2F7
            assertEquals(0xF2F2F7, commands.ground(window, pageShown = true))
            assertEquals(0x000000, commands.ground(window, pageShown = false))
        } finally {
            glfwFreeCallbacks(window)
            glfwDestroyWindow(window)
            glfwTerminate()
        }
    }

    private fun hiddenWindow(): Long {
        glfwDefaultWindowHints()
        glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)
        return glfwCreateWindow(800, 480, "Window state test", 0, 0).also { assertNotEquals(0L, it) }
    }

    private fun topmost(window: Long): Boolean =
        User32.INSTANCE.GetWindowLong(HWND(Pointer(glfwGetWin32Window(window))), WinUser.GWL_EXSTYLE) and 0x8 != 0
}
