package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.CarSpeakers
import io.github.numberonebot.chairplay.bridge.HeadPose
import io.github.numberonebot.chairplay.bridge.HeadScene
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The music's head stage: stereo 16-bit PCM changed in place by where the player's head is in the cab.
 *
 * It is the last step before the sound device. With no head, or a mono stream, the sound is left bit for bit.
 * Otherwise each speaker reaches each ear by [HeadGeometry]'s paths, at rest too. Each way is:
 *  - delayed and scaled by its change from the head's default place;
 *  - filtered by the ear's HRTF for its direction over the diffuse field (the HRTF's mean over all directions),
 *    as a minimum-phase filter ([MinimumPhase]);
 *  - for a way out by a window, also filtered by the cab's equalizer, joined into that filter.
 * By ear, the diffuse field beats equalizing to the ear's own speaker at rest.
 * Dry: no room sound. A new pose crossfades from the old one over the block, so a turn never clicks.
 * The stage adds no latency of its own.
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
     * The ways a head hears the speakers, redesigned only once a way turns over [DEGREES] or the head moves over [METERS].
     * A game's head never stays still, and each new design costs as much as rendering the block.
     */
    private class Design(val scene: HeadScene, val paths: List<SoundPath>) {
        fun near(o: Design): Boolean {
            val a = scene.pose
            val b = o.scene.pose
            return scene.cab == o.scene.cab && scene.speakers == o.scene.speakers && paths.size == o.paths.size &&
                paths.map { it.eq != null } == o.paths.map { it.eq != null } &&
                hypot(hypot(a.x - b.x, a.y - b.y), a.z - b.z) <= METERS &&
                paths.zip(o.paths).all { (p, q) -> abs(turn(p.azimuth - q.azimuth)) <= DEGREES && abs(p.elevation - q.elevation) <= DEGREES }
        }

        private fun turn(degrees: Double) = (degrees + 540.0) % 360.0 - 180.0
    }

    private val diffuseField: DoubleArray by lazy { diffuseField(table, sampleRate) }

    /** Changes the first [length] bytes of [pcm] (interleaved, [channels] of them) for [scene]; null: no head. */
    fun process(pcm: ByteArray, length: Int, channels: Int, scene: HeadScene?) {
        if (channels != 2) return
        val frames = length / 4
        if (frames == 0) return
        load(pcm, frames)
        val design = scene?.let { Design(it, HeadGeometry.paths(it.pose, it.speakers, it.cab)) }
        val routes = when {
            design == null -> null
            designed?.near(design) == true -> current
            else -> routes(design)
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
     * filters. Each ear's filter is its HRTF over the diffuse field. Both ears hear every path, the far one behind the
     * near one by the head's interaural delay, so a head turned away still hears with its far ear.
     */
    private fun routes(design: Design): List<Route> {
        val paths = design.paths
        val earliest = minOf(0.0, paths.flatMap { it.feeds }.minOf { it.extraMeters })
        return paths.flatMap { path ->
            // The right ear hears from an azimuth as the left ear from its mirror.
            val left = filter(path, path.azimuth, path.weight)
            val right = filter(path, -path.azimuth, path.weight)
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

    private fun filter(path: SoundPath, azimuth: Double, gain: Double): FloatArray? {
        if (gain == 0.0) return null
        val db = DoubleArray(BINS) { k ->
            val f = hz(k)
            (table.leftLevel(azimuth, path.elevation, f) - diffuseField[k]).coerceIn(LEAST_DB, MOST_DB) + (path.eq?.decibels(f) ?: 0.0)
        }
        return MinimumPhase.design(db, TAPS).also { h -> for (k in h.indices) h[k] *= gain.toFloat() }
    }

    private fun hz(bin: Int) = hz(bin, sampleRate)

    private fun write(pcm: ByteArray, at: Int, value: Float) {
        val s = SoftLimit.of(value).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        pcm[at] = s.toByte()
        pcm[at + 1] = (s shr 8).toByte()
    }

    companion object {
        // A diffuse field costs about 25 ms, more than a 21 ms block: made once per rate, not on each new music stream
        private val fields = ConcurrentHashMap<Pair<HrtfTable, Int>, DoubleArray>()

        /** The left ear's diffuse field, dB a bin: its HRTF's power over all directions, weighted by solid angle. */
        internal fun diffuseField(table: HrtfTable, sampleRate: Int): DoubleArray = fields.computeIfAbsent(table to sampleRate) {
            DoubleArray(BINS) { k ->
                var power = 0.0
                var weight = 0.0
                for (el in -40..90 step 5) for (az in 0 until 360 step 5) {
                    val w = cos(Math.toRadians(el.toDouble()))
                    power += w * 10.0.pow(table.leftLevel(az.toDouble(), el.toDouble(), hz(k, sampleRate)) / 10)
                    weight += w
                }
                10 * log10(power / weight) + DIFFUSE_TRIM_DB
            }
        }

        /**
         * Gets Binaural 3D ready off the audio thread as it turns on, so no stream waits.
         * It makes the fields for the music's usual rates and runs a few idle filter designs. The JVM then has that
         * code compiled before the first real design, which costs about 20 ms cold.
         */
        fun warm(): Thread = Thread({
            MUSIC_RATES.forEach { diffuseField(HrtfTable.KEMAR, it) }
            val idle = ByteArray(4 * 1024)
            val speakers = CarSpeakers(HeadPose.Axis(-1.0, 0.0, -1.0), HeadPose.Axis(1.0, 0.0, -1.0))
            for (turn in 0 until WARM_DESIGNS) {
                val head = HeadPose.REST.copy(forward = HeadPose.Axis(sin(turn.toDouble()), 0.0, -cos(turn.toDouble())))
                HeadRenderer(MUSIC_RATES.last()).process(idle, idle.size, 2, HeadScene(head, speakers, null))
            }
        }, "binaural-warm").apply { isDaemon = true; start() }

        private const val WARM_DESIGNS = 24

        private val MUSIC_RATES = intArrayOf(44_100, 48_000)

        private fun hz(bin: Int, sampleRate: Int) = bin * sampleRate / (2.0 * (BINS - 1))

        /** Each filter's length: 1.3 ms at 48 kHz, enough for the HRTF's changes above a few hundred hertz. */
        const val TAPS = 64
        /** The design grid: 256 points round the circle. */
        private const val BINS = 129
        private const val SOUND_SPEED = 343.0
        private const val MAX_DELAY_SECONDS = 0.02
        /** How far a filter may cut or boost, dB: a measured notch's depth, and a near ear's gain. */
        private const val LEAST_DB = -40.0
        private const val MOST_DB = 15.0
        /** Lifted from the diffuse field, dB, so the music at rest is about as loud as sent (set by A/B listening). */
        private const val DIFFUSE_TRIM_DB = 4.0
        /** Woodworth's head radius, m. */
        private const val HEAD_RADIUS = 0.0875
        /** A way's turn that makes the filters again, degrees, and the head's move, m: a degree's at a metre. */
        private const val DEGREES = 1.0
        private const val METERS = 0.017
    }
}
