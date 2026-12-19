package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.WindowSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

// The game screens' look (owner, 2026-12-12): the brightness always, and a pill for 2 s after a volume or brightness
// step, at 480 lines 220 x 46, 16 from the top, centred, scaled by the picture's height; off, no pill.
class GameOsdTest {
    private val looks = mutableListOf<Pair<Int, GamePill?>>()
    private val hides = mutableListOf<() -> Unit>()
    private var size = WindowSize(800, 480)
    private var style: PillPainter.Style? = PillPainter.Style.PILL
    private var percent = GameBrightness.FULL
    private val osd = GameOsd({ size }, { b, p -> looks += b to p }, { style }, { _, hide -> hides += hide }, { percent })

    @Test
    fun `a volume step shows the pill, gone 2 s after the last`() {
        osd.volume(62, muted = false)
        val pill = looks.last().second!!
        assertEquals(listOf(220, 46, 290, 16), listOf(pill.width, pill.height, pill.x, pill.y))
        osd.volume(65, muted = false)
        hides.first()()  // the first step's hide, overtaken by the second
        assertNotNull(looks.last().second)
        hides.last()()
        assertNull(looks.last().second)
    }

    @Test
    fun `the pill scales with the picture's height`() {
        size = WindowSize(1600, 960)
        percent = 70
        osd.brightness(min = 50)
        val pill = looks.last().second!!
        assertEquals(listOf(440, 92, 580, 32), listOf(pill.width, pill.height, pill.x, pill.y))
        assertEquals(70, looks.last().first)
    }

    @Test
    fun `the brightness held is applied without a pill, and kept under the next one`() {
        percent = 80
        osd.held()
        assertEquals(80 to null, looks.last())
        osd.volume(50, muted = true)
        assertEquals(80, looks.last().first)
    }

    // Owner 2026-12-12: the volume stepped down to nothing kept the speaker's icon.
    @Test
    fun `the volume at nothing shows as muted`() {
        osd.volume(40, muted = true)
        val muted = looks.last().second!!.bgra
        osd.volume(0, muted = false)
        assertEquals(muted, looks.last().second!!.bgra)
    }

    // Owner 2026-12-12: a MacBook's notch, at 480 lines 220 x 40 on the top edge, its fillets 12 into the edge each side.
    @Test
    fun `the notch sits on the top edge, flaring into it`() {
        style = PillPainter.Style.NOTCH
        osd.volume(62, muted = false)
        val notch = looks.last().second!!
        assertEquals(listOf(244, 40, 278, 0), listOf(notch.width, notch.height, notch.x, notch.y))
        fun alpha(x: Int, y: Int) = notch.bgra.get((y * notch.width + x) * 4 + 3).toInt() and 255
        assertEquals(255, alpha(5, 0))  // the flare along the edge, a cusp at its very end
        assertEquals(0, alpha(0, 20))  // beside the body, under the flare
        // The body's bottom: drawn at 1280 lines its 40 are 106.67, so its last row here is a soft edge, the one above solid.
        assertEquals(255, alpha(122, 38))
    }

    // Owner 2026-12-12: at the minimum the brightness bar is empty, not half full.
    @Test
    fun `the brightness bar runs from the minimum to full`() {
        fun barStart() = looks.last().second!!.let { it.bgra.get((23 * it.width + 53) * 4).toInt() and 255 }
        percent = 30
        osd.brightness(min = 30)
        assertNotEquals(255, barStart())
        percent = 35
        osd.brightness(min = 30)
        assertEquals(255, barStart())
    }

    // Owner 2026-12-13: Binaural 3D switched shows its name and a switch, on or off, in the volume's pill, for 2 s.
    @Test
    fun `Binaural 3D switched shows its own pill, on or off`() {
        osd.head(true)
        val on = looks.last().second!!
        assertEquals(listOf(220, 46, 290, 16), listOf(on.width, on.height, on.x, on.y))
        osd.head(false)
        assertNotEquals(on.bgra, looks.last().second!!.bgra)
        hides.last()()
        assertNull(looks.last().second)
    }

    @Test
    fun `off shows no pill but keeps the brightness`() {
        style = null
        percent = 60
        osd.brightness(min = 50)
        assertEquals(60 to null, looks.last())
    }
}
