package io.github.numberonebot.chairplay.platform.windows

import io.github.numberonebot.chairplay.platform.MenuItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemMenuTest {
    private val picked = IntArray(3)
    private val menu = SystemMenu(listOf(
        MenuItem("Settings") { picked[0]++ },
        MenuItem("Controls") { picked[1]++ },
        MenuItem("AltScreen", available = { false }) { picked[2]++ },
    ))

    // Windows sends a menu item's id as WM_SYSCOMMAND, with its own low four bits.
    @Test
    fun `an item's command picks that item, whatever its low bits`() {
        assertTrue(menu.systemCommand(SystemMenu.id(1) or 0x3))

        assertEquals(listOf(0, 1, 0), picked.toList())
    }

    // SC_CLOSE and SC_MINIMIZE stay the window's own.
    @Test
    fun `Windows' own commands pass`() {
        assertFalse(menu.systemCommand(0xF060))
        assertFalse(menu.systemCommand(0xF020))

        assertEquals(listOf(0, 0, 0), picked.toList())
    }

    // Greyed as the menu opens: the AltScreen's item while there is no AltScreen.
    @Test
    fun `items say whether they are available`() {
        assertEquals(listOf(SystemMenu.id(0) to true, SystemMenu.id(1) to true, SystemMenu.id(2) to false), menu.enabled())
    }
}
