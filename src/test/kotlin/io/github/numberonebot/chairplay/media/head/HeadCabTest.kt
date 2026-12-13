package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.CabBox
import io.github.numberonebot.chairplay.bridge.CabinEq
import io.github.numberonebot.chairplay.bridge.HeadPose
import io.github.numberonebot.chairplay.bridge.HeadScene
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The cab's door speakers, and the music out of the head at rest (owner, 2026-12-13). */
class HeadCabTest {
    private val rate = 48_000
    private val block = 1024
    private val cab = CabBox(-0.44, 1.9, -1.0, 1.0, -1.5, 1.0, CabinEq(-4.0, -7.0, -15.0, 500.0, 4500.0))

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

    // The speakers stand in the cab, not round the head: leaning to the driver's door brings it nearer and the far one
    // further off.
    @Test
    fun `leaning to the driver's door makes it louder and the far door quieter`() {
        // A low tone, so the level is the distance's, not the fractional delay's interpolation dulling the highs.
        val tone = { i: Int -> (8000 * kotlin.math.sin(2 * kotlin.math.PI * 300 * i / rate)).toInt() }
        val nearIn = pcm(tone, { 0 })
        val farIn = pcm({ 0 }, tone)
        fun both(b: ByteArray) = energy(b, 0) + energy(b, 1)
        fun heard(pose: HeadPose, input: ByteArray) = both(play(HeadRenderer(rate), HeadScene(pose, cab), 0.1) { input.copyOf() })
        val lean = HeadPose(-0.15, 0.0, 0.0, 0.0, 0.0, 0.0)
        // Against the same speaker heard upright: each direction's own HRTF colour stays out of it.
        val nearGain = heard(lean, nearIn) / heard(HeadPose.REST, nearIn)
        val farGain = heard(lean, farIn) / heard(HeadPose.REST, farIn)
        assertTrue("near $nearGain, far $farGain", nearGain > 1.05 && farGain < 0.95)
    }

    // Owner 2026-12-13: looking ahead, ETS2's head sits 10 cm back and 8° down from its default place. The seat is
    // learned there inside the cab (taken from the default place instead, the cab whistled and gurgled as the head
    // moved); a camera outside, still and looking ahead, never moves it.
    @Test
    fun `the seat follows the head looking ahead inside the cab, never a camera outside`() {
        val seated = HeadPose(0.0, -0.008, 0.098, 0.0, -0.14, 0.0)
        val inCab = HeadSeat()
        repeat(1500) { inCab.update(seated, 0.02, HeadGeometry.inside(seated, cab)) }  // 30 s, 15 of its time constants
        assertTrue("seat ${inCab.seat}", kotlin.math.abs(inCab.seat.z - 0.098) < 0.001 && kotlin.math.abs(inCab.seat.pitch + 0.14) < 0.001)
        val behind = HeadPose(0.0, 3.0, 7.0, 0.0, -0.2, 0.0)
        val outside = HeadSeat()
        repeat(400) { outside.update(behind, 0.02, HeadGeometry.inside(behind, cab)) }
        assertTrue("seat ${outside.seat}", outside.seat == HeadPose.REST)
    }

    @Test
    fun `inside is the cab's box, or near the default place without one`() {
        assertTrue(HeadGeometry.inside(HeadPose(-0.3, 0.2, 0.5, 0.0, 0.0, 0.0), cab))
        assertTrue(!HeadGeometry.inside(HeadPose(-0.6, 0.0, 0.0, 0.0, 0.0, 0.0), cab))  // out of the driver's window
        assertTrue(HeadGeometry.inside(HeadPose(0.3, 0.0, 0.2, 0.0, 0.0, 0.0), null))
        assertTrue(!HeadGeometry.inside(HeadPose(0.0, 0.0, 1.0, 0.0, 0.0, 0.0), null))
    }

    @Test
    fun `out of the head, the far ear hears each speaker at rest too`() {
        val left = play(HeadRenderer(rate), HeadScene(HeadPose.REST, cab), 0.1) { pcm(noise(6), { 0 }) }
        assertTrue("right ${energy(left, 1)}, left ${energy(left, 0)}", energy(left, 1) > 0.01 * energy(left, 0))
    }
}
