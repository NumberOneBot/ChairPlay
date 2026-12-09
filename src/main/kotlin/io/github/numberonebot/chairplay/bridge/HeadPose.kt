package io.github.numberonebot.chairplay.bridge

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow

/**
 * The player's head in the car (telemetry flag bit 15): its place from its default one, m, along the cab's axes (x to
 * the right, y up, z to the back), and its turn, radians: [heading] to the left, [pitch] up, [roll] counterclockwise as
 * seen from behind, applied in that order. All zero: the head at its default place, looking straight ahead.
 */
data class HeadPose(val x: Double, val y: Double, val z: Double, val heading: Double, val pitch: Double, val roll: Double) {
    val atRest: Boolean get() = this == REST

    companion object {
        val REST = HeadPose(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        private const val AT = 156
        /** The record's size from which the head is given. */
        internal const val SIZE_WITH_HEAD = 180
        /** Further from its default place than this is no head in a car seat. */
        private const val REACH = 2.0

        /** Finite, within [REACH] of the default place, in a record of [SIZE_WITH_HEAD] bytes or more; else none. */
        internal fun read(b: ByteBuffer, size: Int): HeadPose? {
            if (size < SIZE_WITH_HEAD) return null
            val v = DoubleArray(6) { b.getFloat(AT + 4 * it).toDouble() }
            if (v.any { !it.isFinite() } || (0..2).any { abs(v[it]) > REACH }) return null
            return HeadPose(v[0], v[1], v[2], v[3], v[4], v[5])
        }

        internal fun write(p: HeadPose, b: ByteBuffer) =
            listOf(p.x, p.y, p.z, p.heading, p.pitch, p.roll).forEachIndexed { i, v -> b.putFloat(AT + 4 * i, v.toFloat()) }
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
 * The cab's side windows (telemetry flag bit 16), in the head's axes from its default place, m: the planes of the
 * [left] window (x, below 0) and the [right] one (above 0), past which the head is out of the cab; the opening both
 * share, from its [bottom] to its [top] (y) and from its [front] to its [back] (z, the back above the front); and the
 * cab's [eq] for a sound heard through them.
 */
data class CabWindows(
    val left: Double, val right: Double, val bottom: Double, val top: Double, val front: Double, val back: Double,
    val eq: CabinEq,
) {
    companion object {
        private const val AT = 180
        /** The record's size from which the windows are given. */
        internal const val SIZE_WITH_WINDOWS = 224

        /**
         * Finite, the planes either side of the default place, the opening not empty, the gains within the game's -80 to
         * 10 dB, and the crossovers rising within 10 to 22000 Hz; else none.
         */
        internal fun read(b: ByteBuffer, size: Int): CabWindows? {
            if (size < SIZE_WITH_WINDOWS) return null
            val v = DoubleArray(11) { b.getFloat(AT + 4 * it).toDouble() }
            if (v.any { !it.isFinite() }) return null
            val eq = CabinEq(v[6], v[7], v[8], v[9], v[10])
            if (listOf(eq.lowDb, eq.midDb, eq.highDb).any { it !in -80.0..10.0 }) return null
            if (eq.lowHz < 10 || eq.highHz > 22000 || eq.lowHz >= eq.highHz) return null
            val w = CabWindows(v[0], v[1], v[2], v[3], v[4], v[5], eq)
            return w.takeIf { it.left < 0 && it.right > 0 && it.bottom < it.top && it.front < it.back }
        }

        internal fun write(w: CabWindows, b: ByteBuffer) =
            listOf(w.left, w.right, w.bottom, w.top, w.front, w.back, w.eq.lowDb, w.eq.midDb, w.eq.highDb, w.eq.lowHz, w.eq.highHz)
                .forEachIndexed { i, v -> b.putFloat(AT + 4 * i, v.toFloat()) }
    }
}

/** What the music's head stage hears from a game: the head, and the cab's windows when the game gives them. */
data class HeadScene(val pose: HeadPose, val windows: CabWindows?)
