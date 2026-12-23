package io.github.numberonebot.chairplay.config

import io.github.numberonebot.chairplay.media.DuckSetting
import io.github.numberonebot.chairplay.media.LoudnessSetting
import io.github.numberonebot.chairplay.media.MediaDucking
import io.github.numberonebot.chairplay.media.SpeedVolume
import io.github.numberonebot.chairplay.media.Volume
import io.github.numberonebot.chairplay.media.decibelGain
import java.util.Properties

/** audio.duck.db: from about a thirtieth of the volume to the full volume. */
internal val DUCK_DECIBELS = -30..0

/**
 * audio.duck.db and audio.duck.iphone: the music's level under a navigation prompt.
 * By default it takes the iPhone's level, as a car's head unit does. Otherwise it uses audio.duck.db, -30 to 0 dB
 * (Apple's own -14 by default).
 */
internal fun Properties.duckSetting() = DuckSetting(
    decibelGain(wholeSetting("audio.duck.db", MediaDucking.DEFAULT_DECIBELS, DUCK_DECIBELS).toDouble()),
    booleanSetting("audio.duck.iphone", true),
)

/**
 * audio.alt.volume: the alternate stream's sounds (notifications, prompts, taps) at this percent of the app's
 * volume, on its curve ([Volume.gain]): the level squared.
 */
internal fun Properties.altVolume(): Float =
    (wholeSetting("audio.alt.volume", Volume.MAX, 0..Volume.MAX).toFloat() / Volume.MAX).let { it * it }

/** audio.loudness: the music's bass rises as the volume goes down, and its treble too with audio.loudness.treble. */
internal fun Properties.loudness() =
    LoudnessSetting(on = booleanSetting("audio.loudness", false), treble = booleanSetting("audio.loudness.treble", true))

/** audio.speed.volume: how much louder CarPlay plays as a game's car speeds up, from 0 (off) to 7. */
internal fun Properties.speedVolume(): Int = wholeSetting("audio.speed.volume", 0, SpeedVolume.LEVELS)
