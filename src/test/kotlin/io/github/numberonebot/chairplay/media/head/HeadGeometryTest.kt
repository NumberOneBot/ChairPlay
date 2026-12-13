package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.CabBox
import io.github.numberonebot.chairplay.bridge.CabinEq
import io.github.numberonebot.chairplay.bridge.HeadPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** HeadGeometry: the cab's box, past any face of which the head is in the street (owner, 2026-12-13). */
class HeadGeometryTest {
    private val eq = CabinEq(-4.0, -8.0, -23.0, 640.0, 5120.0)
    private val cab = CabBox(-0.5, 1.8, -1.2, 0.8, -1.5, 1.0, eq)

    private fun street(x: Double = 0.0, y: Double = 0.0, z: Double = 0.0) =
        HeadGeometry.paths(HeadPose(x, y, z, 0.0, 0.0, 0.0), cab).filter { it.eq != null }.sumOf { it.weight }

    @Test
    fun `inside the box the music is the cab's, past any face it is the street's`() {
        assertEquals(0.0, street(), 0.0)
        for ((x, y, z) in listOf(Triple(-0.6, 0.0, 0.0), Triple(1.9, 0.0, 0.0), Triple(0.0, 0.9, 0.0), Triple(0.0, -1.3, 0.0),
            Triple(0.0, 0.0, -1.6), Triple(0.0, 0.0, 1.1))) {
            assertEquals("past a face at $x $y $z", 1.0, street(x, y, z), 1e-9)
        }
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
