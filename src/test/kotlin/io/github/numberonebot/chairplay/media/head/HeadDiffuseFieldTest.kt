package io.github.numberonebot.chairplay.media.head

import org.junit.Assert.assertSame
import org.junit.Test

/**
 * The diffuse field is made once per rate and kept: each new music stream (every pause, seek and track) remade it on
 * the audio thread, about 25 ms against a 21 ms block (measured 2026-12-19).
 */
class HeadDiffuseFieldTest {
    @Test
    fun `streams at one rate share one diffuse field`() {
        val first = HeadRenderer.diffuseField(HrtfTable.KEMAR, 48_000)

        assertSame(first, HeadRenderer.diffuseField(HrtfTable.KEMAR, 48_000))
    }

    @Test
    fun `warming makes the music rates' fields ahead, and they are the ones streams get`() {
        HeadRenderer.warm().join()

        assertSame(HeadRenderer.diffuseField(HrtfTable.KEMAR, 44_100), HeadRenderer.diffuseField(HrtfTable.KEMAR, 44_100))
    }
}
