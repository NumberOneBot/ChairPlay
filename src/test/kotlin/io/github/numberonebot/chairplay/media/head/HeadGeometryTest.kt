package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.CabBox
import io.github.numberonebot.chairplay.bridge.CabinEq
import io.github.numberonebot.chairplay.bridge.HeadPose
import io.github.numberonebot.chairplay.bridge.turned
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/** HeadGeometry: the cab's box, past any face of which the head is in the street (owner, 2026-12-13). */
class HeadGeometryTest {
    private val eq = CabinEq(-4.0, -8.0, -23.0, 640.0, 5120.0)
    private val cab = CabBox(-0.5, 1.8, -1.2, 0.8, -1.5, 1.0, eq)

    private fun street(x: Double = 0.0, y: Double = 0.0, z: Double = 0.0) =
        HeadGeometry.paths(HeadPose.turned(x, y, z, 0.0, 0.0, 0.0), cab).filter { it.eq != null }.sumOf { it.weight }

    @Test
    fun `inside the box the music is the cab's, past any face it is the street's`() {
        assertEquals(0.0, street(), 0.0)
        for ((x, y, z) in listOf(Triple(-0.6, 0.0, 0.0), Triple(1.9, 0.0, 0.0), Triple(0.0, 0.9, 0.0), Triple(0.0, -1.3, 0.0),
            Triple(0.0, 0.0, -1.6), Triple(0.0, 0.0, 1.1))) {
            assertEquals("past a face at $x $y $z", 1.0, street(x, y, z), 1e-9)
        }
    }

    /** Each speaker's feed out by the street times its way, over its way at rest: 1 where the level is 1/distance. */
    private fun overDistance(z: Double): List<Double> {
        val street = HeadGeometry.paths(HeadPose.turned(0.0, 0.0, z, 0.0, 0.0, 0.0), cab).single { it.eq != null }
        val drop = HeadGeometry.DOOR_DROP * HeadGeometry.DOOR_DROP
        val ahead = HeadGeometry.DOOR_AHEAD * HeadGeometry.DOOR_AHEAD
        val rest = listOf(sqrt(0.5 * 0.5 + drop + ahead), sqrt(1.8 * 1.8 + drop + ahead))
        return street.feeds.map { it.gain * (it.extraMeters + rest[it.channel]) / rest[it.channel] }
    }

    // Owner 2026-12-13: the cameras following the truck from afar (behind, above, cinematic) were too quiet; within 3 m
    // of the cab the level is 1/distance as before, past it it falls 3 dB a doubling, not 6.
    @Test
    fun `past 3 m from the cab the street falls 3 dB a doubling`() {
        for (g in overDistance(1.0 + 2.5)) assertEquals(1.0, g, 1e-9)
        for (g in overDistance(1.0 + 12.0)) assertEquals(2.0, g, 1e-9)  // sqrt(12 / 3)
    }

    // As the game's own sound, the change is made within 5 cm of the face, not at once.
    @Test
    fun `the street comes in over 5 cm across a face`() {
        val half = street(y = 0.8)
        assertTrue("half way on the roof: $half", half > 0.4 && half < 0.6)
        assertEquals(0.0, street(y = 0.77), 0.0)
        assertEquals(1.0, street(y = 0.83), 1e-9)
    }
}
