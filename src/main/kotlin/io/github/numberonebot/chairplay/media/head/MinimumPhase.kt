package io.github.numberonebot.chairplay.media.head

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/**
 * Minimum-phase FIR design by the real cepstrum (homomorphic method).
 * The log magnitude's cepstrum is folded onto its causal half and exponentiated back. It is then cut to the taps
 * wanted, with a half-Hann fade over its last quarter. A flat 0 dB response gives a unit impulse.
 */
internal object MinimumPhase {
    /** A FIR of [taps] following [decibels], one level per bin from 0 Hz to half the rate (a power of 2, plus one). */
    fun design(decibels: DoubleArray, taps: Int): FloatArray {
        val n = 2 * (decibels.size - 1)
        require(n >= taps && n and (n - 1) == 0) { "bins must be a power of 2 plus one, the taps no more than twice that" }
        val re = DoubleArray(n) { k -> decibels[if (k <= n / 2) k else n - k] * ln(10.0) / 20 }
        val im = DoubleArray(n)
        fft(re, im, inverse = true)
        // The cepstrum's causal half, doubled, makes the log spectrum of the minimum-phase filter.
        for (k in 1 until n / 2) re[k] *= 2
        for (k in n / 2 + 1 until n) re[k] = 0.0
        im.fill(0.0)
        fft(re, im, inverse = false)
        for (k in 0 until n) {
            val m = exp(re[k])
            val p = im[k]
            re[k] = m * cos(p)
            im[k] = m * sin(p)
        }
        fft(re, im, inverse = true)
        val fade = taps / 4
        return FloatArray(taps) { i ->
            val w = if (i < taps - fade) 1.0 else 0.5 * (1 + cos(PI * (i - (taps - fade) + 1) / (fade + 1)))
            (re[i] * w).toFloat()
        }
    }

    /** In-place radix-2 FFT; the inverse divides by the length. */
    fun fft(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var len = 2
        while (len <= n) {
            val angle = (if (inverse) 2 else -2) * PI / len
            for (start in 0 until n step len) {
                for (k in 0 until len / 2) {
                    val wr = cos(angle * k)
                    val wi = sin(angle * k)
                    val a = start + k
                    val b = a + len / 2
                    val xr = re[b] * wr - im[b] * wi
                    val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr
                    im[b] = im[a] - xi
                    re[a] += xr
                    im[a] += xi
                }
            }
            len = len shl 1
        }
        if (inverse) for (i in 0 until n) {
            re[i] /= n
            im[i] /= n
        }
    }
}
