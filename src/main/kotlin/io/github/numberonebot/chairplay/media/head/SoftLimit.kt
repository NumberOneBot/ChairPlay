package io.github.numberonebot.chairplay.media.head

import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh

/**
 * Rounds the head stage's peaks instead of clipping them at full scale.
 *
 * An ear's gain at some frequencies is above the diffuse field's (HeadRenderer's MOST_DB, less its DIFFUSE_TRIM_DB).
 * So a loud track at its own loudness reaches past 16 bits. Below [KNEE] a sample is as it is.
 * Above, it bends smoothly towards full scale and never reaches it. Per sample: no delay, nothing held.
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
