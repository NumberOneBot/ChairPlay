package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.bridge.BridgeScreen
import io.github.numberonebot.chairplay.bridge.FrameOutput
import io.github.numberonebot.chairplay.bridge.FrameSink
import io.github.numberonebot.chairplay.bridge.GameBrightness
import io.github.numberonebot.chairplay.bridge.GameOsd
import io.github.numberonebot.chairplay.bridge.PillPainter
import io.github.numberonebot.chairplay.bridge.Splash
import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.phone.ScreenKind
import io.github.numberonebot.chairplay.platform.Platforms
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * The game screens: CarPlay's picture shared with games (bridge.picture) through [frameOutput].
 *
 * They also carry the splash, whose screen a game shows ([screen]), the [brightness], and an on-screen pill.
 * The pill shows volume, brightness or Binaural 3D for 2 s after a change, styled by bridge.osd (pill or notch).
 * The native side ([frames]) keeps the look and redraws the last picture; [later] schedules a pill's hide.
 */
internal class GameScreens(
    private val config: DesktopConfig,
    private val frames: FrameSink = Platforms.current.bridge.frames,
    later: (Long, () -> Unit) -> Unit = osdLater(),
) {
    // The next connection's display, which the shared picture follows: size, safe area, pixel shape, pill and minimum.
    private val display = AtomicReference(config.display)
    private val size get() = display.get().let { WindowSize(it.width, it.height) }

    /** The picture shared with games, which the screens' decoders feed; the sink closes it. */
    val frameOutput = FrameOutput(
        frames, screen = { size }, safe = { display.get().safeRect }, log = ::log,
        splash = { w, h, name -> Splash.picture(w, h, name, display.get().pixelAspect) },
    )
    private val osd: GameOsd = GameOsd(
        { size },
        { brightness, pill -> frames.look(brightness, pill)?.let { log("game screens' look: $it") } },
        { display.get().osd },
        later,
        { brightness.percent },
        // Naming PillPainter here, as GameOsd's default does, loads its sprites at start.
        PillPainter.let { p -> { icon, fraction, w, h, style -> p.paint(icon, fraction, w, h, style, display.get().pixelAspect) } },
    )

    /** The game screens' brightness: set by telemetry, stepped by the bindings (AppControls); drawn once it has a value. */
    val brightness: GameBrightness = GameBrightness(
        frames::brightness, { step -> if (step) osd.brightness(display.get().brightnessMin) else osd.redraw() }, { display.get().brightnessMin },
    )

    /** Whether a game shows CarPlay or its car's own screen, as a car decides. */
    val screen = BridgeScreen(frameOutput::screen)

    // Whether this copy may share: another one's picture goes through the same status file (share).
    @Volatile private var alone = false

    /** Shares the picture from now on, as bridge.picture says; called once no other copy of ChairPlay runs. */
    fun share() {
        alone = true
        frameOutput.enabled = display.get().share
    }

    /** The phone's signal bars for a game's car to show; null while not known. */
    fun signal(bars: Int?) = frames.signal(bars)

    /** Shows the volume pill. */
    fun volume(level: Int, muted: Boolean) = osd.volume(level, muted)

    /** Shows the Binaural 3D pill. */
    fun head(on: Boolean) = osd.head(on)

    /**
     * ChairPlay reconnects on its own: a game's screen showing CarPlay shows the splash at the next connection's display.
     *
     * The shared picture says it waits for the iPhone at once. The old session takes seconds to end,
     * and a game would show its stale picture meanwhile.
     */
    fun reconnecting() {
        runCatching { config.now() }.onSuccess { display.set(it.display) }
        frameOutput.reconnecting()
        frameOutput.active(ScreenKind.MAIN, false)
    }

    /** A connection starts with [now]'s display, which may be a game's; the shared picture and its pill follow it. */
    fun connected(now: DesktopConfig) = display.set(now.display)

    /** On close, the shared picture says "Shutting down…" until the process ends, or closes at once. */
    fun closing() = frameOutput.closing()

    /** A saved display or bridge setting ([saved]) applies the file's display and sharing. */
    fun saved(saved: Map<String, String>) {
        if (saved.keys.none { it.startsWith("display.") || it.startsWith("bridge.") }) return
        runCatching { config.now() }.onSuccess { now ->
            display.set(now.display)
            if (alone) frameOutput.enabled = now.display.share
        }
    }
}

private fun osdLater(): (Long, () -> Unit) -> Unit {
    val hides = Executors.newSingleThreadScheduledExecutor { Thread(it, "game-osd").apply { isDaemon = true } }
    return { millis, hide -> hides.schedule(hide, millis, TimeUnit.MILLISECONDS) }
}
