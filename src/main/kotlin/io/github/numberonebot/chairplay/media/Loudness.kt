package io.github.numberonebot.chairplay.media

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tan

/** audio.loudness, and audio.loudness.treble: whether it lifts the treble too. */
data class LoudnessSetting(val on: Boolean, val treble: Boolean) {
    companion object {
        val OFF = LoudnessSetting(on = false, treble = false)
    }
}

/**
 * One music stream's volume with loudness: the bass and treble rise as the volume goes down, as in an Audi.
 *
 * The ear loses both first in quiet music. Two bells give them back, round 60 Hz and 8 kHz with a Q of 0.7.
 * The bass is 12 dB high and the treble 10 dB up to 5 % of the volume, the lowest step above silence.
 * Both shrink evenly to nothing at 80 %.
 * One per stream, on its writer's thread.
 */
internal class Loudness(sampleRate: Int, private val channels: Int, private val setting: () -> LoudnessSetting) {
    private val low = Bell(BASS_HZ, sampleRate, channels)
    private val high = Bell(TREBLE_HZ, sampleRate, channels)
    // How much of each lift the last block ended with, 0 or 1.
    private var bassShare = setting().let { if (it.on) 1f else 0f }
    private var trebleShare = setting().let { if (it.on && it.treble) 1f else 0f }

    /**
     * Applies the [volume] and the [other] gains (duck, fades), each from the block's first frame to the next block's.
     *
     * Only the volume sets the lift: a duck or a fade keeps the music's tone.
     * Returns false while loudness is off, with the sound untouched for the caller's own gain.
     */
    fun apply(pcm: ByteArray, length: Int, volume: Pair<Float, Float>, other: Pair<Float, Float>): Boolean =
        ramp(length / (2 * channels), volume, other, { at ->
            ((pcm[2 * at + 1].toInt() shl 8) or (pcm[2 * at].toInt() and 0xFF)).toFloat()
        }) { at, sample ->
            pcm[2 * at] = sample.toByte()
            pcm[2 * at + 1] = (sample shr 8).toByte()
        }

    /** The same for samples already in 16-bit numbers. */
    fun apply(samples: ShortArray, volume: Pair<Float, Float>, other: Pair<Float, Float>): Boolean =
        ramp(samples.size / channels, volume, other, { samples[it].toFloat() }) { at, sample -> samples[at] = sample.toShort() }

    private inline fun ramp(
        frames: Int, volume: Pair<Float, Float>, other: Pair<Float, Float>, read: (Int) -> Float, write: (Int, Int) -> Unit,
    ): Boolean {
        val now = setting()
        val bass = bassShare to if (now.on) 1f else 0f
        val treble = trebleShare to if (now.on && now.treble) 1f else 0f
        if (bass.first == 0f && bass.second == 0f && treble.first == 0f) return false
        bassShare = bass.second
        trebleShare = treble.second
        // A turned volume or a switch moves the bells on every frame, so neither ever clicks.
        val moving = volume.first != volume.second || bass.first != bass.second || treble.first != treble.second
        for (frame in 0 until frames) {
            val at = frame.toFloat() / frames
            val level = between(volume, at)
            if (frame == 0 || moving) {
                // The volume's gain is its percent squared (Volume.gain).
                val lift = ((NONE_FROM - sqrt(level)) / (NONE_FROM - FULL_TO)).coerceIn(0f, 1f)
                low.lift(BASS_DECIBELS * lift * between(bass, at))
                high.lift(TREBLE_DECIBELS * lift * between(treble, at))
            }
            val gain = level * between(other, at)
            for (channel in 0 until channels) {
                val index = frame * channels + channel
                val lifted = high.next(channel, low.next(channel, read(index)))
                write(index, (lifted * gain).toInt().coerceIn(-32768, 32767))
            }
        }
        return true
    }

    private fun between(ends: Pair<Float, Float>, at: Float) = ends.first + (ends.second - ends.first) * at

    /**
     * A bell (peaking) filter round [hz], with each channel's own state.
     *
     * It is a state variable filter: unlike a plain biquad, its height can move on every sample without a click.
     */
    private class Bell(hz: Double, sampleRate: Int, channels: Int) {
        private val g = tan(PI * hz / sampleRate).toFloat()
        private val band = FloatArray(channels)
        private val low = FloatArray(channels)
        private var a1 = 0f
        private var a2 = 0f
        private var a3 = 0f
        private var mix = 0f

        /** Makes the bell [decibels] high; at 0 the sound passes as it is. */
        fun lift(decibels: Float) {
            val a = 10f.pow(decibels / 40)
            val k = 1 / (Q * a)
            a1 = 1 / (1 + g * (g + k))
            a2 = g * a1
            a3 = g * a2
            mix = k * (a * a - 1)
        }

        fun next(channel: Int, x: Float): Float {
            val v3 = x - low[channel]
            val v1 = a1 * band[channel] + a2 * v3
            val v2 = low[channel] + a2 * band[channel] + a3 * v3
            band[channel] = 2 * v1 - band[channel]
            low[channel] = 2 * v2 - low[channel]
            return x + mix * v1
        }
    }

    private companion object {
        const val BASS_HZ = 60.0
        const val TREBLE_HZ = 8000.0
        const val Q = 0.7f
        const val BASS_DECIBELS = 12f
        const val TREBLE_DECIBELS = 10f
        // The parts of the volume the lift is whole up to, and ends at.
        const val FULL_TO = 0.05f
        const val NONE_FROM = 0.8f
    }
}
