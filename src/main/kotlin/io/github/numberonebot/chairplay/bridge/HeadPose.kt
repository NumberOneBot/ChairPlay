package io.github.numberonebot.chairplay.bridge

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The player's head in the car (telemetry flag bit 17), for the music's head stage.
 *
 * [x], [y], [z]: offset from its default place in m, along the cab's axes (x right, y up, z back).
 * [forward] and [up] are vectors of any length in those axes, as games' cameras and sound engines give them.
 * [REST] is the default place, looking straight ahead.
 */
data class HeadPose(val x: Double, val y: Double, val z: Double, val forward: Axis, val up: Axis) {
    /** A direction or a place in the cab's axes. */
    data class Axis(val x: Double, val y: Double, val z: Double) {
        val length get() = sqrt(x * x + y * y + z * z)
    }

    companion object {
        val REST = HeadPose(0.0, 0.0, 0.0, Axis(0.0, 0.0, -1.0), Axis(0.0, 1.0, 0.0))
        private const val AT = 200
        /** The record's size from which the head is given. */
        internal const val SIZE_WITH_HEAD = 236
        /** A game's camera counts as the head too; beyond this many m it is no camera round the car. */
        private const val REACH = 1000.0

        /** The head if finite, within [REACH], with both directions, in a record of [SIZE_WITH_HEAD] bytes or more; else null. */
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
 * The cab's box (telemetry flag bit 18): faces in m from the head's default place, in the head's axes.
 *
 * Past any face the head is outside the cab. In ETS2 only the sides matter, as its cabs keep the head off the others.
 * [eq] colours a sound heard from outside.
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
         * The box if its faces lie either side of the default place, its gains within the game's -80 to 10 dB,
         * and its low crossover below the high one, at most 22000 Hz; else null.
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

/** The car's two speakers (telemetry flag bit 20): places in m from the head's default place, in the head's axes. */
data class CarSpeakers(val left: HeadPose.Axis, val right: HeadPose.Axis) {
    companion object {
        private const val AT = 362
        /** The record's size from which the speakers are given. */
        internal const val SIZE_WITH_SPEAKERS = 374

        /** Both speakers, in a record of [SIZE_WITH_SPEAKERS] bytes or more; null when one stands in the head's default place. */
        internal fun read(b: ByteBuffer, size: Int): CarSpeakers? {
            if (size < SIZE_WITH_SPEAKERS) return null
            val m = DoubleArray(6) { b.getShort(AT + 2 * it) / 1000.0 }
            return CarSpeakers(HeadPose.Axis(m[0], m[1], m[2]), HeadPose.Axis(m[3], m[4], m[5]))
                .takeIf { it.left.length > 0 && it.right.length > 0 }
        }

        internal fun write(s: CarSpeakers, b: ByteBuffer) =
            listOf(s.left.x, s.left.y, s.left.z, s.right.x, s.right.y, s.right.z)
                .forEachIndexed { i, v -> b.putShort(AT + 2 * i, Math.round(v * 1000).toInt().toShort()) }
    }
}

/** What the music's head stage hears from a game: the head, the speakers, and the cab's box when the game gives it. */
data class HeadScene(val pose: HeadPose, val speakers: CarSpeakers, val cab: CabBox?)
