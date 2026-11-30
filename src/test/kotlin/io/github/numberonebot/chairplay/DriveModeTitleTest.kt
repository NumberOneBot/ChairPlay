package io.github.numberonebot.chairplay

import org.junit.Assert.assertEquals
import org.junit.Test

/** DriveModeTitle: drive mode in one window's title, the AltScreen's while it is on, else the main window's. */
class DriveModeTitleTest {
    private val main = mutableListOf<String?>()
    private val alt = mutableListOf<String?>()
    private val title = DriveModeTitle(main = { main += it }, alt = { alt += it }, text = "M")

    @Test
    fun `drive mode goes to the AltScreen's title while the AltScreen is on`() {
        title.pass(drive = true, altscreenOn = true)
        assertEquals(listOf(null), main)
        assertEquals(listOf("M"), alt)
    }

    @Test
    fun `drive mode goes to the main title while the AltScreen is off`() {
        title.pass(drive = true, altscreenOn = false)
        assertEquals(listOf("M"), main)
        assertEquals(listOf(null), alt)
    }

    @Test
    fun `drive mode off clears it`() {
        title.pass(drive = true, altscreenOn = false)
        title.pass(drive = false, altscreenOn = false)
        assertEquals(listOf("M", null), main)
    }

    @Test
    fun `the AltScreen turning on moves it there`() {
        title.pass(drive = true, altscreenOn = false)
        title.pass(drive = true, altscreenOn = true)
        assertEquals(listOf("M", null), main)
        assertEquals(listOf(null, "M"), alt)
    }

    // Each title set wakes the window loop, whose pass calls this again: a pass with nothing changed sets nothing.
    @Test
    fun `a pass with nothing changed sets no title`() {
        title.pass(drive = true, altscreenOn = true)
        title.pass(drive = true, altscreenOn = true)
        assertEquals(1, main.size)
        assertEquals(1, alt.size)
    }
}
