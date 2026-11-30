package io.github.numberonebot.chairplay

import org.junit.Assert.assertEquals
import org.junit.Test

/** ModeTitle: drive mode and global controllers in one window's title, the AltScreen's while it is on, else the main window's. */
class ModeTitleTest {
    private val main = mutableListOf<String?>()
    private val alt = mutableListOf<String?>()
    private val title = ModeTitle(main = { main += it }, alt = { alt += it }, drive = "D", controllers = "C")

    @Test
    fun `drive mode goes to the AltScreen's title while the AltScreen is on`() {
        title.pass(drive = true, controllers = false, altscreenOn = true)
        assertEquals(listOf(null), main)
        assertEquals(listOf("D"), alt)
    }

    @Test
    fun `drive mode goes to the main title while the AltScreen is off`() {
        title.pass(drive = true, controllers = false, altscreenOn = false)
        assertEquals(listOf("D"), main)
        assertEquals(listOf(null), alt)
    }

    @Test
    fun `global controllers show as drive mode does`() {
        title.pass(drive = false, controllers = true, altscreenOn = false)
        assertEquals(listOf("C"), main)
    }

    @Test
    fun `both modes stand side by side`() {
        title.pass(drive = true, controllers = true, altscreenOn = true)
        assertEquals(listOf("D · C"), alt)
    }

    @Test
    fun `no mode clears it`() {
        title.pass(drive = true, controllers = false, altscreenOn = false)
        title.pass(drive = false, controllers = false, altscreenOn = false)
        assertEquals(listOf("D", null), main)
    }

    @Test
    fun `the AltScreen turning on moves it there`() {
        title.pass(drive = true, controllers = false, altscreenOn = false)
        title.pass(drive = true, controllers = false, altscreenOn = true)
        assertEquals(listOf("D", null), main)
        assertEquals(listOf(null, "D"), alt)
    }

    // Each title set wakes the window loop, whose pass calls this again: a pass with nothing changed sets nothing.
    @Test
    fun `a pass with nothing changed sets no title`() {
        title.pass(drive = true, controllers = true, altscreenOn = true)
        title.pass(drive = true, controllers = true, altscreenOn = true)
        assertEquals(1, main.size)
        assertEquals(1, alt.size)
    }
}
