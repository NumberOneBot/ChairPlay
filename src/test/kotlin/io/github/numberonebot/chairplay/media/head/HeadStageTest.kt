package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.CarSpeakers
import io.github.numberonebot.chairplay.bridge.HeadPose
import io.github.numberonebot.chairplay.bridge.turned
import io.github.numberonebot.chairplay.bridge.HeadScene
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/**
 * HeadStage on 16-bit samples, as the buffered music's spatial path writes them, so Buffered music follows the
 * head too.
 */
class HeadStageTest {
    private fun tone(frames: Int) = ShortArray(2 * frames) { (8000 * sin(2 * PI * 440 * (it / 2) / 48_000)).toInt().toShort() }

    @Test
    fun `16-bit stereo passes as sent with no head and turns with the head`() {
        var scene: HeadScene? = null
        val stage = HeadStage(48_000, 2) { scene }
        val sent = tone(4096)
        val atRest = sent.copyOf().also { block -> repeat(4) { stage.process(block) } }
        assertArrayEquals(sent, atRest)

        scene = HeadScene(HeadPose.turned(0.0, 0.0, 0.0, -1.5, 0.0, 0.0),
            CarSpeakers(HeadPose.Axis(-0.5, 0.0, -0.866), HeadPose.Axis(0.5, 0.0, -0.866)), null)
        val turned = sent.copyOf()
        for (b in 0 until 4) {
            val part = turned.copyOfRange(b * 2048, (b + 1) * 2048)
            stage.process(part)
            part.copyInto(turned, b * 2048)
        }
        assertTrue("the head turned to the right changes the music", !turned.contentEquals(sent))
    }
}
