package io.github.numberonebot.chairplay.platform.windows

import io.github.numberonebot.chairplay.platform.MenuItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TrayMenu and TrayClicks: the tray icon's menu lines and the clicks the icon counts. */
class TrayMenuTest {
    private val picked = mutableListOf<String>()
    private fun item(label: String, on: Boolean = true) = MenuItem(label, available = { on }) { picked += label }

    // TrackPopupMenu returns 0 when nothing was chosen, so ids start at 1; a separator lies between groups.
    @Test
    fun `groups become lines with a separator between them, ids from 1`() {
        val menu = TrayMenu(listOf(listOf(item("Settings"), item("AltScreen", on = false)), listOf(item("Exit"))))

        assertEquals(listOf("1 Settings on", "2 AltScreen off", "-", "3 Exit on"), menu.lines.map { line ->
            line?.let { (id, item) -> "$id ${item.label} ${if (item.available()) "on" else "off"}" } ?: "-"
        })
    }

    @Test
    fun `an empty group adds no separator`() {
        val menu = TrayMenu(listOf(emptyList(), listOf(item("Exit"))))

        assertEquals(1, menu.lines.size)
    }

    @Test
    fun `the chosen id picks its item, and 0 picks nothing`() {
        val menu = TrayMenu(listOf(listOf(item("Settings"), item("Controls")), listOf(item("Exit"))))

        assertTrue(menu.picked(2))
        assertFalse(menu.picked(0))

        assertEquals(listOf("Controls"), picked)
    }

    // A double click is two clicks to Windows; the second does nothing more, as one click shows or hides the windows.
    @Test
    fun `a click counts, and a double click's second does not`() {
        val clicks = TrayClicks()

        assertTrue(clicks.message(TrayClicks.WM_LBUTTONUP))
        assertFalse(clicks.message(TrayClicks.WM_LBUTTONDBLCLK))
        assertFalse(clicks.message(TrayClicks.WM_LBUTTONUP))
        assertTrue(clicks.message(TrayClicks.WM_LBUTTONUP))
        assertFalse(clicks.message(0x0200))
    }
}
