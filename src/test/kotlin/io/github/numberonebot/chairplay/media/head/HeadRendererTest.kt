package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.CabBox
import io.github.numberonebot.chairplay.bridge.CabinEq
import io.github.numberonebot.chairplay.bridge.CarSpeakers
import io.github.numberonebot.chairplay.bridge.HeadPose
import io.github.numberonebot.chairplay.bridge.turned
import io.github.numberonebot.chairplay.bridge.HeadScene
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.random.Random

class HeadRendererTest {
    private val rate = 48_000
    private val block = 1024
    private val windows = CabBox(-0.48, 1.9, -1.2, 0.8, -1.5, 1.0, CabinEq(-4.0, -8.0, -23.0, 500.0, 6500.0))
    private val doors = CarSpeakers(HeadPose.Axis(windows.left, -0.35, -0.65), HeadPose.Axis(windows.right, -0.35, -0.65))
    /** A pair even on both sides, a metre off, 30 degrees each side of ahead. */
    private val even = CarSpeakers(HeadPose.Axis(-0.5, 0.0, -0.866), HeadPose.Axis(0.5, 0.0, -0.866))

    // The even pair unless a test gives the cab's box, which has the speakers in its doors.
    private fun scene(x: Double = 0.0, heading: Double = 0.0, cab: CabBox? = null) =
        HeadScene(HeadPose.turned(x, 0.0, 0.0, heading, 0.0, 0.0), if (cab == null) even else doors, cab)

    /** Interleaved stereo 16-bit PCM of [frames], each channel from its function of the frame. */
    private fun pcm(frames: Int, left: (Int) -> Int, right: (Int) -> Int) = ByteArray(4 * frames).also { b ->
        for (i in 0 until frames) {
            put(b, 4 * i, left(i))
            put(b, 4 * i + 2, right(i))
        }
    }

    private fun put(b: ByteArray, at: Int, v: Int) {
        b[at] = v.toByte()
        b[at + 1] = (v shr 8).toByte()
    }

    private fun sample(b: ByteArray, frame: Int, channel: Int): Int {
        val at = 4 * frame + 2 * channel
        return ((b[at + 1].toInt() shl 8) or (b[at].toInt() and 0xFF)).toShort().toInt()
    }

    private fun energy(b: ByteArray, channel: Int) = (0 until b.size / 4).sumOf { sample(b, it, channel).toDouble().let { s -> s * s } }

    /** The energy of the first difference, a rough measure of the highs. */
    private fun highs(b: ByteArray, channel: Int) =
        (1 until b.size / 4).sumOf { (sample(b, it, channel) - sample(b, it - 1, channel)).toDouble().let { s -> s * s } }

    private fun noise(seed: Int): (Int) -> Int { val r = Random(seed); return { r.nextInt(-8000, 8000) } }

    /** Plays [blocks] of [make]'s sound for [scene] and gives back the last one, the crossfade from rest long over. */
    private fun settled(scene: HeadScene?, blocks: Int = 3, make: () -> ByteArray): ByteArray {
        val r = HeadRenderer(rate)
        var last = ByteArray(0)
        repeat(blocks) { last = make().also { r.process(it, it.size, 2, scene) } }
        return last
    }

    @Test
    fun `with no head or in mono the sound is the original bit for bit`() {
        val original = pcm(block, noise(1), noise(2))
        val played = original.copyOf()
        HeadRenderer(rate).process(played, played.size, 2, null)
        assertArrayEquals(original, played)
        val mono = ByteArray(2048) { it.toByte() }
        HeadRenderer(rate).process(mono, mono.size, 1, scene(heading = 1.0))
        assertArrayEquals(ByteArray(2048) { it.toByte() }, mono)
    }

    // A game's camera outside the cab, held still looking ahead, keeps its distance's level.
    @Test
    fun `a camera held still outside the cab keeps its level`() {
        val behind = HeadScene(HeadPose.turned(0.0, 0.0, 3.0, 0.0, 0.0, 0.0), doors, windows)
        // 375 Hz: 8 whole periods a block, so each block's level is the same while nothing changes.
        val tone = { i: Int -> (8000 * sin(2 * PI * 375 * i / rate)).toInt() }
        val r = HeadRenderer(rate)
        val levels = (0 until (8.0 * rate / block).toInt()).map { n ->
            val b = pcm(block, { tone(n * block + it) }, { tone(n * block + it) })
            r.process(b, b.size, 2, behind)
            energy(b, 0) + energy(b, 1)
        }
        assertEquals(levels[2], levels.last(), levels[2] * 0.01)
    }

