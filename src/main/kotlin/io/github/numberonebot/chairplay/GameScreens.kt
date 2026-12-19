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
 * The game screens: CarPlay's picture shared with games (bridge.picture) through [frameOutput], its splash, whose screen a
 * game shows ([screen]), and their look (owner, 2026-12-12): the [brightness] ChairPlay holds, and the volume, brightness
 * or Binaural 3D pill for 2 s after a change as bridge.osd says (a pill or a notch). The native side ([frames]) keeps the
 * look and shows it on the last picture; [later] runs a pill's hide after the given milliseconds.
 */
internal class GameScreens(
    private val config: DesktopConfig,
    private val frames: FrameSink = Platforms.current.bridge.frames,
    later: (Long, () -> Unit) -> Unit = osdLater(),
) {
    // The display the shared picture follows, the next connection's: its size, safe area, pixels' shape, pill and minimum.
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
        // PillPainter named here, as GameOsd's default does: its sprites are read from the start.
        PillPainter.let { p -> { icon, fraction, w, h, style -> p.paint(icon, fraction, w, h, style, display.get().pixelAspect) } },
    )

    /** The game screens' brightness: set by the app's telemetry, stepped by the bindings (AppControls); drawn once a value. */
    val brightness: GameBrightness = GameBrightness(
        frames::brightness, { step -> if (step) osd.brightness(display.get().brightnessMin) else osd.held() }, { display.get().brightnessMin },
    )

    /** Whose screen a game showing the shared picture shows, CarPlay's or its car's own, as a car decides it. */
    val screen = BridgeScreen(frameOutput::screen)

    init {
        frameOutput.enabled = config.display.share
    }

    /** ChairPlay's volume changed: its pill. */
    fun volume(level: Int, muted: Boolean) = osd.volume(level, muted)

    /** Binaural 3D switched: its pill. */
    fun head(on: Boolean) = osd.head(on)

    /**
     * ChairPlay connects again of its own: a game's car screen showing CarPlay shows the splash, at the display the next
     * connection runs with (a game's taken since), its safe area too; and the shared picture says it waits for the
     * iPhone at once, not still while the old session takes seconds to end, so a game stops showing the old picture.
     */
    fun reconnecting() {
        runCatching { config.now() }.onSuccess { display.set(it.display) }
        frameOutput.reconnecting()
        frameOutput.active(ScreenKind.MAIN, false)
    }

    /** A connection comes up at [now]'s display, a game's taken before the first one too: the shared picture's and its pill's. */
    fun connected(now: DesktopConfig) = display.set(now.display)

    /** The app closes: the shared picture says "Shutting down…" over CarPlay's till the process ends, or else closes at once. */
    fun closing() = frameOutput.closing()

    /** A page saved [saved]: a display or bridge setting puts the file's display and sharing in force. */
    fun saved(saved: Map<String, String>) {
        if (saved.keys.none { it.startsWith("display.") || it.startsWith("bridge.") }) return
        runCatching { config.now() }.onSuccess { now ->
            display.set(now.display)
            frameOutput.enabled = now.display.share
        }
    }
}

private fun osdLater(): (Long, () -> Unit) -> Unit {
    val hides = Executors.newSingleThreadScheduledExecutor { Thread(it, "game-osd").apply { isDaemon = true } }
    return { millis, hide -> hides.schedule(hide, millis, TimeUnit.MILLISECONDS) }
}
