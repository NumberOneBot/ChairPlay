package io.github.numberonebot.chairplay.media.head

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/**
 * The correction that gives each ear at rest the music's own balance (owner, 2026-12-13): with the cab's speakers
 * heard by both ears, the far one's bass sums into each, 4 dB more below a few hundred hertz, and a loud track
 * clipped. Each ear's response at rest to a sound in both channels, smoothed over a third of an octave, is turned
 * over; evened out so, it lost its warmth (owner, 2026-12-13), so the bass keeps [BASS_DB] more below [BASS_HZ], and
 * the music its own loudness, its peaks rounded by [SoftLimit].
 */
internal object RestEqualizer {
    const val BASS_DB = 2.0
    private const val BASS_HZ = 200.0
    /** The most it lifts or cuts, dB: a notch of the rest's own response is never filled. */
    private const val MOST_DB = 12.0

    /**
     * Each ear's correction in dB, one per bin from 0 Hz to half of [rate] ([bins], a power of 2 plus one), for its
     * impulse response at rest in [responses].
     */
    fun correction(responses: Array<FloatArray>, bins: Int, rate: Int): Array<DoubleArray> = Array(responses.size) { ear ->
        val power = power(responses[ear], bins)
        DoubleArray(bins) { k ->
            val hz = k * rate / (2.0 * (bins - 1))
            // A third of an octave round the bin, and two bins each side at least (375 Hz at 48 kHz): the head's own
            // comb (the far ear's interaural delay) is left as it is, as the filters' 64 taps could not follow it.
            val low = hz / 2.0.pow(1.0 / 6)
            val high = hz * 2.0.pow(1.0 / 6)
            val band = (0 until bins).filter { j -> abs(j - k) <= 2 || (j * rate / (2.0 * (bins - 1))) in low..high }
            val level = 10 * log10(band.sumOf { power[it] } / band.size)
            (-level).coerceIn(-MOST_DB, MOST_DB) + BASS_DB / (1 + (hz / BASS_HZ).pow(2))
        }
    }

    /** The power at each bin of [response]'s spectrum, zero-padded to the bins' length. */
    private fun power(response: FloatArray, bins: Int): DoubleArray {
        val n = 2 * (bins - 1)
        val re = DoubleArray(n) { if (it < response.size) response[it].toDouble() else 0.0 }
        val im = DoubleArray(n)
        MinimumPhase.fft(re, im, inverse = false)
        return DoubleArray(bins) { k -> (re[k] * re[k] + im[k] * im[k]).coerceAtLeast(1e-12) }
    }
}