    @Test
    fun `a head turned left puts a centred source more in the right ear`() {
        val out = settled(scene(heading = 0.7)) { noise(7).let { n -> val v = IntArray(block) { n(it) }; pcm(block, { v[it] }, { v[it] }) } }
        assertTrue(energy(out, 1) > 2 * energy(out, 0))
        val back = settled(scene(heading = -0.7)) { noise(7).let { n -> val v = IntArray(block) { n(it) }; pcm(block, { v[it] }, { v[it] }) } }
        assertTrue(energy(back, 0) > 2 * energy(back, 1))
    }

    // Turned 90° right, both speakers are on the left, and the far ear still hears them, quieter and later, as a
    // head's shadow lets it. A pan alone would give the right ear nothing.
    @Test
    fun `turned away, the far ear hears the speaker too, quieter and later`() {
        val turned = scene(heading = -PI / 2)
        val out = settled(turned) { pcm(block, noise(11), { 0 }) }
        val said = "left ${energy(out, 0)}, right ${energy(out, 1)}"
        assertTrue(said, energy(out, 1) > 0.01 * energy(out, 0) && energy(out, 1) < 0.5 * energy(out, 0))
        fun onset(b: ByteArray, channel: Int) = (0 until block).first { abs(sample(b, it, channel)) > 300 }
        val click = settled(turned) { pcm(block, { if (it == 100) 20000 else 0 }, { 0 }) }
        assertTrue("left ${onset(click, 0)}, right ${onset(click, 1)}", onset(click, 1) >= onset(click, 0) + 15)
    }

    @Test
    fun `leaning left makes the left speaker louder and earlier`() {
        val lean = scene(x = -0.15)
        val left = settled(lean) { pcm(block, noise(8), { 0 }) }
        val right = settled(lean) { pcm(block, { 0 }, noise(8)) }
        assertTrue(energy(left, 0) + energy(left, 1) > 1.2 * (energy(right, 0) + energy(right, 1)))
        // An impulse on each channel: the left one's sound starts sooner.
        fun onset(b: ByteArray) = (0 until block).first { abs(sample(b, it, 0)) + abs(sample(b, it, 1)) > 500 }
        val leftClick = settled(lean) { pcm(block, { if (it == 100) 20000 else 0 }, { 0 }) }
        val rightClick = settled(lean) { pcm(block, { 0 }, { if (it == 100) 20000 else 0 }) }
        assertTrue(onset(leftClick) + 10 < onset(rightClick))
    }

    @Test
    fun `out of the window the music switches within a few centimetres to quieter and duller, and quieter further out`() {
        fun play(x: Double) = settled(scene(x = x, cab = windows)) { pcm(block, noise(9), noise(10)) }
        val plane = windows.left
        val inside = play(plane + 0.03)
        val out = play(plane - 0.03)
        val far = play(plane - 0.5)
        val all = { b: ByteArray -> energy(b, 0) + energy(b, 1) }
        val bright = { b: ByteArray -> (highs(b, 0) + highs(b, 1)) / all(b) }
        val said = "inside ${all(inside)} ${bright(inside)}, out ${all(out)} ${bright(out)}, far ${all(far)}"
        assertTrue(said, all(out) < all(inside) / 2)
        assertTrue(said, bright(out) < bright(inside) * 0.7)
        assertTrue(said, all(far) < all(out) * 0.8)
    }

