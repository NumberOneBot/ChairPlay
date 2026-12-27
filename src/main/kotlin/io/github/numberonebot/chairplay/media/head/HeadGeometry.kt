package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.CabBox
import io.github.numberonebot.chairplay.bridge.CabinEq
import io.github.numberonebot.chairplay.bridge.HeadPose
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** One speaker's share of a path: its channel (0 left, 1 right), its level, and how much longer its way is than at rest, m. */
internal data class Feed(val channel: Int, val gain: Double, val extraMeters: Double)

/** A direction from the head in its own axes: degrees clockwise from the nose, degrees up, and its sine to the right. */
internal data class Direction(val azimuth: Double, val elevation: Double, val lateral: Double)

/**
 * A way the music reaches the head: the speakers [feeds] mixed, from [direction], through the cab's [eq] when the way
 * leaves the cab, and the whole at [weight].
 */
internal data class SoundPath(val feeds: List<Feed>, val direction: Direction, val eq: CabinEq?, val weight: Double) {
    val azimuth get() = direction.azimuth
    val elevation get() = direction.elevation
    val lateral get() = direction.lateral
}

/**
 * Where the music comes from for a head at [HeadPose], in the cab's axes from the head's default place.
 *
 * At rest the head looks ahead. The scene is always the speakers in the box; no seat is learned.
 *  - With the cab's box: two door speakers on its sides, [DOOR_DROP] below the default place and [DOOR_AHEAD] before it.
 *  - Without one: two speakers symmetric round it, [SPEAKER_DEGREES] each side of ahead, [SPEAKER_METERS] away, at
 *    ear height.
 * Past any face of the box the head is in the street. The music then reaches it from one point of the box, through the
 * cab's own equalizer: where the straight way from the far door's speaker leaves the cab.
 * The game switches its sound within about 5 cm; so does this, over [CROSSFADE_METERS] centred on the face.
 */
internal object HeadGeometry {
    const val SPEAKER_DEGREES = 30.0
    const val SPEAKER_METERS = 1.0
    /**
     * 35 cm under the head, so the near door stays inside KEMAR's -40° and up and down are heard.
     * At 25 cm the stage moves up to the A-pillars.
     */
    const val DOOR_DROP = -0.35
    /** 65 cm before the head: by the dashboard, at the front of the door. */
    const val DOOR_AHEAD = -0.65
    const val CROSSFADE_METERS = 0.05
    /**
     * How far from the cab the street's level falls as 1/distance; past it, 3 dB a doubling instead of 6.
     * At 6 dB the game's far cameras (behind, above, and cinematic) are too quiet.
     */
    private const val FAR_METERS = 3.0

    /** The level a head [out] metres from the box gets back past [FAR_METERS]: 1 nearer. */
    private fun farther(out: Double) = if (out <= FAR_METERS) 1.0 else sqrt(out / FAR_METERS)

    private fun place(p: HeadPose) = Vec(p.x, p.y, p.z)

    /** The two speakers, left then right, in the cab's axes. */
    private fun speakers(cab: CabBox?): List<Vec> {
        if (cab != null) return listOf(Vec(cab.left, DOOR_DROP, DOOR_AHEAD), Vec(cab.right, DOOR_DROP, DOOR_AHEAD))
        return listOf(-1, 1).map { side ->
            val a = Math.toRadians(SPEAKER_DEGREES) * side
            Vec(SPEAKER_METERS * sin(a), 0.0, -SPEAKER_METERS * cos(a))
        }
    }

    /** The ways to the head at [pose]; [cab] null: the head is always inside. */
    fun paths(pose: HeadPose, cab: CabBox?): List<SoundPath> {
        val head = place(pose)
        val speakers = speakers(cab)
        val restWay = speakers.map { it.length }
        val out = outside(head, cab)
        val paths = ArrayList<SoundPath>(3)
        if (out < 1) speakers.forEachIndexed { channel, at ->
            val v = at - head
            val feed = Feed(channel, restWay[channel] / v.length, v.length - restWay[channel])
            paths += SoundPath(listOf(feed), direction(v, pose), null, 1 - out)
        }
        if (out > 0 && cab != null) paths += throughCab(pose, head, cab, out, speakers, restWay)
        return paths
    }

    /** How far past each face [h] is (left, right, bottom, top, front, back), below 0 inside it. */
    private fun beyond(h: Vec, c: CabBox) =
        doubleArrayOf(c.left - h.x, h.x - c.right, c.bottom - h.y, h.y - c.top, c.front - h.z, h.z - c.back)

    /** How far the head is outside: 0 in, 1 out, the crossfade between. */
    private fun outside(head: Vec, cab: CabBox?): Double {
        cab ?: return 0.0
        val t = ((beyond(head, cab).max() + CROSSFADE_METERS / 2) / CROSSFADE_METERS).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t)
    }

    private fun throughCab(turn: HeadPose, head: Vec, c: CabBox, weight: Double, speakers: List<Vec>, restWay: List<Double>): SoundPath {
        // The far door for a head beside the cab, the middle for one behind or above it: a camera going round never jumps.
        val from = Vec((c.left + c.right - head.x).coerceIn(c.left, c.right), DOOR_DROP.coerceIn(c.bottom, c.top), DOOR_AHEAD.coerceIn(c.front, c.back))
        val way = head - from
        // The share of the way within the box: over 1 while the head is still inside it (the crossfade's inner half).
        val within = minOf(leaves(from.x, way.x, c.left, c.right), leaves(from.y, way.y, c.bottom, c.top), leaves(from.z, way.z, c.front, c.back))
        val point = head - way * (1 - within)
        val last = way.length * maxOf(0.0, 1 - within)
        val feeds = speakers.mapIndexed { channel, at ->
            val whole = (at - point).length + last
            Feed(channel, restWay[channel] / whole * farther(last), whole - restWay[channel])
        }
        return SoundPath(feeds, direction(from - head, turn), c.eq, weight)
    }

    /** After how many [step]s from [at] the way leaves [low]..[high]. */
    private fun leaves(at: Double, step: Double, low: Double, high: Double) = when {
        step > 0 -> (high - at) / step
        step < 0 -> (low - at) / step
        else -> Double.POSITIVE_INFINITY
    }

    /** The direction of [v] (cab axes, from the head) in the axes of a head turned as [turn] looks. */
    private fun direction(v: Vec, turn: HeadPose): Direction {
        // The head's axes in the cab's: back against where it looks, up made square to it, right from the two.
        val back = Vec(-turn.forward.x, -turn.forward.y, -turn.forward.z).unit
        val top = Vec(turn.up.x, turn.up.y, turn.up.z).let { it - back * it.dot(back) }.unit
        val right = top.cross(back)
        val h = Vec(v.dot(right), v.dot(top), v.dot(back))
        val ahead = -h.z
        return Direction(Math.toDegrees(atan2(h.x, ahead)), Math.toDegrees(atan2(h.y, hypot(h.x, ahead))), h.x / h.length)
    }

    private data class Vec(val x: Double, val y: Double, val z: Double) {
        operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
        operator fun times(k: Double) = Vec(x * k, y * k, z * k)
        val length get() = sqrt(x * x + y * y + z * z)
        val unit get() = this * (1 / length)
        fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
        fun cross(o: Vec) = Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    }
}
