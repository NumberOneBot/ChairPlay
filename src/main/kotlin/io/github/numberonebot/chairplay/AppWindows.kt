package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.ALTSCREEN_MIN_WIDTH
import io.github.numberonebot.chairplay.phone.AltscreenCards
import io.github.numberonebot.chairplay.phone.AltscreenContent
import io.github.numberonebot.chairplay.config.ControlsWindowStore
import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.MAIN_WINDOW_MIN_SIZE
import io.github.numberonebot.chairplay.config.WindowPlacementStore
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.config.altscreenTitle
import io.github.numberonebot.chairplay.config.fittedTo
import io.github.numberonebot.chairplay.config.titleBarLook
import io.github.numberonebot.chairplay.media.VideoWindow
import java.nio.file.Path

/*
 * The controls page's size, from its CSS (controls-screen.css, controls-knob.css). Wide: 3 keys of 61 px, 2 gaps of 6,
 * and 6 at each side, 207. High: the knob's row of 202, a gap of 1, n rows of keys with n - 1 gaps of 6, and 6 at the
 * bottom, 203 + n (row + 6): 464 for 5 rows of 46.2 px. A row of keys and its gap taller for the screen keys (owner,
 * 2026-12-19).
 */
private val CONTROLS_SIZE = WindowSize(207, 464)

/**
 * The app's three windows, each opening where it was left (window.properties) and saving its place as it closes:
 * CarPlay's, titled [mainTitle]; the car's controls; and the AltScreen.
 */
internal class AppWindows(dir: Path, config: DesktopConfig, mainTitle: String) {
    val main: VideoWindow

    /** Whether the controls window was shown as the app last closed. */
    val controlsShown = ControlsWindowStore(dir)
    val controls: VideoWindow
    val altscreen: VideoWindow

    /**
     * The system tray's icon (window.tray). The controls window is not owned by CarPlay's: owned, it would follow it to
     * another virtual desktop (a user's report on 1.1.4).
     */
    val tray: AppTray

    /** The settings as the start read them and the saves changed them, for the main window's title bar (ui.*). */
    private var look = config.values

    init {
        val placements = WindowPlacementStore(dir)
        main = VideoWindow(
            config.window.width, config.window.height, placements.load(config.window), mainTitle,
            aspect = WindowSize(config.displayWidth, config.displayHeight).takeIf { config.keepAspect },
            minSize = MAIN_WINDOW_MIN_SIZE,
            stream = WindowSize(config.displayWidth, config.displayHeight),
        ).also { it.commands.setAlwaysOnTop(config.windowBehavior.mainOnTop) }
        main.onPlacement = { placement ->
            runCatching { placements.save(placement, config.window) }.onFailure { log("window place not saved: $it") }
        }
        // The car's controls as buttons in a window of their own, at a fixed size: the web UI's controls page. Its close
        // button and the settings screen's trigger hide and show it, and it opens as it was left; until then
        // window.controls decides.
        controls = run {
            val placements = WindowPlacementStore(dir, prefix = "controls.")
            VideoWindow(
                CONTROLS_SIZE.width, CONTROLS_SIZE.height, placements.load(CONTROLS_SIZE), "Controls",
                resizable = false, hideOnClose = true,
                shown = runCatching { controlsShown.load(default = config.controlsWindow) }.getOrDefault(config.controlsWindow),
                pageSized = true,
            ).also {
                it.commands.setAlwaysOnTop(config.windowBehavior.controlsOnTop)
                it.onPlacement = { placement ->
                    runCatching { placements.save(placement, CONTROLS_SIZE) }.onFailure { error -> log("controls window place not saved: $error") }
                }
            }
        }
        // The altscreen (altscreen.enabled) gets a window of its own beside the main one; it takes no clicks, so a press
        // anywhere on it moves it. Its close button hides it, and the settings screen's trigger shows it again; it opens
        // at every start it is on for, and waits hidden while it is off, until a connection turns it on.
        val altPlacements = WindowPlacementStore(dir, prefix = "altscreen.")
        altscreen = config.altscreenSize.let { size ->
            val alt = config.altscreen
            VideoWindow(
                size.width, size.height, altPlacements.load(size),
                altscreenTitle(size, alt?.content ?: AltscreenContent.MAP_CARD, alt?.cards ?: AltscreenCards.TOP),
                aspect = size.takeIf { config.keepAspect }, hideOnClose = true, shown = alt != null,
                minSize = WindowSize(ALTSCREEN_MIN_WIDTH, 1).fittedTo(size), minScales = false,
                stream = size, dragAnywhere = true,
            ).also {
                it.commands.setAlwaysOnTop(config.windowBehavior.altscreenOnTop)
                it.onPlacement = { placement ->
                    val now = it.stream ?: size
                    runCatching { altPlacements.save(placement, now) }.onFailure { error -> log("altscreen place not saved: $error") }
                }
            }
        }
        tray = AppTray(main, listOf(altscreen, controls)).also { it.enabled(config.windowBehavior.tray) }
        main.commands.titleBar(titleBarLook(look))
    }

    fun saved(changes: Map<String, String>) {
        if (changes.keys.any { it.startsWith("ui.") }) {
            look = look + changes
            main.commands.titleBar(titleBarLook(look))
        }
        changes["window.tray"]?.let { tray.enabled(it == "true") }
        changes["window.always.on.top"]?.let { main.commands.setAlwaysOnTop(it == "true") }
        changes["altscreen.always.on.top"]?.let { altscreen.commands.setAlwaysOnTop(it == "true") }
        changes["controls.always.on.top"]?.let { controls.commands.setAlwaysOnTop(it == "true") }
    }
}