    @Test
    fun `a block played whole or in parts gives the same sound`() {
        val n = noise(11)
        val m = noise(12)
        val warm = pcm(block, n, m)
        val rest = pcm(4 * block, n, m)
        val head = scene(x = -0.1, heading = 0.4)
        val whole = HeadRenderer(rate)
        val parts = HeadRenderer(rate)
        whole.process(warm.copyOf(), warm.size, 2, head)
        parts.process(warm.copyOf(), warm.size, 2, head)
        val one = rest.copyOf().also { whole.process(it, it.size, 2, head) }
        val split = rest.copyOf()
        for (k in 0 until 4) {
            val piece = split.copyOfRange(4 * block * k, 4 * block * (k + 1))
            parts.process(piece, piece.size, 2, head)
            piece.copyInto(split, 4 * block * k)
        }
        for (i in 0 until 4 * block) for (c in 0..1) assertTrue(abs(sample(one, i, c) - sample(split, i, c)) <= 1)
    }

    @Test
    fun `a turn from block to block never clicks`() {
        val r = HeadRenderer(rate)
        val amplitude = 8000
        val out = Array(2) { ArrayList<Int>() }
        // Hard left and hard right in turn, and out of the window: each ear goes between silent and loud.
        val scenes = listOf(scene(heading = 1.2), scene(heading = -1.2), scene(x = -0.6), HeadScene(HeadPose.REST, doors, windows))
        for (k in 0 until 16) {
            val tone = { i: Int -> (amplitude * sin(2 * PI * 440 * (k * block + i) / rate)).toInt() }
            val b = pcm(block, tone, tone)
            r.process(b, b.size, 2, scenes[k % scenes.size])
            for (i in 0 until block) for (c in 0..1) out[c] += sample(b, i, c)
        }
        for (c in 0..1) {
            val steps = out[c].zipWithNext { a, b -> abs(b - a) }
            // A 440 Hz sine of this amplitude moves at most 461 a sample; the head's gains may double it, a click far more.
            assertTrue("largest step ${steps.max()}", steps.max() < 0.15 * amplitude)
        }
    }

    /** Each ear's level for a sine of [hz] in both channels, dB from it, after a second, and how many samples clipped. */
    private fun sineThrough(hz: Double, amplitude: Int, scene: HeadScene): Pair<List<Double>, Int> {
        val r = HeadRenderer(rate)
        val ins = DoubleArray(2)
        val outs = DoubleArray(2)
        var clipped = 0
        for (k in 0 until 60) {
            val tone = { i: Int -> (amplitude * sin(2 * PI * hz * (k * block + i) / rate)).toInt() }
            val b = pcm(block, tone, tone)
            r.process(b, b.size, 2, scene)
            if (k < 45) continue
            for (i in 0 until block) for (c in 0..1) {
                val s = sample(b, i, c)
                if (abs(s) >= Short.MAX_VALUE) clipped++
                ins[c] += tone(i).toDouble() * tone(i)
                outs[c] += s.toDouble() * s
            }
        }
        return (0..1).map { 10 * log10(outs[it] / ins[it]) } to clipped
    }

    // The HRTF over the diffuse field: at rest each ear plays about as loud as the music through the whole band,
    // and a loud track's peaks are rounded, never cut.
    @Test
    fun `at rest each ear is about as loud as the music through the band, and loud bass never clips`() {
        val rest = HeadScene(HeadPose.REST, doors, windows)
        // On the whole: the HRTF colours each band by the door speaker's direction, which is the point.
        val levels = listOf(100.0, 1000.0, 3000.0, 6000.0, 10000.0).map { sineThrough(it, 8000, rest).first }
        for (ear in 0..1) {
            val mean = levels.map { it[ear] }.average()
            assertTrue("ear $ear: ${levels.map { "%.1f".format(it[ear]) }} dB, mean $mean", mean in -3.0..3.0)
        }
        assertEquals(0, sineThrough(100.0, 30000, rest).second)
    }

    // The filters are made again only once a way turns over a degree, as a game's head never stays still.
    @Test
    fun `a turn under a degree keeps the sound's filters, over one makes them again`() {
        val first = pcm(block, noise(21), noise(22))
        val next = pcm(block, noise(23), noise(24))
        fun after(turn: Double): ByteArray {
            val r = HeadRenderer(rate)
            r.process(first.copyOf(), first.size, 2, scene(heading = 0.4, cab = windows))
            return next.copyOf().also { r.process(it, it.size, 2, scene(heading = 0.4 + Math.toRadians(turn), cab = windows)) }
        }
        assertArrayEquals(after(0.0), after(0.5))
        assertTrue(!after(0.0).contentEquals(after(2.0)))
    }
}
