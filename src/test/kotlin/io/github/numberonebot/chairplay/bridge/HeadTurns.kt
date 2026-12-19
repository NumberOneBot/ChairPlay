package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.bridge.HeadPose.Axis
import kotlin.math.cos
import kotlin.math.sin

/**
 * The head at a place turned [heading] to the left, then [pitch] up, then [roll] counterclockwise as seen from behind,
 * radians, made the record's vectors: the tests' way to pose a head by angles, as games send vectors.
 */
fun HeadPose.Companion.turned(x: Double, y: Double, z: Double, heading: Double, pitch: Double, roll: Double): HeadPose {
    // forward = Ry(h) Rx(p) Rz(r) (0, 0, -1), up = Ry(h) Rx(p) Rz(r) (0, 1, 0).
    val f = Axis(-sin(heading) * cos(pitch), sin(pitch), -cos(heading) * cos(pitch))
    val u0 = Axis(-sin(roll), cos(roll), 0.0)
    val u1 = Axis(u0.x, u0.y * cos(pitch) - u0.z * sin(pitch), u0.y * sin(pitch) + u0.z * cos(pitch))
    val u = Axis(u1.x * cos(heading) + u1.z * sin(heading), u1.y, -u1.x * sin(heading) + u1.z * cos(heading))
    return HeadPose(x, y, z, f, u)
}
