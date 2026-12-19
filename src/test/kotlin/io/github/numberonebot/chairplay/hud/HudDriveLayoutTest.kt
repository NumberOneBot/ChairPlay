package io.github.numberonebot.chairplay.hud

import io.github.numberonebot.chairplay.drive.GaugeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HudDriveLayoutTest {
    private val w = 1280f
    private val h = 480f

    // In drive mode the route and the song fit between the wells.
    // The song sits over the route, equally tall, two margins apart.
    @Test
    fun `the song and the route share the room between the wells, the song on top`() {
        val (wellsEnd, wellsStart) = GaugeLayout.between(w, h, 0f, smallWellScale(w, h))
        val (route, media) = driveSlots(w, h, route = 1f, media = 1f)
        for (slot in listOf(route, media)) {
            assertTrue("$slot", slot.left >= wellsEnd && slot.right <= wellsStart)
            assertTrue("$slot", slot.top >= 0f && slot.bottom <= h)
        }
        assertEquals(2 * GaugeLayout.margin(h), route.top - media.bottom, 0.01f)
        assertEquals(route.height, media.height, 0.01f)
        assertEquals(route.left, media.left, 0f)
        assertEquals(route.right, media.right, 0f)
    }

    // Small wells leave more room between them.
    @Test
    fun `small wells leave the route and the song more room`() {
        val (large, _) = driveSlots(w, h, route = 1f, media = 0f)
        val (small, _) = driveSlots(w, h, route = 1f, media = 0f, smallness = 1f)
        assertTrue(small.width > large.width)
        val (wellsEnd, wellsStart) = GaugeLayout.between(w, h, 1f, smallWellScale(w, h))
        assertTrue(small.left >= wellsEnd && small.right <= wellsStart)
    }

    // Small wells shrink until the song keeps its own size between them, in wide and tall windows alike.
    @Test
    fun `small wells leave the song its own size`() {
        for ((width, height) in listOf(1280f to 480f, 1440f to 540f, 1920f to 720f)) {
            val alone = mediaBox(width, height)
            val (_, slot) = driveSlots(width, height, route = 0f, media = 1f, smallness = 1f)
            assertEquals("$width x $height", 1f, fitScale(mediaBlockWidth(alone, height), alone.cover, slot), 1e-3f)
            assertTrue(smallWellScale(width, height) < 1f)
            // As far from the song as from the window's edges.
            val wellEdge = GaugeLayout.between(width, height, 1f, smallWellScale(width, height)).first
            val songLeft = (width - mediaBlockWidth(alone, height)) / 2
            assertEquals("$width x $height", GaugeLayout.margin(height), songLeft - wellEdge, 1e-2f)
        }
    }

    // Alone, either has the whole room; the song moves up as the route comes.
    @Test
    fun `either alone has the whole room, and the song moves up as the route comes`() {
        val (_, song) = driveSlots(w, h, route = 0f, media = 1f)
        val (road, _) = driveSlots(w, h, route = 1f, media = 0f)
        assertEquals(song.top, road.top, 0.01f)
        assertEquals(song.bottom, road.bottom, 0.01f)
        val (_, halfway) = driveSlots(w, h, route = 0.5f, media = 1f)
        val (_, above) = driveSlots(w, h, route = 1f, media = 1f)
        assertTrue(song.bottom > halfway.bottom && halfway.bottom > above.bottom)
        assertEquals(song.top, above.top, 0.01f)
    }

    // The song's lines take a column 1.5 covers wide, alone and between the wells, so drive mode only scales the block.
    @Test
    fun `the song's lines are 1_5 covers wide, alone or in drive mode`() {
        val alone = mediaBox(w, h)
        assertEquals(1.5f * alone.cover, mediaBlockWidth(alone, h) - alone.cover - MEDIA_GAP * h, 0.01f)
    }

    // A block shrinks to fit its slot, keeping its shape, and never grows past its own size.
    @Test
    fun `a block shrinks to fit its slot and never grows`() {
        val slot = HudRect(0f, 0f, 300f, 200f)
        assertEquals(0.5f, fitScale(600f, 100f, slot), 1e-6f)
        assertEquals(0.4f, fitScale(100f, 500f, slot), 1e-6f)
        assertEquals(1f, fitScale(100f, 100f, slot), 0f)
    }
}
