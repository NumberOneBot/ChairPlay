package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.HeadPose
import io.github.numberonebot.chairplay.bridge.turned
import io.github.numberonebot.chairplay.bridge.HeadScene
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/**
 * HeadStage on 16-bit samples, as the buffered music's spatial path writes them (owner, 2026-12-13: in Buffered the
 * head changed nothing, the APAP stream passing no head stage).
 */
class HeadStageTest {
    private fun tone(frames: Int) = ShortArray(2 * frames) { (8000 * sin(2 * PI * 440 * (it / 2) / 48_000)).toInt().toShort() }

    @Test
    fun `16-bit stereo passes as sent with no head and turns with the head`() {
        var scene: HeadScene? = null
        val stage = HeadStage(48_000, 2) { scene }
        val sent = tone(4096)
        val atRest = sent.copyOf().also { block -> repeat(4) { stage.apply(block) } }
        assertArrayEquals(sent, atRest)

        scene = HeadScene(HeadPose.turned(0.0, 0.0, 0.0, -1.5, 0.0, 0.0), null)
        val turned = sent.copyOf()
        for (b in 0 until 4) {
            val part = turned.copyOfRange(b * 2048, (b + 1) * 2048)
            stage.apply(part)
            part.copyInto(turned, b * 2048)
        }
        assertTrue("the head turned to the right changes the music", !turned.contentEquals(sent))
    }
}
