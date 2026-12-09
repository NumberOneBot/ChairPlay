package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.HeadScene
import kotlin.math.roundToInt

/**
 * The music's head stage, the last step before the sound device: stereo 16-bit PCM changed in place by how the player's
 * head moved from its rest pose (owner, 2026-12-09). At rest, with no head, or a mono stream, the sound is left as it
 * came, bit for bit. Otherwise each speaker reaches each ear by [HeadGeometry]'s paths: delayed and scaled by its way's
 * change from rest, and filtered by the change of the ear's HRTF from the ear's own speaker at rest, as a minimum-phase
 * relative filter ([MinimumPhase]); the cab's equalizer joins that filter for a way out by a window. Dry: no room
 * sound (owner, 2026-12-09). A new pose crossfades from the old one over
 * the block, so a turn never clicks; the stage adds no latency of its own.
 */
internal class HeadRenderer(private val sampleRate: Int, private val table: HrtfTable = HrtfTable.KEMAR) {
    private class Tap(val channel: Int, val gain: Float, val delay: Double)
    private class Route(val taps: List<Tap>, val left: FloatArray, val right: FloatArray)

    private val maxDelay = (MAX_DELAY_SECONDS * sampleRate).toInt()
    /** History kept before each block: the longest delay and a filter's length. */
    private val keep = maxDelay + TAPS + 1
    private val history = Array(2) { FloatArray(keep) }
    private var input = Array(2) { FloatArray(0) }
    private var current: List<Route>? = null
    private var lastScene: HeadScene? = null
    private val reference = DoubleArray(BINS) { table.leftLevel(-HeadGeometry.SPEAKER_DEGREES, 0.0, hz(it)) }

    /** Changes the first [length] bytes of [pcm] (interleaved, [channels] of them) for [scene]; null: no head. */
    fun process(pcm: ByteArray, length: Int, channels: Int, scene: HeadScene?) {
        if (channels != 2) return
        val frames = length / 4
        if (frames == 0) return
        load(pcm, frames)
        val routes = if (scene == null || scene.pose.atRest) null else if (scene == lastScene) current else routes(scene)
        lastScene = scene
        val old = current
        current = routes
        if (old != null || routes != null) {
            val from = render(old, frames)
            val to = if (routes === old) from else render(routes, frames)
            for (i in 0 until frames) {
                val f = if (routes === old) 1f else (i + 1).toFloat() / frames
                write(pcm, 4 * i, from[0][i] + (to[0][i] - from[0][i]) * f)
                write(pcm, 4 * i + 2, from[1][i] + (to[1][i] - from[1][i]) * f)
            }
        }
        keepHistory(frames)
    }

    /** The block after the history, as floats of each channel, at [keep] onwards. */
    private fun load(pcm: ByteArray, frames: Int) {
        if (input[0].size != keep + frames) input = Array(2) { FloatArray(keep + frames) }
        for (c in 0..1) {
            history[c].copyInto(input[c])
            for (i in 0 until frames) {
                val at = 4 * i + 2 * c
                input[c][keep + i] = ((pcm[at + 1].toInt() shl 8) or (pcm[at].toInt() and 0xFF)).toShort().toFloat()
            }
        }
    }

    private fun keepHistory(frames: Int) {
        for (c in 0..1) input[c].copyInto(history[c], 0, frames, frames + keep)
    }

    /** Both ears for the block along [routes]; null routes: the input itself. */
    private fun render(routes: List<Route>?, frames: Int): Array<FloatArray> {
        if (routes == null) return Array(2) { c -> input[c].copyOfRange(keep, keep + frames) }
        val out = Array(2) { FloatArray(frames) }
        val mixed = FloatArray(frames + TAPS - 1)
        for (route in routes) {
            mixed.fill(0f)
            for (tap in route.taps) {
                val x = input[tap.channel]
                for (j in mixed.indices) {
                    val at = keep - (TAPS - 1) + j - tap.delay
                    val i = at.toInt()
                    val t = (at - i).toFloat()
                    mixed[j] += tap.gain * if (t == 0f) x[i] else x[i] + (x[i + 1] - x[i]) * t
                }
            }
            convolve(mixed, route.left, out[0])
            convolve(mixed, route.right, out[1])
        }
        return out
    }

    private fun convolve(mixed: FloatArray, h: FloatArray, out: FloatArray) {
        for (i in out.indices) {
            var sum = 0f
            val end = i + TAPS - 1
            for (k in 0 until TAPS) sum += h[k] * mixed[end - k]
            out[i] += sum
        }
    }

    /** The routes for [scene]: each path's taps (its delays from the shortest way, when shorter than at rest) and filters. */
    private fun routes(scene: HeadScene): List<Route> {
        val paths = HeadGeometry.paths(scene.pose, scene.windows)
        val earliest = minOf(0.0, paths.flatMap { it.feeds }.minOf { it.extraMeters })
        return paths.map { path ->
            val (leftShare, rightShare) = HeadGeometry.earShares(path.lateral)
            Route(
                path.feeds.map { f ->
                    val delay = ((f.extraMeters - earliest) / SOUND_SPEED * sampleRate).coerceIn(0.0, maxDelay.toDouble())
                    Tap(f.channel, f.gain.toFloat(), delay)
                },
                filter(path, path.azimuth, path.weight * leftShare),
                // The right ear hears from an azimuth as the left ear does from its mirror.
                filter(path, -path.azimuth, path.weight * rightShare),
            )
        }
    }

    private fun filter(path: SoundPath, azimuth: Double, gain: Double): FloatArray {
        if (gain == 0.0) return FloatArray(TAPS)
        val db = DoubleArray(BINS) { k ->
            val f = hz(k)
            val relative = (table.leftLevel(azimuth, path.elevation, f) - reference[k]).coerceIn(LEAST_DB, MOST_DB)
            relative + (path.eq?.decibels(f) ?: 0.0)
        }
        return MinimumPhase.design(db, TAPS).also { h -> for (k in h.indices) h[k] *= gain.toFloat() }
    }

    private fun hz(bin: Int) = bin * sampleRate / (2.0 * (BINS - 1))

    private fun write(pcm: ByteArray, at: Int, value: Float) {
        val s = value.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        pcm[at] = s.toByte()
        pcm[at + 1] = (s shr 8).toByte()
    }

    companion object {
        /** Each relative filter's length: 1.3 ms at 48 kHz, enough for the HRTF's changes above a few hundred hertz. */
        const val TAPS = 64
        /** The design grid: 256 points round the circle. */
        private const val BINS = 129
        private const val SOUND_SPEED = 343.0
        private const val MAX_DELAY_SECONDS = 0.02
        /** How far a relative filter may cut or boost, dB: a measured notch's depth, and a near ear's gain. */
        private const val LEAST_DB = -40.0
        private const val MOST_DB = 15.0
    }
}
