package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.HeadPose
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * The player's seat: where the head rests looking ahead, the music's rest (owner, 2026-12-13: ETS2's head looking ahead
 * stands 10 cm back and 8° down from its default place, as the seat is set in the game). From the default place it
 * follows the head over [SECONDS] while it looks ahead, so a seat moved in the game is taken and a short lean is not.
 */
internal class HeadSeat {
    var seat: HeadPose = HeadPose.REST
        private set

    /** The seat after a pose [p] held for [seconds]: from the default place, following [p] while it looks ahead. */
    fun update(p: HeadPose, seconds: Double): HeadPose {
        val s = seat
        val next = when {
            abs(Math.toDegrees(p.heading)) > AHEAD_DEGREES -> s
            else -> {
                val a = 1 - exp(-seconds / SECONDS)
                HeadPose(s.x + (p.x - s.x) * a, s.y + (p.y - s.y) * a, s.z + (p.z - s.z) * a, 0.0, s.pitch + (p.pitch - s.pitch) * a, 0.0)
            }
        }
        seat = next
        return next
    }

    /** Whether [p] is the [seat]: looking ahead from it, within a degree and half a centimetre. */
    fun rests(p: HeadPose, seat: HeadPose): Boolean {
        val d = sqrt((p.x - seat.x) * (p.x - seat.x) + (p.y - seat.y) * (p.y - seat.y) + (p.z - seat.z) * (p.z - seat.z))
        return d < 0.005 && listOf(p.heading, p.pitch - seat.pitch, p.roll).all { abs(Math.toDegrees(it)) < 1 }
    }

    companion object {
        /** The heading within which the head looks ahead, degrees. */
        const val AHEAD_DEGREES = 2.0
        /** How long the seat takes to follow the head looking ahead. */
        const val SECONDS = 2.0
    }
}
