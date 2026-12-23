package io.github.numberonebot.chairplay.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10

class SpeedVolumeTest {
    private var now = 0L
    private var kmh: Double? = 0.0

    private fun volume(set: Float, level: Int) = SpeedVolume({ set }, { kmh?.div(3.6) }, { now }).also { it.level = level }

    /** The gain after [seconds] of a writer asking 50 times a second. */
    private fun SpeedVolume.after(seconds: Int): Float {
        repeat(seconds * 50) { now += 20_000_000; gain() }
        return gain()
    }

    private fun decibels(gain: Float) = 20 * log10(gain / .0625)

    @Test fun `each level adds 2 dB at 180 kmh, in proportion below and no more above`() {
        for (level in 0..7) for ((speed, share) in listOf(0.0 to 0.0, 90.0 to .5, 180.0 to 1.0, 300.0 to 1.0)) {
            kmh = speed
            assertEquals("level $level at $speed", 2.0 * level * share, decibels(volume(.0625f, level).after(60)), .05)
        }
    }

    @Test fun `it rises sooner than it falls`() {
        val volume = volume(.0625f, 4)
        kmh = 180.0
        val risen = decibels(volume.after(2))
        assertTrue("$risen dB", risen in 4.5..5.5)
        volume.after(60)
        kmh = 0.0
        val left = decibels(volume.after(2))
        assertTrue("$left dB", left in 4.5..5.2)
    }

    @Test fun `with no speed sent the volume comes back as set`() {
        val volume = volume(.0625f, 7)
        kmh = 180.0
        volume.after(60)
        kmh = null
        assertEquals(.0625f, volume.after(60), 0f)
    }

    @Test fun `it never passes full volume and leaves a muted one silent`() {
        kmh = 180.0
        assertEquals(1f, volume(.9f, 7).after(60), 0f)
        assertEquals(0f, volume(0f, 7).after(60), 0f)
    }
}
