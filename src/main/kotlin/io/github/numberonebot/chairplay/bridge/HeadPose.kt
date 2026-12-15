package io.github.numberonebot.chairplay.bridge

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The player's head in the car (telemetry flag bit 17): its place from its default one, m, along the cab's axes (x to
 * the right, y up, z to the back), where it looks ([forward]) and where its top points ([up]), in the same axes, any
 * length (owner, 2026-12-14: vectors, as the games' cameras and sound engines give them). [REST]: at its default place,
 * looking straight ahead.
 */
data class HeadPose(val x: Double, val y: Double, val z: Double, val forward: Axis, val up: Axis) {
    /** A direction in the cab's axes. */
    data class Axis(val x: Double, val y: Double, val z: Double) {
        val length get() = sqrt(x * x + y * y + z * z)
    }

    companion object {
        val REST = HeadPose(0.0, 0.0, 0.0, Axis(0.0, 0.0, -1.0), Axis(0.0, 1.0, 0.0))
        private const val AT = 200
        /** The record's size from which the head is given. */
        internal const val SIZE_WITH_HEAD = 236
        /** Further from its default place than this is no camera round the car (owner, 2026-12-13: a game's camera is the head too). */
        private const val REACH = 1000.0

        /**
         * The head at a place turned [heading] to the left, then [pitch] up, then [roll] counterclockwise as seen from
         * behind, radians: the angles a game such as ETS2 gives, made the record's vectors.
         */
        fun turned(x: Double, y: Double, z: Double, heading: Double, pitch: Double, roll: Double): HeadPose {
            // forward = Ry(h) Rx(p) Rz(r) (0, 0, -1), up = Ry(h) Rx(p) Rz(r) (0, 1, 0).
            val f = Axis(-sin(heading) * cos(pitch), sin(pitch), -cos(heading) * cos(pitch))
            val u0 = Axis(-sin(roll), cos(roll), 0.0)
            val u1 = Axis(u0.x, u0.y * cos(pitch) - u0.z * sin(pitch), u0.y * sin(pitch) + u0.z * cos(pitch))
            val u = Axis(u1.x * cos(heading) + u1.z * sin(heading), u1.y, -u1.x * sin(heading) + u1.z * cos(heading))
            return HeadPose(x, y, z, f, u)
        }

        /** Finite, within [REACH] of the default place, with both directions, in a record of [SIZE_WITH_HEAD] bytes or more; else none. */
        internal fun read(b: ByteBuffer, size: Int): HeadPose? {
            if (size < SIZE_WITH_HEAD) return null
            val v = DoubleArray(9) { b.getFloat(AT + 4 * it).toDouble() }
            if (v.any { !it.isFinite() } || (0..2).any { abs(v[it]) > REACH }) return null
            val forward = Axis(v[3], v[4], v[5])
            val up = Axis(v[6], v[7], v[8])
            if (forward.length < 1e-6 || up.length < 1e-6) return null
            return HeadPose(v[0], v[1], v[2], forward, up)
        }

        internal fun write(p: HeadPose, b: ByteBuffer) =
            listOf(p.x, p.y, p.z, p.forward.x, p.forward.y, p.forward.z, p.up.x, p.up.y, p.up.z)
                .forEachIndexed { i, v -> b.putFloat(AT + 4 * i, v.toFloat()) }
    }
}

/**
 * How the cab's walls colour a sound passing through them, as the game's three-band equalizer gives it: [lowDb] below
 * [lowHz], [midDb] between, [highDb] above [highHz], its crossovers 24 dB an octave.
 */
data class CabinEq(val lowDb: Double, val midDb: Double, val highDb: Double, val lowHz: Double, val highHz: Double) {
    /** The level at [hz], dB: the bands' gains blended in decibels by the crossovers' fourth-order slopes. */
    fun decibels(hz: Double): Double {
        val low = 1 / (1 + (hz / lowHz).pow(4))
        val high = (hz / highHz).pow(4).let { it / (1 + it) }
        return lowDb * low + highDb * high + midDb * (1 - low - high).coerceAtLeast(0.0)
    }
}

/**
 * The cab's box (telemetry flag bit 18), in the head's axes from its default place, which it holds, m: its [left] and
 * [right] sides (x), its [bottom] and [top] (y), its [front] and [back] (z). Past any face the head is in the street
 * (owner, 2026-12-13); only the sides matter in ETS2, whose cabs keep the head from the others. The cab's [eq] colours
 * a sound heard from outside.
 */
data class CabBox(
    val left: Double, val right: Double, val bottom: Double, val top: Double, val front: Double, val back: Double,
    val eq: CabinEq,
) {
    companion object {
        private const val AT = 236
        private const val EQ = 248
        /** The record's size from which the box is given. */
        internal const val SIZE_WITH_CAB = 253

        /** A crossover's step: 10 Hz times 2^(step/12), a twelfth of an octave. */
        private fun hz(step: Int) = 10 * 2.0.pow(step / 12.0)
        private fun step(hz: Double) = Math.round(12 * log2(hz / 10)).toInt().coerceIn(0, 255)

        /**
         * The faces either side of the default place, the gains within the game's -80 to 10 dB, and the crossovers
         * rising up to 22000 Hz; else none.
         */
        internal fun read(b: ByteBuffer, size: Int): CabBox? {
            if (size < SIZE_WITH_CAB) return null
            val m = DoubleArray(6) { b.getShort(AT + 2 * it) / 1000.0 }
            val eq = CabinEq(b.get(EQ).toDouble(), b.get(EQ + 1).toDouble(), b.get(EQ + 2).toDouble(),
                hz(b.get(EQ + 3).toInt() and 0xFF), hz(b.get(EQ + 4).toInt() and 0xFF))
            if (listOf(eq.lowDb, eq.midDb, eq.highDb).any { it !in -80.0..10.0 }) return null
            if (eq.highHz > 22000 || eq.lowHz >= eq.highHz) return null
            return CabBox(m[0], m[1], m[2], m[3], m[4], m[5], eq)
                .takeIf { it.left < 0 && it.right > 0 && it.bottom < 0 && it.top > 0 && it.front < 0 && it.back > 0 }
        }

        internal fun write(c: CabBox, b: ByteBuffer) {
            listOf(c.left, c.right, c.bottom, c.top, c.front, c.back)
                .forEachIndexed { i, v -> b.putShort(AT + 2 * i, Math.round(v * 1000).toInt().toShort()) }
            listOf(c.eq.lowDb, c.eq.midDb, c.eq.highDb).forEachIndexed { i, v -> b.put(EQ + i, Math.round(v).toInt().toByte()) }
            b.put(EQ + 3, step(c.eq.lowHz).toByte())
            b.put(EQ + 4, step(c.eq.highHz).toByte())
        }
    }
}

/** What the music's head stage hears from a game: the head, and the cab's box when the game gives it. */
data class HeadScene(val pose: HeadPose, val cab: CabBox?)
