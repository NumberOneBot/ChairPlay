package io.github.numberonebot.chairplay.media.apac

import java.io.IOException
import kotlin.math.floor
import kotlin.math.pow

internal data class SpatialSetup(val index: Int, val soundCheckTargets: Map<Int, Float>, val audioFormat: Long)

/** Validate the complete APAP offer before the core retires a working buffered owner. */
internal fun spatialSetup(stream: Map<String, Any?>): SpatialSetup {
    fun invalid(): Nothing = throw IOException("Unsupported spatial audio SETUP")
    val rawIndex = apapInteger(stream["audioFormatIndex"])
    if (rawIndex != 23L && rawIndex != 65L) invalid()
    val index = rawIndex.toInt()
    if (index !in listOf(23, 65) || stream["packetFormatAPAP"] != true ||
        (stream["shk"] as? ByteArray)?.size != 32 || apapInteger(stream["spf"]) != 1024L ||
        // audioMode (default, spokenAudio: SoundCloud's at times, owner 2026-12-13) is a hint; the stream is the same.
        stream["audioType"] != "media" || stream["isMedia"]?.let { it != true } == true ||
        apapInteger(stream["audioFormat"]) != if (index == 23) AAC_LC_48K_STEREO else 0L) invalid()
    if (stream["ct"]?.let { apapInteger(it) != if (index == 23) 4L else 0L } == true) invalid()
    val targets = (stream["soundCheckMediaKind"] as? Map<*, *>)?.entries?.associate { (key, value) ->
        val kind = key.toString().toIntOrNull() ?: invalid()
        val target = (value as? Number)?.toFloat()?.takeIf { it.isFinite() && it in -100f..0f } ?: invalid()
        kind to target
    }.orEmpty()
    return SpatialSetup(index, targets, apapInteger(stream["audioFormat"]))
}

/** Pioneer MainLoudnessParameters contract; no inferred RMS normalization. */
internal fun spatialSoundCheck(target: Float?, values: List<Float>?): Double {
    if (target == null || values == null) return 1.0
    require(values.size == 3 && values.all { it.isFinite() } && target.isFinite())
    var desired = (target - values[0]).toDouble()
    if (desired > 0) desired = minOf(desired, maxOf(0.0, -1.0 - values[2]))
    return 10.0.pow(minOf(floor(desired + 0.5), 20.0) / 20.0)
}

internal fun spatialGain(samples: ShortArray, channels: Int, from: Float, to: Float) {
    val frames = samples.size / channels
    for (frame in 0 until frames) {
        val gain = from + (to - from) * frame / frames
        repeat(channels) { channel ->
            val at = frame * channels + channel
            samples[at] = (samples[at] * gain).toInt().coerceIn(-32768, 32767).toShort()
        }
    }
}

/** The frames a device's sound takes to rise from silence: 10 ms at 48 kHz, as DiPlay's applyFadeIn. */
internal const val SPATIAL_FADE_FRAMES = 480

/**
 * The rise from silence through one block, [done] frames into it: a block after a seek can be shorter than the rise,
 * which then carries on into the next. Returns the frames risen so far.
 */
internal fun spatialFadeIn(samples: ShortArray, channels: Int, done: Int): Int {
    val frames = minOf(samples.size / channels, SPATIAL_FADE_FRAMES - done)
    for (frame in 0 until frames) {
        repeat(channels) { channel ->
            val at = frame * channels + channel
            samples[at] = (samples[at] * (done + frame + 1) / SPATIAL_FADE_FRAMES).toShort()
        }
    }
    return done + maxOf(frames, 0)
}
