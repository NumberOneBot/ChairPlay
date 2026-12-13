package io.github.numberonebot.chairplay.media.head

import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh

/**
 * The head stage's output rounded at its peaks rather than cut at full scale (owner, 2026-12-13): the music at its own
 * loudness with its bass a little warmer reaches past 16 bits on a loud track. Below [KNEE] a sample is as it is; above,
 * it bends smoothly towards full scale and never reaches it. Per sample: no delay, nothing held.
 */
internal object SoftLimit {
    private const val FULL = 32767.0
    /** -2 dB of full scale. */
    private const val KNEE = 0.794 * FULL

    fun of(value: Float): Float {
        val a = abs(value.toDouble())
        if (a <= KNEE) return value
        return (sign(value.toDouble()) * (KNEE + (FULL - KNEE) * tanh((a - KNEE) / (FULL - KNEE)))).toFloat()
    }
}
