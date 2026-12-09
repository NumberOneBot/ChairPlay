package io.github.numberonebot.chairplay.media.head

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log10

class MinimumPhaseTest {
    /** The level of [h] at [bin] of a 256-point grid, dB. */
    private fun level(h: FloatArray, bin: Int): Double {
        val re = DoubleArray(256) { if (it < h.size) h[it].toDouble() else 0.0 }
        val im = DoubleArray(256)
        MinimumPhase.fft(re, im, inverse = false)
        return 20 * log10(hypot(re[bin], im[bin]))
    }

    @Test
    fun `a flat response is a unit impulse`() {
        val h = MinimumPhase.design(DoubleArray(129), 64)
        assertEquals(1.0, h[0].toDouble(), 1e-9)
        for (i in 1 until 64) assertEquals(0.0, h[i].toDouble(), 1e-9)
    }

    @Test
    fun `a shelf is followed, its energy at the start`() {
        val h = MinimumPhase.design(DoubleArray(129) { if (it > 64) -20.0 else 0.0 }, 64)
        assertEquals(0.0, level(h, 16), 1.0)
        assertEquals(-20.0, level(h, 100), 1.5)
        val early = (0 until 8).sumOf { (h[it] * h[it]).toDouble() }
        val all = h.sumOf { (it * it).toDouble() }
        assertTrue(early > 0.9 * all)
        assertTrue(h.all { abs(it) < 2 })
    }
}
