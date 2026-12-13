package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.HeadPose
import kotlin.math.abs
import kotlin.math.exp

/**
 * The player's seat: where the head rests looking ahead, the music's rest (owner, 2026-12-13: ETS2's head looking ahead
 * stands 10 cm back and 8° down from its default place, as the seat is set in the game; taken from the default place
 * instead, the ear's notches moved 8° and the cab whistled). From the default place it follows the head over [SECONDS]
 * while it looks ahead inside the cab, so a seat moved in the game is taken and a short lean is not; a game's camera
 * outside the cab, still and looking ahead, never moves it.
 */
internal class HeadSeat {
    var seat: HeadPose = HeadPose.REST
        private set

    /** The seat after a pose [p] held for [seconds]; [inside]: the head is in the cab, where the seat may follow it. */
    fun update(p: HeadPose, seconds: Double, inside: Boolean): HeadPose {
        val s = seat
        if (inside && abs(Math.toDegrees(p.heading)) <= AHEAD_DEGREES) {
            val a = 1 - exp(-seconds / SECONDS)
            seat = HeadPose(s.x + (p.x - s.x) * a, s.y + (p.y - s.y) * a, s.z + (p.z - s.z) * a, 0.0, s.pitch + (p.pitch - s.pitch) * a, 0.0)
        }
        return seat
    }

    companion object {
        /** The heading within which the head looks ahead, degrees. */
        const val AHEAD_DEGREES = 2.0
        /** How long the seat takes to follow the head looking ahead. */
        const val SECONDS = 2.0
    }
}
