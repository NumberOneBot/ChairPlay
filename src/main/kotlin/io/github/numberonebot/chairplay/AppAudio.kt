package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.bridge.BridgeScreen
import io.github.numberonebot.chairplay.bridge.FrameOutput
import io.github.numberonebot.chairplay.bridge.GameBrightness
import io.github.numberonebot.chairplay.bridge.GameOsd
import io.github.numberonebot.chairplay.bridge.PillPainter
import io.github.numberonebot.chairplay.bridge.Splash
import io.github.numberonebot.chairplay.bridge.HeadScene
import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.VolumeStore
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.log.LogLevel
import io.github.numberonebot.chairplay.media.AudioDevices
import io.github.numberonebot.chairplay.media.AudioRenderer
import io.github.numberonebot.chairplay.media.BufferedAudioMonitor
import io.github.numberonebot.chairplay.media.DuckSetting
import io.github.numberonebot.chairplay.media.ScreenDecoders
import io.github.numberonebot.chairplay.media.StartFade
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.media.Volume
import io.github.numberonebot.chairplay.phone.ScreenKind
import io.github.numberonebot.chairplay.platform.Platforms
import java.nio.file.Path
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.sound.sampled.Mixer

/**
 * The app's sound: the devices it plays through and listens on, its own volume, how the music starts and how low a
 * prompt puts it, and the screens decoded into [window] and [altscreen], for a phone's sink to play and show.
 * [changed] tells the controls window's page that the volume changed.
 */
internal class AppAudio(dir: Path, config: DesktopConfig, private val window: VideoWindow, altscreen: VideoWindow, private val changed: () -> Unit) {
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

    /** A game's head [scene] as the music's head stage takes it: none while Binaural 3D is off. */
    fun head(scene: HeadScene?): HeadScene? = scene?.takeIf { headOnNow.get() }
    // The picture shared with games (bridge.picture), its safe area in the display's pixels; the sink closes it.
    private val display = AtomicReference(config.display)
    private val frameOutput = FrameOutput(
        screen = { display.get().let { WindowSize(it.width, it.height) } }, safe = { display.get().safeRect }, log = ::log,
        splash = { w, h, name -> Splash.picture(w, h, name, display.get().pixelAspect) },
    )
    // The game screens' look (owner, 2026-12-12): the brightness ChairPlay holds, and the volume or brightness pill for
    // 2 s after a step as bridge.osd says (a pill or a notch); the native side keeps the look and shows it on the last picture.
    private val frames = Platforms.current.bridge.frames
    private val osdHides = Executors.newSingleThreadScheduledExecutor { Thread(it, "game-osd").apply { isDaemon = true } }
    private val osd = GameOsd(
        { display.get().let { WindowSize(it.width, it.height) } },
        { brightness, pill -> frames.look(brightness, pill)?.let { log("game screens' look: $it") } },
        { display.get().osd },
        { millis, hide -> osdHides.schedule(hide, millis, TimeUnit.MILLISECONDS) },
        // PillPainter named here, as GameOsd's default does: its sprites are read from the start.
        PillPainter.let { p -> { icon, fraction, w, h, style -> p.paint(icon, fraction, w, h, style, display.get().pixelAspect) } },
    )
    /** The game screens' brightness: set by the app's telemetry, stepped by the bindings (AppControls). */
    val gameBrightness = GameBrightness(
        { frames.brightness(it); osd.held(it) }, { osd.brightness(it, display.get().brightnessMin) }, { display.get().brightnessMin },
    )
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

    /** ChairPlay connects again of its own: the sound fades out, and a game's car screen showing CarPlay shows the splash. */
    fun reconnecting(config: DesktopConfig) {
        fadeOut()
        // The display the next connection runs with (a game's taken since): the splash at its size, its safe area too.
        runCatching { config.now() }.onSuccess { display.set(it.display) }
        frameOutput.reconnecting()
    }

    /** A connection comes up at [now]'s display, a game's taken before the first one too: the shared picture's and its pill's. */
    fun connected(now: DesktopConfig) = display.set(now.display)

    /**
     * The app closes: the sound fades out, and the shared picture says "Shutting down…" over CarPlay's till the process
     * ends, or else closes at once (state 0 for a game), not after the seconds the session takes to end.
     */
    fun closing() {
        fadeOut()
        frameOutput.closing()
    }

    /** Whose screen a game showing the shared picture shows, CarPlay's or its car's own, as a car decides it. */
    val bridgeScreen = BridgeScreen(frameOutput::screen)

    /**
     * A session dropped (a reconnect): the window goes black, and the shared picture says it waits for the iPhone at
     * once, not still while the old session takes seconds to end, so a game stops showing the old picture too.
     */
    fun clearPicture() {
        window.clearPicture()
        frameOutput.active(ScreenKind.MAIN, false)
    }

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
            osd.volume(volume.level, volume.muted)
            changed()
        }
        renderer = AudioRenderer(::log, output, volume::gain, musicStart::get, changed, altVolume::get)
        renderer.configureSpatial {
            io.github.numberonebot.chairplay.media.apac.SpatialRuntime.requirePlan(dir, config.audioOutput)
        }
        screens = ScreenDecoders(mapOf(ScreenKind.MAIN to window, ScreenKind.CLUSTER to altscreen), frameOutput, ::log) {
            config.now().hardwareVideo
        }
        frameOutput.enabled = config.display.share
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
            if (headOnNow.getAndSet(it.head) != it.head) osd.head(it.head)
            log("Binaural 3D ${if (it.head) "on" else "off"}")
        }
        if (saved.keys.any { it.startsWith("display.") || it.startsWith("bridge.") }) {
            runCatching { config.now() }.onSuccess { now ->
                display.set(now.display)
                frameOutput.enabled = now.display.share
            }
        }
    }
}
