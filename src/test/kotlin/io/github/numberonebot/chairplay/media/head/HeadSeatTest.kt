package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.CabBox
import io.github.numberonebot.chairplay.bridge.CabinEq
import io.github.numberonebot.chairplay.bridge.HeadPose
import io.github.numberonebot.chairplay.bridge.HeadScene
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The seat, the cab's door speakers, and the music out of the head at rest (owner, 2026-12-13). */
class HeadSeatTest {
    private val rate = 48_000
    private val block = 1024
    private val cab = CabBox(-0.44, 1.9, -1.0, 1.0, -1.5, 1.0, CabinEq(-4.0, -7.0, -15.0, 500.0, 4500.0))
    // ETS2 looking ahead, the seat as the owner set it: 10 cm back, 8 mm down, 8° down.
    private val seated = HeadPose(0.0, -0.008, 0.098, 0.0, -0.14, 0.0)

    private fun pcm(left: (Int) -> Int, right: (Int) -> Int) = ByteArray(4 * block).also { b ->
        for (i in 0 until block) {
            b[4 * i] = left(i).toByte(); b[4 * i + 1] = (left(i) shr 8).toByte()
            b[4 * i + 2] = right(i).toByte(); b[4 * i + 3] = (right(i) shr 8).toByte()
        }
    }

    private fun sample(b: ByteArray, frame: Int, channel: Int) =
        ((b[4 * frame + 2 * channel + 1].toInt() shl 8) or (b[4 * frame + 2 * channel].toInt() and 0xFF)).toShort().toInt()

    private fun energy(b: ByteArray, channel: Int) = (0 until block).sumOf { sample(b, it, channel).toDouble().let { s -> s * s } }

    private fun noise(seed: Int): (Int) -> Int { val r = Random(seed); return { r.nextInt(-8000, 8000) } }

    /** [scene] played for [seconds] of blocks; the last block back. */
    private fun play(r: HeadRenderer, scene: HeadScene, seconds: Double, make: () -> ByteArray): ByteArray {
        var last = ByteArray(0)
        repeat((seconds * rate / block).toInt().coerceAtLeast(1)) { last = make().also { r.process(it, it.size, 2, scene) } }
        return last
    }

    @Test
    fun `looking ahead from the game's seat, the music is as sent once the seat is taken`() {
        val r = HeadRenderer(rate)
        play(r, HeadScene(seated, cab), 8.0) { pcm(noise(1), noise(2)) }
        val sent = pcm(noise(3), noise(4))
        val played = sent.copyOf().also { r.process(it, it.size, 2, HeadScene(seated, cab)) }
        assertArrayEquals(sent, played)
    }

    // The speakers stand in the cab, not round the head: leaning to the driver's door brings it nearer and the far one
    // further off.
    @Test
    fun `leaning to the driver's door makes it louder and the far door quieter`() {
        val lean = HeadScene(HeadPose(-0.15, 0.0, 0.0, 0.0, 0.0, 0.0), cab)
        // A low tone, so the level is the distance's, not the fractional delay's interpolation dulling the highs.
        val tone = { i: Int -> (8000 * kotlin.math.sin(2 * kotlin.math.PI * 300 * i / rate)).toInt() }
        val nearIn = pcm(tone, { 0 })
        val farIn = pcm({ 0 }, tone)
        val near = play(HeadRenderer(rate), lean, 0.1) { nearIn.copyOf() }
        val far = play(HeadRenderer(rate), lean, 0.1) { farIn.copyOf() }
        val nearGain = (energy(near, 0) + energy(near, 1)) / energy(nearIn, 0)
        val farGain = (energy(far, 0) + energy(far, 1)) / energy(farIn, 1)
        assertTrue("near $nearGain, far $farGain", nearGain > 1.05 && farGain < 0.95)
    }

    @Test
    fun `out of the head, the far ear hears each speaker at rest too`() {
        val left = play(HeadRenderer(rate), HeadScene(HeadPose.REST, cab, always = true), 0.1) { pcm(noise(6), { 0 }) }
        assertTrue("right ${energy(left, 1)}, left ${energy(left, 0)}", energy(left, 1) > 0.01 * energy(left, 0))
    }
}
