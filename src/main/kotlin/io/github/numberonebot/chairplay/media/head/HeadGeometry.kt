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
 * Where the music comes from for a head at [HeadPose] seated at [seat] (its rest: the player's seat looking ahead,
 * [HeadSeat]), all in the cab's axes from the head's default place (owner, 2026-12-13: the scene is always the speakers
 * in the box). With the cab's box, two speakers in its doors, on its sides, [DOOR_DROP] below the default place and
 * [DOOR_AHEAD] before it, as a truck's are; without one, two speakers standing symmetric round the seat
 * ([SPEAKER_DEGREES] each side of ahead, [SPEAKER_METERS] away, at ear height). Past any face
 * of the box the head is in the street (owner, 2026-12-13): the music reaches it from the nearest point of the box
 * with the cab's own equalizer, as the game hears its street from inside, mirrored (owner, 2026-12-09). The game
 * switches its sound within about 5 cm; so does this, over [CROSSFADE_METERS] centred on the face.
 */
internal object HeadGeometry {
    const val SPEAKER_DEGREES = 30.0
    const val SPEAKER_METERS = 1.0
    const val DOOR_DROP = -0.55
    const val DOOR_AHEAD = -0.35
    const val CROSSFADE_METERS = 0.05
    /** The least way from the head to the box, so its direction never turns over at the face. */
    private const val NEAREST_OPENING = 0.02
    /**
     * How far from the cab the street's level falls as 1/distance; past it 3 dB a doubling, not 6 (owner, 2026-12-13:
     * the game's cameras following the truck from afar, behind, above, and cinematic, were too quiet; near ones fine).
     */
    private const val FAR_METERS = 3.0

    /** The level a head [out] metres from the box gets back past [FAR_METERS]: 1 nearer. */
    private fun farther(out: Double) = if (out <= FAR_METERS) 1.0 else sqrt(out / FAR_METERS)

    private fun place(p: HeadPose) = Vec(p.x, p.y, p.z)

    /** Without the cab's box, how near its default place the head is in the seat. */
    private const val SEAT_REACH = 0.5

    /** The two speakers, left then right, in the cab's axes. */
    private fun speakers(cab: CabBox?, seat: HeadPose): List<Vec> {
        if (cab != null) return listOf(Vec(cab.left, DOOR_DROP, DOOR_AHEAD), Vec(cab.right, DOOR_DROP, DOOR_AHEAD))
        val at = place(seat)
        return listOf(-1, 1).map { side ->
            val a = Math.toRadians(SPEAKER_DEGREES) * side
            Vec(at.x + SPEAKER_METERS * sin(a), at.y, at.z - SPEAKER_METERS * cos(a))
        }
    }

    /** Each speaker's direction from the seat, looking ahead: what each ear hears its own speaker from at rest. */
    fun restDirections(cab: CabBox?, seat: HeadPose): List<Direction> =
        speakers(cab, seat).map { direction(it - place(seat), HeadPose.REST) }

    /** Whether the head at [pose] is in the cab, where the seat may follow it: in its box, or near its default place without one. */
    fun inside(pose: HeadPose, cab: CabBox?): Boolean =
        cab?.let { c -> beyond(place(pose), c).all { it <= 0 } } ?: (place(pose).length <= SEAT_REACH)

    /** The ways to the head at [pose] seated at [seat]; [cab] null: the head is always inside. */
    fun paths(pose: HeadPose, cab: CabBox?, seat: HeadPose = HeadPose.REST): List<SoundPath> {
        val head = place(pose)
        val turn = HeadPose(0.0, 0.0, 0.0, pose.heading - seat.heading, pose.pitch - seat.pitch, pose.roll - seat.roll)
        val speakers = speakers(cab, seat)
        val restWay = speakers.map { (it - place(seat)).length }
        val (out, face) = outside(head, cab)
        val paths = ArrayList<SoundPath>(3)
        if (out < 1) speakers.forEachIndexed { channel, at ->
            val v = at - head
            val feed = Feed(channel, restWay[channel] / v.length, v.length - restWay[channel])
            paths += SoundPath(listOf(feed), direction(v, turn), null, 1 - out)
        }
        if (out > 0 && cab != null) paths += throughCab(turn, head, cab, face, out, speakers, restWay)
        return paths
    }

    /** How far past each face [h] is (left, right, bottom, top, front, back), below 0 inside it. */
    private fun beyond(h: Vec, c: CabBox) =
        doubleArrayOf(c.left - h.x, h.x - c.right, c.bottom - h.y, h.y - c.top, c.front - h.z, h.z - c.back)

    /** How far the head is outside (0 in, 1 out, the crossfade between) and the face it is past, or nearest. */
    private fun outside(head: Vec, cab: CabBox?): Pair<Double, Int> {
        cab ?: return 0.0 to 0
        val d = beyond(head, cab)
        val face = d.indices.maxBy { d[it] }
        val t = ((d[face] + CROSSFADE_METERS / 2) / CROSSFADE_METERS).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t) to face
    }

    private fun throughCab(turn: HeadPose, head: Vec, c: CabBox, face: Int, weight: Double, speakers: List<Vec>, restWay: List<Double>): SoundPath {
        val depth = maxOf(0.0, beyond(head, c)[face])
        // The nearest point of the box, on [face] while the head is still inside it (the crossfade's inner half).
        val near = doubleArrayOf(head.x.coerceIn(c.left, c.right), head.y.coerceIn(c.bottom, c.top), head.z.coerceIn(c.front, c.back))
        val axis = face / 2
        near[axis] = doubleArrayOf(c.left, c.right, c.bottom, c.top, c.front, c.back)[face]
        val point = Vec(near[0], near[1], near[2])
        val inward = if (face % 2 == 0) 1.0 else -1.0
        // From the head, the box lies back towards the cab, however near the face the head is.
        val offset = doubleArrayOf(point.x - head.x, point.y - head.y, point.z - head.z)
        val last = sqrt(offset.indices.sumOf { (if (it == axis) depth else offset[it]).let { v -> v * v } })
        offset[axis] = inward * maxOf(depth, NEAREST_OPENING)
        val feeds = speakers.mapIndexed { channel, at ->
            val way = (at - point).length + last
            Feed(channel, restWay[channel] / way * farther(last), way - restWay[channel])
        }
        return SoundPath(feeds, direction(Vec(offset[0], offset[1], offset[2]), turn), c.eq, weight)
    }

    /** The direction of [v] (cab axes, from the head) in the axes of a head turned by [turn]. */
    private fun direction(v: Vec, turn: HeadPose): Direction {
        val h = v.rotateY(-turn.heading).rotateX(-turn.pitch).rotateZ(-turn.roll)
        val ahead = -h.z
        return Direction(Math.toDegrees(atan2(h.x, ahead)), Math.toDegrees(atan2(h.y, hypot(h.x, ahead))), h.x / h.length)
    }

    private data class Vec(val x: Double, val y: Double, val z: Double) {
        operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
        val length get() = sqrt(x * x + y * y + z * z)
        fun rotateY(a: Double) = Vec(x * cos(a) + z * sin(a), y, -x * sin(a) + z * cos(a))
        fun rotateX(a: Double) = Vec(x, y * cos(a) - z * sin(a), y * sin(a) + z * cos(a))
        fun rotateZ(a: Double) = Vec(x * cos(a) - y * sin(a), x * sin(a) + y * cos(a), z)
    }
}
