package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.HeadPose
import io.github.numberonebot.chairplay.bridge.HeadScene
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The music's head stage, the last step before the sound device: stereo 16-bit PCM changed in place by where the
 * player's head is in the cab (owner, 2026-12-09). With no head, or a mono stream, the sound is left as it came, bit for
 * bit. Otherwise each speaker reaches each ear by [HeadGeometry]'s paths, at rest too (owner, 2026-12-13: the scene is
 * always the speakers in the box): delayed and scaled by its way's change from the seat ([HeadSeat]), and filtered by
 * the change of the ear's HRTF from the ear's own speaker at rest, as a minimum-phase relative filter ([MinimumPhase]),
 * with the rest's correction ([RestEqualizer]); the cab's equalizer joins that filter for a way out by a window. Dry: no
 * room sound (owner, 2026-12-09). A new pose crossfades from the old one over the block, so a turn never clicks; the
 * stage adds no latency of its own.
 */
internal class HeadRenderer(private val sampleRate: Int, private val table: HrtfTable = HrtfTable.KEMAR) {
    private class Tap(val channel: Int, val gain: Float, val delay: Double)
    /** A way's taps mixed, then filtered for each ear it reaches ([left], [right]; null: not that ear). */
    private class Route(val taps: List<Tap>, val left: FloatArray?, val right: FloatArray?)

    private val maxDelay = (MAX_DELAY_SECONDS * sampleRate).toInt()
    /** History kept before each block: the longest delay and a filter's length. */
    private val keep = maxDelay + TAPS + 1
    private val history = Array(2) { FloatArray(keep) }
    private var input = Array(2) { FloatArray(0) }
    private var current: List<Route>? = null
    /** What [current] was made for. */
    private var designed: Design? = null

    /**
     * The ways a head hears the speakers, with the rest places it is judged from: their filters are made again only once
     * a way or a rest place turns over [DEGREES], or the head moves over [METERS] (owner, 2026-12-13: a game's head never
     * stays still, and each new design costs as much as the block's sound).
     */
    private class Design(val scene: HeadScene, val rest: List<Direction>, val paths: List<SoundPath>) {
        private val directions get() = rest + paths.map { it.direction }

        fun near(o: Design): Boolean {
            val a = scene.pose
            val b = o.scene.pose
            return scene.cab == o.scene.cab && paths.size == o.paths.size &&
                paths.map { it.eq != null } == o.paths.map { it.eq != null } &&
                hypot(hypot(a.x - b.x, a.y - b.y), a.z - b.z) <= METERS &&
                directions.zip(o.directions).all { (p, q) -> abs(turn(p.azimuth - q.azimuth)) <= DEGREES && abs(p.elevation - q.elevation) <= DEGREES }
        }

        private fun turn(degrees: Double) = (degrees + 540.0) % 360.0 - 180.0
    }
    private val seats = HeadSeat()
    /** The rest's correction ([RestEqualizer]) and the rest it was made for. */
    private var restEq: Pair<Design, Array<DoubleArray>>? = null

    /** The rest's correction for [design] seated at [seat], made again as the rest moves. */
    private fun equalizer(design: Design, seat: HeadPose): Array<DoubleArray> {
        val cab = design.scene.cab
        val rest = Design(design.scene.copy(pose = seat), design.rest, HeadGeometry.paths(seat, cab, seat))
        restEq?.let { (made, eq) -> if (made.near(rest)) return eq }
        val eq = RestEqualizer.correction(impulses(routes(rest, null), 2 * (BINS - 1)), BINS, sampleRate)
        restEq = rest to eq
        return eq
    }

    /** Each ear's first [n] samples along [routes] for an impulse in both channels. */
    private fun impulses(routes: List<Route>, n: Int): Array<FloatArray> {
        val out = Array(2) { FloatArray(n) }
        for (route in routes) {
            val mixed = FloatArray(n)
            for (tap in route.taps) {
                val i = tap.delay.toInt()
                val t = (tap.delay - i).toFloat()
                if (i < n) mixed[i] += tap.gain * (1 - t)
                if (i + 1 < n) mixed[i + 1] += tap.gain * t
            }
            for ((ear, h) in listOf(0 to route.left, 1 to route.right)) if (h != null) {
                for (i in 0 until n) for (k in 0..minOf(i, TAPS - 1)) out[ear][i] += h[k] * mixed[i - k]
            }
        }
        return out
    }

