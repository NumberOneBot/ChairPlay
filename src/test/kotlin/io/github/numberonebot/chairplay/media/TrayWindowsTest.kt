package io.github.numberonebot.chairplay.media

import org.junit.Assert.assertEquals
import org.junit.Test

/** TrayWindows: which windows go into the system tray and come back from it (window.tray). */
class TrayWindowsTest {
    private val moves = mutableListOf<String>()
    private val shown = mutableSetOf("main", "alt")
    private val tray = TrayWindows("main", listOf("alt"), { it in shown }) { window, on -> moves += if (on) "$window in" else "$window out" }

    // Each window minimizes on its own.
    @Test
    fun `a minimized window goes into the tray alone`() {
        tray.enabled = true

        tray.minimized("alt")
        tray.minimized("main")

        assertEquals(listOf("alt in", "main in"), moves)
    }

    // Hiding a window minimizes it first, and its minimize is heard once more: it moves once.
    @Test
    fun `a window already in the tray is not moved again`() {
        tray.enabled = true
        tray.minimized("main")

        tray.minimized("main")

        assertEquals(listOf("main in"), moves)
    }

    @Test
    fun `a click brings back what is in the tray, and the next takes every shown window there`() {
        tray.enabled = true
        tray.minimized("alt")

        tray.clicked()
        tray.clicked()

        assertEquals(listOf("alt in", "alt out", "main in", "alt in"), moves)
    }

    @Test
    fun `a click leaves a window closed by its close button where it is`() {
        tray.enabled = true
        shown -= "alt"

        tray.clicked()

        assertEquals(listOf("main in"), moves)
    }

    // The app's close takes every open window along; one that waits there already is not moved again.
    @Test
    fun `hiding all takes every shown window there, and a click brings them back`() {
        tray.enabled = true
        tray.minimized("alt")

        val hidden = tray.hideAll()
        tray.clicked()

        assertEquals(true, hidden)
        assertEquals(listOf("alt in", "main in", "alt out", "main out"), moves)
    }

    @Test
    fun `off, hiding all moves nothing and says so`() {
        assertEquals(false, tray.hideAll())
        assertEquals(emptyList<String>(), moves)
    }

    // A call or the AltScreen's trigger can bring a window back without the tray: minimized again, it goes there again.
    @Test
    fun `a window restored another way leaves the tray`() {
        tray.enabled = true
        tray.minimized("main")
        tray.minimized("alt")
        tray.restored("main")
        moves.clear()

        tray.minimized("main")
        tray.clicked()

        assertEquals(listOf("main in", "alt out", "main out"), moves)
    }

    @Test
    fun `off, nothing goes into the tray`() {
        tray.minimized("main")
        tray.clicked()

        assertEquals(emptyList<String>(), moves)
    }

    // The main window comes back last, so it takes the focus.
    @Test
    fun `turning it off brings back what is in the tray`() {
        tray.enabled = true
        tray.minimized("main")
        tray.minimized("alt")

        tray.enabled = false

        assertEquals(listOf("main in", "alt in", "alt out", "main out"), moves)
    }

    // The tray menu's items show a window: what waits in the tray comes back first, the main window last.
    @Test
    fun `restore brings back what waits, the main window last`() {
        tray.enabled = true
        tray.minimized("main")
        tray.minimized("alt")

        tray.restore()

        assertEquals(listOf("main in", "alt in", "alt out", "main out"), moves)
    }

    @Test
    fun `restore with nothing waiting moves nothing`() {
        tray.enabled = true

        tray.restore()

        assertEquals(emptyList<String>(), moves)
    }
}
