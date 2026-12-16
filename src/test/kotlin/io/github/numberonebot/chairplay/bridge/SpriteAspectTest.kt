package io.github.numberonebot.chairplay.bridge

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteOrder

/**
 * The game screens' overlays where the pixels are not square on the cab (owner 2026-12-16: the DAF's 13 % taller, the
 * 3D audio pill showed squeezed): drawn wider by the pixels' height over their width, as high as on square ones.
 */
class SpriteAspectTest {
    @Test
    fun `the pill and the splash are drawn wider by the pixels' shape, as high as on square ones`() {
        val square = PillPainter.paint(PillPainter.Icon.VOLUME, 0.5, 1024, 396)
        val daf = PillPainter.paint(PillPainter.Icon.VOLUME, 0.5, 1024, 396, aspect = 1.13)
        assertEquals(square.height, daf.height)
        assertEquals(Math.round(square.width * 1.13).toDouble(), daf.width.toDouble(), 1.0)
        assertEquals((1024 - daf.width) / 2, daf.x)

        fun litColumns(aspect: Double): Int {
            val b = Splash.picture(1024, 396, aspect = aspect).order(ByteOrder.LITTLE_ENDIAN)
            return (0 until 1024).count { x -> (0 until 396).any { y -> b.getInt((y * 1024 + x) * 4) != 0xFF000000.toInt() } }
        }
        assertEquals(Math.round(litColumns(1.0) * 1.13).toDouble(), litColumns(1.13).toDouble(), 2.0)
    }
}
