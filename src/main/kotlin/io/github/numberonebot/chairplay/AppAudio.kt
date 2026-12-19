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
import io.github.numberonebot.chairplay.media.StartFade
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.media.Volume
import io.github.numberonebot.chairplay.media.head.HeadRenderer
import io.github.numberonebot.chairplay.phone.ScreenKind
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicReference
import javax.sound.sampled.Mixer

/**
 * The app's sound: the devices it plays through and listens on, its own volume, how the music starts and how low a
 * prompt puts it, and the screens decoded into [window], [altscreen] and the [game] screens' shared picture, for a
 * phone's sink to play and show. The volume and Binaural 3D show their pills on the [game] screens; the music follows a
 * game's [head] in headphones. [changed] tells the controls window's page that the volume changed.
 */
internal class AppAudio(
    dir: Path, config: DesktopConfig, window: VideoWindow, altscreen: VideoWindow, private val game: GameScreens, head: () -> HeadScene?,
    private val changed: () -> Unit,
) {
    /** The app's own volume (Ctrl+Up, Ctrl+Down, Ctrl+M), kept from the last run. */
    val volume: Volume

    // How the music starts, silent and then rising (and how long the sound fades out over), and how low a prompt puts it;
    // the Audio page changes both at once.
    private val musicStart = AtomicReference(StartFade(config.musicStartSilenceMillis, config.musicStartFadeMillis))
    private val duck = AtomicReference(config.duckSetting)
    private val altVolume = AtomicReference(config.altVolume)
    private val headOnNow = AtomicReference(config.head)

    /** audio.head as last saved: Binaural 3D. */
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

    /** A connection comes up at [now]'s display: the game screens' ([GameScreens.connected]). */
    fun connected(now: DesktopConfig) = game.connected(now)

    init {
        // A device that is gone gives way to the Windows default, with a warning that lists the devices.
        val output = AudioDevices.output(config.audioOutput) { appLog.log(LogLevel.WARNING, it) }
        val input = AudioDevices.input(config.audioInput) { appLog.log(LogLevel.WARNING, it) }
        microphone = input
        log("audio output: ${output?.name ?: "Windows default"}; microphone: ${input?.name ?: "Windows default"}")
        val volumeStore = VolumeStore(dir)
        volume = runCatching { volumeStore.load() }.getOrDefault(Volume.MAX to false).let { (level, muted) -> Volume(level, muted) }
        log("volume ${volume.level}%${if (volume.muted) ", muted" else ""}")
        volume.onChange = {
            log("volume ${volume.level}%${if (volume.muted) ", muted" else ""}")
            runCatching { volumeStore.save(volume.level, volume.muted) }.onFailure { log("volume not saved: $it") }
            game.volume(volume.level, volume.muted)
            changed()
        }
        renderer = AudioRenderer(::log, output, volume::gain, musicStart::get, changed, altVolume::get)
        // A game's head as the music's head stage takes it: none while Binaural 3D is off.
        renderer.head = { head()?.takeIf { headOnNow.get() } }
        if (config.head) HeadRenderer.warm()
        renderer.configureSpatial {
            io.github.numberonebot.chairplay.media.apac.SpatialRuntime.requirePlan(dir, config.audioOutput)
        }
        screens = ScreenDecoders(mapOf(ScreenKind.MAIN to window, ScreenKind.CLUSTER to altscreen), game.frameOutput, ::log) {
            config.now().hardwareVideo
        }
    }

    /** The Audio page saved [saved]: the music's start and the prompts' ducking take what the file reads now. */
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
            // The pill shows the switch from the key or from Bridge's page, on the game screens.
            if (headOnNow.getAndSet(it.head) != it.head) game.head(it.head)
            if (it.head) HeadRenderer.warm()
            log("Binaural 3D ${if (it.head) "on" else "off"}")
        }
    }
}
