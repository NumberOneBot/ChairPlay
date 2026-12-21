package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.media.DecodedFrame
import io.github.numberonebot.chairplay.media.FramePool
import org.bytedeco.javacpp.BytePointer
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class BgraConverterTest {
    private fun solid(width: Int, height: Int, y: Int, u: Int, v: Int): DecodedFrame {
        val frame = FramePool().acquire(width, height)
        for (i in 0 until frame.y.capacity()) frame.y.put(i, y.toByte())
        for (i in 0 until frame.u.capacity()) frame.u.put(i, u.toByte())
        for (i in 0 until frame.v.capacity()) frame.v.put(i, v.toByte())
        return frame
    }

    private fun first(converter: BgraConverter, frame: DecodedFrame): IntArray {
        val out = converter.convert(frame, converter.buffer(frame.width, frame.height))
        return IntArray(4) { out.get(it).toInt() and 0xFF }
    }

    @Test
    fun `sws_scale gets four planes and four strides`() {
        // sws_scale reads four entries of each array whatever the format; shorter ones can crash the process.
        swsPlanes(BytePointer(1L)).use { planes ->
            assertEquals(4L, planes.capacity())
            for (i in 1L..3L) assertTrue(planes.get(BytePointer::class.java, i)?.isNull ?: true)
        }
        swsStrides(5120).use { strides ->
            assertEquals(4L, strides.capacity())
            assertEquals(listOf(5120, 0, 0, 0), (0L..3L).map { strides.get(it) })
        }
    }

    @Test
    fun `limited black and white become full range`() {
        BgraConverter().use { converter ->
            val black = first(converter, solid(64, 64, 16, 128, 128))
            assertEquals(listOf(0, 0, 0, 255), black.toList())
            val white = first(converter, solid(64, 64, 235, 128, 128))
            for (c in 0..2) assertTrue("channel $c was ${white[c]}", white[c] in 253..255)
            assertEquals(255, white[3])
        }
    }

    @Test
    fun `BT 709 red`() {
        BgraConverter().use { converter ->
            val px = first(converter, solid(64, 64, 63, 102, 240))
            assertTrue("R was ${px[2]}", px[2] >= 250)
            assertTrue("G was ${px[1]}", px[1] <= 5)
            assertTrue("B was ${px[0]}", px[0] <= 5)
        }
    }

    @Test
    fun `odd sizes convert`() {
        BgraConverter().use { converter ->
            val out = converter.convert(solid(801, 481, 16, 128, 128), converter.buffer(801, 481))
            assertEquals(801 * 481 * 4, out.capacity())
            assertTrue(out.isDirect)
        }
    }

    @Test
    fun `every column converts at a width that is no multiple of 8`() {
        BgraConverter().use { converter ->
            val w = 788
            val h = 578
            val out = converter.convert(solid(w, h, 235, 128, 128), converter.buffer(w, h))
            for (y in listOf(0, h / 2, h - 1)) for (x in w - 12 until w) {
                val green = out.get((y * w + x) * 4 + 1).toInt() and 0xFF
                assertTrue("pixel $x,$y green was $green", green >= 253)
            }
            // Black with a white last column: each column lands where it was.
            val edge = solid(w, h, 16, 128, 128)
            for (y in 0 until h) edge.y.put(y * w + w - 1, 235.toByte())
            val lit = converter.convert(edge, converter.buffer(w, h))
            fun green(x: Int, y: Int) = lit.get((y * w + x) * 4 + 1).toInt() and 0xFF
            for (y in listOf(0, h / 2, h - 1)) {
                assertTrue("last column was ${green(w - 1, y)}", green(w - 1, y) >= 200)
                assertTrue("column ${w - 3} was ${green(w - 3, y)}", green(w - 3, y) <= 5)
            }
        }
    }

    @Test
    fun `the first and last rows convert at a height that is no multiple of 16`() {
        BgraConverter().use { converter ->
            val w = 784
            val h = 570
            val out = converter.convert(solid(w, h, 16, 128, 128), converter.buffer(w, h))
            for (y in listOf(0, 1, h - 2, h - 1)) for (x in listOf(0, w / 2, w - 1)) {
                val px = (0..3).map { out.get((y * w + x) * 4 + it).toInt() and 0xFF }
                assertEquals("pixel $x,$y", listOf(0, 0, 0, 255), px)
            }
        }
    }

    @Test
    fun `colour space is set up once per size and survives a size change`() {
        BgraConverter().use { converter ->
            repeat(5) { first(converter, solid(64, 64, 16, 128, 128)) }
            assertEquals(1, converter.setups)
            val white = first(converter, solid(32, 48, 235, 128, 128))
            assertEquals(2, converter.setups)
            for (c in 0..2) assertTrue("channel $c was ${white[c]}", white[c] in 253..255)
            assertEquals(listOf(0, 0, 0, 255), first(converter, solid(32, 48, 16, 128, 128)).toList())
            assertEquals(2, converter.setups)
        }
    }

    @Test
    fun `buffer is reused while the size holds`() {
        BgraConverter().use { converter ->
            val a = converter.buffer(64, 32)
            assertTrue(a === converter.buffer(64, 32))
            assertEquals(64 * 32 * 4, converter.buffer(64, 32).capacity())
            assertEquals(16 * 16 * 4, converter.buffer(16, 16).capacity())
        }
    }
}
