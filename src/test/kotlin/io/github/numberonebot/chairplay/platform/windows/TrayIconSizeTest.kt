package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.Platform
import com.sun.jna.Pointer
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class TrayIconSizeTest {
    // The tray icon is made at the start, before GLFW makes the process aware of the display scale: a thread that is
    // not aware is told 96 dpi, and the 16-pixel icon it took was blurred up at 200 % (2026-11-30).
    @Test
    fun `the tray icon has the display scale's size on a thread that is not aware of it`() {
        assumeTrue(Platform.isWindows())
        val raw = WindowsRawApi.instance
        var scaled = 0
        Thread {
            raw.SetThreadDpiAwarenessContext(Pointer(-4))
            scaled = raw.GetSystemMetricsForDpi(49, raw.GetDpiForSystem())
        }.apply { start(); join() }

        var size = 0
        // As ChairPlay.exe's threads are until glfwInit: the test's java.exe is aware by its manifest, ChairPlay.exe not.
        Thread { raw.SetThreadDpiAwarenessContext(Pointer(-1)); size = trayIconSize() }.apply { start(); join() }

        assertEquals(scaled, size)
    }
}
