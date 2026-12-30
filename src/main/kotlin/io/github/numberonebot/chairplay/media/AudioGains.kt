package io.github.numberonebot.chairplay.media

/** No fade-out in progress. */
internal const val NO_FADE = Long.MIN_VALUE

/** The gain of a fade-out begun at [startNs] and lasting [durationNs]: 1 until it starts, 0 once over, 1 with none. */
internal fun fadeGain(startNs: Long, nowNs: Long, durationNs: Long): Float {
    if (startNs == NO_FADE) return 1f
    val elapsed = nowNs - startNs
    return when {
        elapsed <= 0 -> 1f
        elapsed >= durationNs -> 0f
        else -> 1f - elapsed.toFloat() / durationNs
    }
}

/**
 * How a music stream starts: [silenceMillis] of silence, then a straight rise to full over [fadeMillis]. The iPhone's
 * first second or two of music after a connection come in bursts, and the line runs dry in them; this hides that.
 */
data class StartFade(val silenceMillis: Long, val fadeMillis: Long) {
    /** The gain [elapsedNs] after the stream started playing. */
    fun gain(elapsedNs: Long): Float {
        val intoFade = elapsedNs - silenceMillis * 1_000_000
        if (intoFade < 0) return 0f
        if (fadeMillis <= 0) return 1f
        return (intoFade.toFloat() / (fadeMillis * 1_000_000)).coerceAtMost(1f)
    }

    companion object {
        val NONE = StartFade(0, 0)
    }
}

/**
 * The app's volume through one stream's blocks, ramped so a volume turn never clicks.
 *
 * Each block goes from where the last one left it to the volume now. A turn then ramps over a block instead of
 * stepping at its edge, which clicks on loud music. One per writer thread.
 */
internal class VolumeRamp(private val volume: () -> Float) {
    private var last = Float.NaN

    /** The gain at this block's first frame and at the next block's: call once per block. */
    fun next(): Pair<Float, Float> {
        val now = volume()
        return (if (last.isNaN()) now else last).also { last = now } to now
    }

    /**
     * Puts the volume and the stream's [other] gains (duck, fades) on a block, each from its first frame to the next
     * block's. While on, [loudness] does it, lifting the bass and treble by the volume.
     */
    fun apply(pcm: ByteArray, length: Int, channels: Int, other: Pair<Float, Float>, loudness: Loudness?) {
        val turn = next()
        if (loudness?.apply(pcm, length, turn, other) != true)
            rampSamples(pcm, length, channels, other.first * turn.first, other.second * turn.second)
    }
}

/**
 * DiPlay's fade-in where an output starts (AndroidMediaSink.applyFadeIn): the first 10 ms of [length] bytes rise
 * from silence. Music that starts mid-wave after a play, a seek or a new track then does not click.
 */
internal fun fadeInStart(pcm: ByteArray, length: Int, channels: Int, sampleRate: Int) {
    val frameBytes = channels * 2
    val fade = sampleRate / 100
    for (frame in 0 until minOf(length / frameBytes, fade)) {
        for (at in frame * frameBytes until (frame + 1) * frameBytes step 2) scaleSample(pcm, at, (frame + 1f) / fade)
    }
}

/** Multiplies the first [length] bytes of little-endian 16-bit PCM by [gain], in place. */
internal fun scaleSamples(pcm: ByteArray, length: Int, gain: Float) {
    var at = 0
    while (at + 1 < length) {
        scaleSample(pcm, at, gain)
        at += 2
    }
}

/** Multiplies the little-endian 16-bit sample at [at] by [gain], in place. */
internal fun scaleSample(pcm: ByteArray, at: Int, gain: Float) {
    val sample = ((pcm[at + 1].toInt() shl 8) or (pcm[at].toInt() and 0xFF)).toShort()
    val scaled = (sample * gain).toInt()
    pcm[at] = scaled.toByte()
    pcm[at + 1] = (scaled shr 8).toByte()
}
