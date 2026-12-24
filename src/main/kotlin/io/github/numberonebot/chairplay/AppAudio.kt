package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.bridge.HeadScene
import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.VolumeStore
import io.github.numberonebot.chairplay.log.LogLevel
import io.github.numberonebot.chairplay.media.AudioDevices
import io.github.numberonebot.chairplay.media.AudioRenderer
import io.github.numberonebot.chairplay.media.BufferedAudioMonitor
import io.github.numberonebot.chairplay.media.DuckSetting
import io.github.numberonebot.chairplay.media.ScreenDecoders
import io.github.numberonebot.chairplay.media.SpeedVolume
import io.github.numberonebot.chairplay.media.StartFade
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.media.Volume
import io.github.numberonebot.chairplay.media.head.HeadRenderer
import io.github.numberonebot.chairplay.phone.ScreenKind
import io.github.numberonebot.chairplay.ui.UiDemo
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicReference
import javax.sound.sampled.Mixer

/**
 * The app's sound and decoders, ready for a phone's sink to play and show.
 *
 * It holds the output and microphone, the app's volume, the music's start fade and prompt ducking, and the screens
 * decoded into [window], [altscreen] and the [game] screens. Volume and Binaural 3D show pills on the [game] screens.
 * In headphones the music follows a game's [head], and the volume its car's [speed]. [changed] tells the controls window's page the volume changed.
 */
