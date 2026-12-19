package io.github.numberonebot.chairplay.media.head

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The left ear's level by direction and frequency, from MIT KEMAR's compact set (Gardner and Martin, MIT Media Lab,
 * 1994; hrtf/kemar.bin, made by tools/hrtf/kemar_table.py). The head is symmetric: the right ear at an azimuth is the
 * left ear at its mirror. Directions between the measured ones and frequencies between the bins are interpolated
 * linearly in decibels.
 */
internal class HrtfTable private constructor(
    private val elevations: IntArray,
    /** Per ring, per direction round it (clockwise from ahead), [bins] levels in dB. */
    private val rings: Array<Array<FloatArray>>,
    private val bins: Int,
) {
    /** The hertz between two bins: the compact set's 128 samples at 44.1 kHz. */
    private val binHz = SAMPLE_RATE / (2.0 * (bins - 1))

    /**
     * The left ear's level in dB at [hz] for a sound from [azimuth] and [elevation].
     * Azimuth is degrees clockwise from ahead, to the right; elevation is degrees up, held to the measured -40 to 90.
     * Above the highest bin, the level is the highest bin's.
     */
    fun leftLevel(azimuth: Double, elevation: Double, hz: Double): Double {
        val bin = (hz / binHz).coerceIn(0.0, bins - 1.0)
        val el = elevation.coerceIn(elevations.first().toDouble(), elevations.last().toDouble())
        val upper =elevations.indexOfFirst { it >= el }
        if (upper <= 0) return ring(0, azimuth, bin)
        val lower = upper - 1
        val t = (el - elevations[lower]) / (elevations[upper] - elevations[lower])
        return ring(lower, azimuth, bin) * (1 - t) + ring(upper, azimuth, bin) * t
    }

    private fun ring(index: Int, azimuth: Double, bin: Double): Double {
        val ring = rings[index]
        val at = ((azimuth % 360 + 360) % 360) / 360 * ring.size
        val a = at.toInt() % ring.size
        val b = (a + 1) % ring.size
        val t = at - at.toInt()
        return level(ring[a], bin) * (1 - t) + level(ring[b], bin) * t
    }

    private fun level(levels: FloatArray, bin: Double): Double {
        val a = bin.toInt().coerceAtMost(bins - 2)
        val t = bin - a
        return levels[a] * (1 - t) + levels[a + 1] * t
    }

    companion object {
        private const val SAMPLE_RATE = 44_100.0

        /** The shipped set, read once. */
        val KEMAR: HrtfTable by lazy {
            val bytes = HrtfTable::class.java.getResourceAsStream("/hrtf/kemar.bin")?.use { it.readBytes() }
                ?: error("hrtf/kemar.bin missing")
            parse(bytes)
        }

        fun parse(bytes: ByteArray): HrtfTable {
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(bytes.size > 8 && String(bytes, 0, 4, Charsets.US_ASCII) == "KEMR") { "not a KEMAR table" }
            b.position(4)
            val bins = b.short.toInt()
            val count = b.short.toInt()
            val elevations = IntArray(count)
            val rings = Array(count) { r ->
                elevations[r] = b.short.toInt()
                val directions = b.short.toInt() and 0xFFFF
                Array(directions) { FloatArray(bins) { b.short / 100f } }
            }
            return HrtfTable(elevations, rings, bins)
        }
    }
}
