package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.CabWindows
import io.github.numberonebot.chairplay.bridge.CabinEq
import io.github.numberonebot.chairplay.bridge.HeadPose
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** One speaker's share of a path: its channel (0 left, 1 right), its level, and how much longer its way is than at rest, m. */
internal data class Feed(val channel: Int, val gain: Double, val extraMeters: Double)

/**
 * A way the music reaches the head: the speakers [feeds] mixed, from the direction [azimuth] (degrees, clockwise from
 * the nose) and [elevation] (up), [lateral] its share towards the right ear (-1 to 1), through the cab's [eq] when the
 * way leaves the cab by a window, and the whole at [weight].
 */
internal data class SoundPath(
    val feeds: List<Feed>,
    val azimuth: Double,
    val elevation: Double,
    val lateral: Double,
    val eq: CabinEq?,
    val weight: Double,
)

/**
 * Where the music comes from for a head at [HeadPose]: two speakers standing symmetric round the resting head
 * ([SPEAKER_DEGREES] each side of ahead, [SPEAKER_METERS] away, at ear height), heard straight inside the cab; past a
 * side window's plane, through the window's opening with the cab's own equalizer, as the game hears its street from
 * inside, mirrored (owner, 2026-12-09). The game switches its sound within about 5 cm; so does this, over
 * [CROSSFADE_METERS] centred on the plane.
 */
internal object HeadGeometry {
    const val SPEAKER_DEGREES = 30.0
    const val SPEAKER_METERS = 1.0
    const val CROSSFADE_METERS = 0.05
    /** The least way from the head to the opening, so its direction never turns over at the plane. */
    private const val NEAREST_OPENING = 0.02

    private val speakers = listOf(-1, 1).map { side ->
        val a = Math.toRadians(SPEAKER_DEGREES) * side
        Vec(SPEAKER_METERS * sin(a), 0.0, -SPEAKER_METERS * cos(a))
    }

    /** The ways to the head at [pose]; [windows] null: the head is always inside. */
    fun paths(pose: HeadPose, windows: CabWindows?): List<SoundPath> {
        val head = Vec(pose.x, pose.y, pose.z)
        val (out, window) = outside(pose, windows)
        val paths = ArrayList<SoundPath>(3)
        if (out < 1) speakers.forEachIndexed { channel, at ->
            val v = at - head
            paths += toward(pose, v, listOf(Feed(channel, SPEAKER_METERS / v.length, v.length - SPEAKER_METERS)), null, 1 - out)
        }
        if (out > 0 && windows != null && window != null) paths += throughWindow(pose, head, windows, window, out)
        return paths
    }

    /** How far the head is outside (0 in, 1 out, the crossfade between) and the plane it is past, or near. */
    private fun outside(pose: HeadPose, windows: CabWindows?): Pair<Double, Double?> {
        windows ?: return 0.0 to null
        val left = windows.left - pose.x
        val right = pose.x - windows.right
        val depth = maxOf(left, right)
        val t = ((depth + CROSSFADE_METERS / 2) / CROSSFADE_METERS).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t) to if (left >= right) windows.left else windows.right
    }

    private fun throughWindow(pose: HeadPose, head: Vec, w: CabWindows, plane: Double, weight: Double): SoundPath {
        val inward = if (plane < 0) 1.0 else -1.0
        val depth = maxOf(0.0, (head.x - plane) * -inward)
        val opening = Vec(plane, head.y.coerceIn(w.bottom, w.top), head.z.coerceIn(w.front, w.back))
        // From the head, the opening lies back towards the cab, however near the plane the head is.
        val toOpening = Vec(inward * maxOf(depth, NEAREST_OPENING), opening.y - head.y, opening.z - head.z)
        val last = hypot(depth, hypot(opening.y - head.y, opening.z - head.z))
        val feeds = speakers.mapIndexed { channel, at ->
            val way = (at - opening).length + last
            Feed(channel, SPEAKER_METERS / way, way - SPEAKER_METERS)
        }
        return toward(pose, toOpening, feeds, w.eq, weight)
    }

    /** A path whose sound reaches the head along [v] (cab axes, from the head), turned into the head's own axes. */
    private fun toward(pose: HeadPose, v: Vec, feeds: List<Feed>, eq: CabinEq?, weight: Double): SoundPath {
        val h = v.rotateY(-pose.heading).rotateX(-pose.pitch).rotateZ(-pose.roll)
        val ahead = -h.z
        return SoundPath(
            feeds,
            azimuth = Math.toDegrees(atan2(h.x, ahead)),
            elevation = Math.toDegrees(atan2(h.y, hypot(h.x, ahead))),
            lateral = h.x / h.length,
            eq = eq,
            weight = weight,
        )
    }

    /** The two ears' shares of a sound from [lateral], equal power, the speakers' own places giving all to one ear. */
    fun earShares(lateral: Double): Pair<Double, Double> {
        val edge = sin(Math.toRadians(SPEAKER_DEGREES))
        val p = ((lateral + edge) / (2 * edge)).coerceIn(0.0, 1.0)
        return if (p == 0.0) 1.0 to 0.0 else if (p == 1.0) 0.0 to 1.0 else cos(Math.PI / 2 * p) to sin(Math.PI / 2 * p)
    }

    private data class Vec(val x: Double, val y: Double, val z: Double) {
        operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
        val length get() = sqrt(x * x + y * y + z * z)
        fun rotateY(a: Double) = Vec(x * cos(a) + z * sin(a), y, -x * sin(a) + z * cos(a))
        fun rotateX(a: Double) = Vec(x, y * cos(a) - z * sin(a), y * sin(a) + z * cos(a))
        fun rotateZ(a: Double) = Vec(x * cos(a) - y * sin(a), x * sin(a) + y * cos(a), z)
    }
}