    /** Changes the first [length] bytes of [pcm] (interleaved, [channels] of them) for [scene]; null: no head. */
    fun process(pcm: ByteArray, length: Int, channels: Int, scene: HeadScene?) {
        if (channels != 2) return
        val frames = length / 4
        if (frames == 0) return
        load(pcm, frames)
        val seat = scene?.let { seats.update(it.pose, frames.toDouble() / sampleRate, HeadGeometry.inside(it.pose, it.cab)) }
        val design = scene?.let { Design(it, HeadGeometry.restDirections(it.cab, seat!!), HeadGeometry.paths(it.pose, it.cab, seat)) }
        val routes = when {
            design == null -> null
            designed?.near(design) == true -> current
            else -> routes(design, equalizer(design, seat!!))
        }
        if (routes !== current || design == null) designed = design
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
            route.left?.let { convolve(mixed, it, out[0]) }
            route.right?.let { convolve(mixed, it, out[1]) }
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

    /**
     * The routes for [design]'s head: each path's taps (its delays from the shortest way, when shorter than at rest) and
     * filters. Each ear's filter is the change of its HRTF from its own speaker at rest; both ears hear every path, the
     * far one behind the near one by the head's interaural delay (owner, 2026-12-13: turned away, the far ear heard
     * nothing). [eq]: each ear's rest correction, dB a bin, joined to all its filters.
     */
    private fun routes(design: Design, eq: Array<DoubleArray>?): List<Route> {
        val (rest, paths) = design.rest to design.paths
        // The left ear's own speaker is the left one; the right ear hears from an azimuth as the left ear from its mirror.
        val reference = listOf(rest[0].azimuth to rest[0].elevation, -rest[1].azimuth to rest[1].elevation)
            .map { (az, el) -> DoubleArray(BINS) { table.leftLevel(az, el, hz(it)) } }
        val earliest = minOf(0.0, paths.flatMap { it.feeds }.minOf { it.extraMeters })
        return paths.flatMap { path ->
            val left = filter(path, path.azimuth, reference[0], path.weight, eq?.get(0))
            val right = filter(path, -path.azimuth, reference[1], path.weight, eq?.get(1))
            fun taps(extra: Double) = path.feeds.map { f ->
                val delay = ((f.extraMeters - earliest) / SOUND_SPEED * sampleRate + extra).coerceIn(0.0, maxDelay.toDouble())
                Tap(f.channel, f.gain.toFloat(), delay)
            }
            val itd = interauralSeconds(path.lateral) * sampleRate
            when {
                itd < 0.01 -> listOf(Route(taps(0.0), left, right))
                path.lateral < 0 -> listOf(Route(taps(0.0), left, null), Route(taps(itd), null, right)) // from the left
                else -> listOf(Route(taps(itd), left, null), Route(taps(0.0), null, right))
            }
        }
    }

    /** Woodworth's interaural delay for a sound [lateral] of the way to one side (its sine), s. */
    private fun interauralSeconds(lateral: Double): Double {
        val angle = asin(abs(lateral).coerceAtMost(1.0))
        return HEAD_RADIUS / SOUND_SPEED * (angle + sin(angle))
    }

    private fun filter(path: SoundPath, azimuth: Double, reference: DoubleArray, gain: Double, rest: DoubleArray?): FloatArray? {
        if (gain == 0.0) return null
        val db = DoubleArray(BINS) { k ->
            val f = hz(k)
            val relative = (table.leftLevel(azimuth, path.elevation, f) - reference[k]).coerceIn(LEAST_DB, MOST_DB)
            relative + (path.eq?.decibels(f) ?: 0.0) + (rest?.get(k) ?: 0.0)
        }
        return MinimumPhase.design(db, TAPS).also { h -> for (k in h.indices) h[k] *= gain.toFloat() }
    }

    private fun hz(bin: Int) = bin * sampleRate / (2.0 * (BINS - 1))

    private fun write(pcm: ByteArray, at: Int, value: Float) {
        val s = SoftLimit.of(value).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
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
        /** Woodworth's head radius, m. */
        private const val HEAD_RADIUS = 0.0875
        /** A way's turn that makes the filters again, degrees, and the head's move, m: a degree's at a metre. */
        private const val DEGREES = 1.0
        private const val METERS = 0.017
    }
}