internal class AppAudio(
    dir: Path, config: DesktopConfig, window: VideoWindow, altscreen: VideoWindow, private val game: GameScreens, head: () -> HeadScene?,
    private val speed: () -> Double?, private val changed: () -> Unit,
) {
    /** The app's own volume (Ctrl+Up, Ctrl+Down, Ctrl+M), kept from the last run. */
    val volume: Volume

    // The music's start (silence, then a fade in; also the fade-out length) and prompt ducking.
    // The Audio page saves both together.
    private val musicStart = AtomicReference(StartFade(config.musicStartSilenceMillis, config.musicStartFadeMillis))
    private val duck = AtomicReference(config.duckSetting)
    private val altVolume = AtomicReference(config.altVolume)
    private val headOnNow = AtomicReference(config.head)
    @Volatile private var loudness = config.loudness
    // What every stream plays at: the volume, raised with the car's speed.
    private val speedVolume: SpeedVolume
    // The speed demo's, in km/h; not saved.
    @Volatile private var demoSpeed = 0

    /** Binaural 3D (audio.head) as last saved. */
    val headOn: Boolean get() = headOnNow.get()
    /** The main screen and the AltScreen, decoded into [window] and [altscreen]; the sink closes them. */
    val screens: ScreenDecoders
    /** Decodes and plays the phone's sound; the sink closes it. */
    val renderer: AudioRenderer
    /** The microphone (audio.input), or null for the Windows default recording device. */
    val microphone: Mixer.Info?
    /** How low a navigation prompt puts the music, read at each prompt. */
    val duckSetting: () -> DuckSetting = duck::get
    /** The buffered music's state, which the sink reports and the Audio page shows. */
    val bufferedStatus = BufferedAudioMonitor()
    fun bufferedAudio(): Map<String, Any>? = bufferedStatus.state()
    fun updateBufferedAudio() { if (bufferedStatus.poll()) changed() }

    /** Fades the sound out as long as the music fades in, for a reconnect or a close. */
    fun fadeOut() = renderer.fadeOut()

    /** A connection starts with [now]'s display ([GameScreens.connected]). */
    fun connected(now: DesktopConfig) = game.connected(now)

    init {
        // A missing device falls back to the Windows default, with a warning that lists the devices.
        val output = AudioDevices.output(config.audioOutput) { appLog.log(LogLevel.WARNING, it) }
        val input = AudioDevices.input(config.audioInput) { appLog.log(LogLevel.WARNING, it) }
        microphone = input
        warn("audio output: ${output?.name ?: "Windows default"}; microphone: ${input?.name ?: "Windows default"}")
        val volumeStore = VolumeStore(dir)
        volume = runCatching { volumeStore.load() }.getOrDefault(Volume.MAX to false).let { (level, muted) -> Volume(level, muted) }
        log("volume ${volume.level}%${if (volume.muted) ", muted" else ""}")
        volume.onChange = {
            log("volume ${volume.level}%${if (volume.muted) ", muted" else ""}")
            runCatching { volumeStore.save(volume.level, volume.muted) }.onFailure { log("volume not saved: $it") }
            game.volume(volume.level, volume.muted)
            changed()
        }
        speedVolume = SpeedVolume(volume::gain, ::carSpeed).apply { level = config.speedVolume }
        renderer = AudioRenderer(::log, output, speedVolume::gain, musicStart::get, changed, altVolume::get)
        // The game's head pose for the music's head stage; none while Binaural 3D is off.
        renderer.head = { head()?.takeIf { headOnNow.get() } }
        renderer.loudness = { loudness }
        if (config.head) HeadRenderer.warm()
        renderer.configureSpatial {
            io.github.numberonebot.chairplay.media.apac.SpatialRuntime.requirePlan(dir, config.audioOutput)
        }
        screens = ScreenDecoders(mapOf(ScreenKind.MAIN to window, ScreenKind.CLUSTER to altscreen), game.frameOutput, ::log) {
            config.now().hardwareVideo
        }
    }

    /** The game's car's speed in m/s, else the speed demo's, which a game ends for good. */
    private fun carSpeed(): Double = speed()?.also { demoSpeed = 0 } ?: (demoSpeed / 3.6)

    /** The Application page's demos: [altscreen]'s, and the speed the volume follows. */
    fun demos(altscreen: UiDemo): UiDemo = object : UiDemo by altscreen {
        override val speed get() = if (this@AppAudio.speed() == null) demoSpeed else null

        override fun drive(kmh: Int): Boolean {
            if (speed == null) return false
            demoSpeed = kmh.coerceAtLeast(0)
            return true
        }
    }

    /** After an Audio page save ([saved]), the music's start and prompt ducking take the file's new values. */
    fun saved(saved: Map<String, String>, config: DesktopConfig) {
        if ("audio.start.silence.ms" in saved || "audio.start.fade.ms" in saved) {
            runCatching { config.now() }.onSuccess { now ->
                musicStart.set(StartFade(now.musicStartSilenceMillis, now.musicStartFadeMillis))
                log("music starts silent for ${now.musicStartSilenceMillis} ms, rising over ${now.musicStartFadeMillis} ms")
            }
        }
        if ("audio.duck.db" in saved || "audio.duck.iphone" in saved) {
            runCatching { config.now() }.onSuccess { now ->
                duck.set(now.duckSetting)
                log("prompts duck the music to ${now.duckSetting.level}" + if (now.duckSetting.iPhoneFirst) ", or the iPhone's level" else "")
            }
        }
        if ("audio.alt.volume" in saved) {
            runCatching { config.now() }.onSuccess { now ->
                altVolume.set(now.altVolume)
                log("short sounds play at ${now.altVolume} of the volume")
            }
        }
        if ("audio.head" in saved) runCatching { config.now() }.onSuccess {
            // Show the pill on the game screens whether the key or Bridge's page flipped the switch.
            if (headOnNow.getAndSet(it.head) != it.head) game.head(it.head)
            if (it.head) HeadRenderer.warm()
            log("Binaural 3D ${if (it.head) "on" else "off"}")
        }
        if ("audio.loudness" in saved || "audio.loudness.treble" in saved) runCatching { config.now() }.onSuccess {
            loudness = it.loudness
            log("loudness ${if (!it.loudness.on) "off" else if (it.loudness.treble) "on" else "on, bass only"}")
        }
        if ("audio.speed.volume" in saved) runCatching { config.now() }.onSuccess {
            speedVolume.level = it.speedVolume
            log("volume with speed: ${it.speedVolume}")
        }
    }
}
