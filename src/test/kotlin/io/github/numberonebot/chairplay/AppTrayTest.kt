package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.input.ClientLease
import io.github.numberonebot.chairplay.media.VideoWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** AppTray: whether ChairPlay shows its own icon, and how windows come back from the tray. */
class AppTrayTest {
    private var now = 0L
    private val hosts = ClientLease { now }
    private var icons = 0
    private val main = VideoWindow(800, 480)
    private val controls = VideoWindow(207, 464, hideOnClose = true)
    private val tray = AppTray(main, listOf(controls), hosts) { _, _, _ -> icons++; AutoCloseable { icons-- } }

    @Test
    fun `off, no icon`() {
        tray.enabled(false)

        assertEquals(0, icons)
    }

    @Test
    fun `on, its own icon while no app keeps the tray`() {
        tray.enabled(true)

        assertEquals(1, icons)
    }

    @Test
    fun `a host keeping the tray takes the icon, and its lapsed lease gives it back`() {
        tray.enabled(true)
        hosts.update("ChairPlay Bridge", true)
        tray.sync()
        assertEquals(0, icons)

        now += 2_100_000_000L
        tray.sync()

        assertEquals(1, icons)
    }

    // While hosted the windows still go to the tray: a minimized one waits there and comes back.
    @Test
    fun `hosted, a minimized window still waits in the tray`() {
        tray.enabled(true)
        hosts.update("ChairPlay Bridge", true)
        tray.sync()

        controls.commands.minimizedChanged(true)
        tray.restore()

        assertEquals(true, controls.shownRequest.get())
    }

    // It comes back the way its key and trigger show it, so the window counts as shown again.
    @Test
    fun `a window back from the tray is shown as its trigger shows it`() {
        tray.enabled(true)
        controls.commands.minimizedChanged(true)

        tray.restore()

        assertEquals(true, controls.shownRequest.get())
    }

    @Test
    fun `the main window's close goes to the tray only while both settings are on`() {
        tray.enabled(true)
        assertFalse(tray.takesClose())

        tray.closes = true
        assertTrue(tray.takesClose())

        tray.enabled(false)
        assertFalse(tray.takesClose())
    }

    // With no icon to exit from, the close button has to end the app.
    @Test
    fun `the close ends the app while the system refuses the icon`() {
        val refused = AppTray(main, listOf(controls), hosts) { _, _, _ -> error("no tray") }
        refused.enabled(true)
        refused.closes = true

        assertFalse(refused.takesClose())
    }

    // A window minimized or waiting in the tray is not on screen: its key and the toolbar's trigger show it, not hide it.
    @Test
    fun `a minimized window counts as hidden for its trigger`() {
        val window = controls.asUiWindow()
        assertTrue(window.visible)

        controls.commands.minimizedChanged(true)
        assertFalse(window.visible)

        controls.commands.minimizedChanged(false)
        assertTrue(window.visible)
    }
}
