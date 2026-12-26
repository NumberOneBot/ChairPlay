package io.github.numberonebot.chairplay.media

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

class LoudnessTest {
    private val both = LoudnessSetting(on = true, treble = true)

    /** The volume's gain at [percent] of it (Volume.gain). */
    private fun gain(percent: Int) = (percent / 100f).let { it * it }

    /** How many decibels a tone of [hz] comes out above the volume's own gain. */
    private fun lift(hz: Double, percent: Int, setting: LoudnessSetting = both): Double {
        val rate = 48000
        val pcm = ShortArray(rate / 2) { (sin(2 * PI * hz * it / rate) * 16000).toInt().toShort() }
        val before = rms(pcm)
        Loudness(rate, 1) { setting }.apply(pcm, gain(percent) to gain(percent), 1f to 1f)
        return 20 * log10(rms(pcm) / before / gain(percent))
    }

    // The second half, once the filters have settled.
    private fun rms(s: ShortArray) = sqrt(s.drop(s.size / 2).sumOf { it.toDouble() * it } / (s.size / 2))

    @Test fun `bass and treble rise as the volume goes down, and not from 80 percent`() {
        for ((hz, whole) in listOf(60.0 to 12.0, 8000.0 to 10.0)) {
            assertEquals(whole, lift(hz, 2), .3)
            assertEquals(whole, lift(hz, 5), .3)
            assertEquals(whole * .933, lift(hz, 10), .3)
            assertEquals(whole * .4, lift(hz, 50), .3)
            assertEquals(0.0, lift(hz, 80), .05)
            assertEquals(0.0, lift(hz, 100), .05)
        }
        assertTrue(lift(1000.0, 10) < 1)
    }

    @Test fun `without treble only the bass rises`() {
        val bass = LoudnessSetting(on = true, treble = false)
        assertEquals(11.2, lift(60.0, 10, bass), .3)
        assertEquals(0.0, lift(8000.0, 10, bass), .1)
    }

    @Test fun `off leaves the sound to the caller`() {
        val pcm = ByteArray(4096) { it.toByte() }
        val same = pcm.copyOf()
        assertFalse(Loudness(48000, 2) { LoudnessSetting.OFF }.apply(pcm, pcm.size, .1f to .1f, 1f to 1f))
        assertArrayEquals(same, pcm)
    }

    /** The worst input for a filter is the sign of its reversed impulse response: the peak is then its gains' sum. */
    @Test fun `the loudest music never passes full scale`() {
        for (rate in listOf(44100, 48000)) for (percent in 1..100) {
            val impulse = ShortArray(rate / 10).also { it[0] = 32767 }
            Loudness(rate, 1) { both }.apply(impulse, gain(percent) to gain(percent), 1f to 1f)
            assertTrue("$rate Hz, $percent %", impulse.sumOf { abs(it.toDouble()) } <= 32768)
        }
    }

    @Test fun `switching while music plays does not click`() {
        var on = false
        val loud = Loudness(48000, 1) { LoudnessSetting(on, true) }
        var last = 0
        var largest = 0
        for (block in 0 until 20) {
            on = block in 5..12
            val tone = ShortArray(1024) { (sin(2 * PI * 50 * (block * 1024 + it) / 48000) * 30000).toInt().toShort() }
            if (!loud.apply(tone, .0625f to .0625f, 1f to 1f)) for (i in tone.indices) tone[i] = (tone[i] * .0625f).toInt().toShort()
            for (sample in tone) { largest = maxOf(largest, abs(sample - last)); last = sample.toInt() }
        }
        // The lifted tone's own steepest step is about 30 of its 1875 peak.
        assertTrue("step $largest", largest < 60)
    }

    @Test fun `bytes and samples come out the same, a duck and a fade with them`() {
        val samples = ShortArray(2048) { (sin(it / 5.0) * 20000 * sign(it - 700.0)).toInt().toShort() }
        val bytes = ByteArray(4096) { (samples[it / 2].toInt() shr (8 * (it % 2))).toByte() }
        assertTrue(Loudness(48000, 2) { both }.apply(samples, .1f to .2f, 1f to .5f))
        assertTrue(Loudness(48000, 2) { both }.apply(bytes, bytes.size, .1f to .2f, 1f to .5f))
        assertArrayEquals(samples, ShortArray(2048) { ((bytes[2 * it + 1].toInt() shl 8) or (bytes[2 * it].toInt() and 0xFF)).toShort() })
    }
}
