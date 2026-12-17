package io.github.numberonebot.chairplay

import org.junit.Assert.assertEquals
import org.junit.Test

/** ModeTitle: drive mode in the AltScreen's title while its window shows, else the main window's; global controllers in the main window's. */
class ModeTitleTest {
    private val main = mutableListOf<String?>()
    private val alt = mutableListOf<String?>()
    private val title = ModeTitle(main = { main += it }, alt = { alt += it }, drive = "D", controllers = "C")

    @Test
    fun `drive mode goes to the AltScreen's title while the AltScreen is on`() {
        title.pass(drive = true, controllers = false, altscreenShown = true)
        assertEquals(listOf(null), main)
        assertEquals(listOf("D"), alt)
    }

    @Test
    fun `drive mode goes to the main title while the AltScreen is off`() {
        title.pass(drive = true, controllers = false, altscreenShown = false)
        assertEquals(listOf("D"), main)
        assertEquals(listOf(null), alt)
    }

    // Global controllers is the main window's business, never the AltScreen's (owner, 2026-11-30).
    @Test
    fun `global controllers stay in the main title with the AltScreen shown`() {
        title.pass(drive = false, controllers = true, altscreenShown = true)
        assertEquals(listOf("C"), main)
        assertEquals(listOf(null), alt)
    }

    @Test
    fun `both modes stand side by side in the main title without the AltScreen`() {
        title.pass(drive = true, controllers = true, altscreenShown = false)
        assertEquals(listOf("D · C"), main)
    }

    @Test
    fun `with the AltScreen shown drive mode goes there and global controllers stays`() {
        title.pass(drive = true, controllers = true, altscreenShown = true)
        assertEquals(listOf("C"), main)
        assertEquals(listOf("D"), alt)
    }

    @Test
    fun `no mode clears it`() {
        title.pass(drive = true, controllers = false, altscreenShown = false)
        title.pass(drive = false, controllers = false, altscreenShown = false)
        assertEquals(listOf("D", null), main)
    }

    @Test
    fun `the AltScreen turning on moves it there`() {
        title.pass(drive = true, controllers = false, altscreenShown = false)
        title.pass(drive = true, controllers = false, altscreenShown = true)
        assertEquals(listOf("D", null), main)
        assertEquals(listOf(null, "D"), alt)
    }

    // Owner 2026-12-12: the main title names the input profile in force, but Default.
    @Test
    fun `the main title names an input profile other than Default`() {
        title.pass(drive = false, controllers = false, altscreenShown = false, profile = "Default")
        title.pass(drive = false, controllers = false, altscreenShown = false, profile = "ETS2 Cursor")
        assertEquals(null, main[0])
        assertEquals(true, main[1]!!.contains("ETS2 Cursor"))
    }

    // Owner 2026-12-17: the profile kept to fewer keys is marked in the title, as on the Input page, and unmarked after.
    @Test
    fun `the main title changes while the profile is locked and comes back after`() {
        title.pass(drive = false, controllers = false, altscreenShown = false, profile = "ETS2")
        title.pass(drive = false, controllers = false, altscreenShown = false, profile = "ETS2", locked = true)
        title.pass(drive = false, controllers = false, altscreenShown = false, profile = "ETS2")
        assertEquals(3, main.size)
        assertEquals(false, main[0] == main[1])
        assertEquals(main[0], main[2])
    }

    // Owner 2026-12-12: a profile's own bindings say enough; global controllers shows on Default only.
    @Test
    fun `global controllers stays out of the title on a profile other than Default`() {
        title.pass(drive = false, controllers = true, altscreenShown = false, profile = "ETS2")
        assertEquals(false, main[0]!!.contains("C"))
    }

    // Each title set wakes the window loop, whose pass calls this again: a pass with nothing changed sets nothing.
    @Test
    fun `a pass with nothing changed sets no title`() {
        title.pass(drive = true, controllers = true, altscreenShown = true)
        title.pass(drive = true, controllers = true, altscreenShown = true)
        assertEquals(1, main.size)
        assertEquals(1, alt.size)
    }
}
