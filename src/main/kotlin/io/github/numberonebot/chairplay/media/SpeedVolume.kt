package io.github.numberonebot.chairplay.media

import kotlin.math.exp
import kotlin.math.min

/**
 * The app's volume raised with a car's speed, as a car radio covers the road's noise (Audi's GALA).
 *
 * The lift grows evenly in decibels from standing to 180 km/h, by 2 dB there for each level.
 * It moves smoothly, so gear changes and corners stay unheard.
 * It never passes full volume, and with no game sending a speed it glides back to none.
 * Every stream's writer reads it, so all of them follow one lift.
 */
internal class SpeedVolume(
    private val volume: () -> Float,
    /** The car's speed in m/s; null with none. */
    private val speed: () -> Double?,
    private val clock: () -> Long = System::nanoTime,
) {
    /** audio.speed.volume: from 0, off, to 7, the strongest. */
    @Volatile var level = 0
    // The lift now, in decibels, and when it was last moved.
    private var lift = 0.0
    private var movedAt = clock()

    @Synchronized fun gain(): Float {
        val now = clock()
        val seconds = (now - movedAt) / 1e9
        movedAt = now
        val kmh = (speed() ?: 0.0) * 3.6
        val aim = level * LEVEL_DECIBELS * min(kmh / FULL_KMH, 1.0)
        lift = aim + (lift - aim) * exp(-seconds / if (aim > lift) RISE_SECONDS else FALL_SECONDS)
        // Too small to hear: the volume as set.
        if (lift < 0.01) return volume()
        return min(1f, volume() * decibelGain(lift))
    }

    companion object {
        val LEVELS = 0..7
        private const val LEVEL_DECIBELS = 2.0
        private const val FULL_KMH = 180.0
        // Louder sooner than quieter: noise comes with the throttle, and a short brake should not pump the music.
        private const val RISE_SECONDS = 2.0
        private const val FALL_SECONDS = 4.0
    }
}
