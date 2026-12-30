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
import io.github.numberonebot.chairplay.ui.ChairPlayUi
import java.nio.file.Path

/*
 * The controls page's size, from its CSS (controls-screen.css, controls-knob.css).
 * Width: 3 keys of 61 px, 2 gaps of 6, and 6 at each side: 207.
 * Height: the knob's row of 202, a gap of 1, n rows of keys with n - 1 gaps of 6, and 6 at the bottom.
 * That is 203 + n (row + 6): 464 for 5 rows of 46.2 px.
 */
private val CONTROLS_SIZE = WindowSize(207, 464)

/**
 * The app's three windows: CarPlay's, titled [mainTitle]; the car's controls; and the AltScreen.
 * Each opens where it was left and saves its place on close (window.properties).
 */
internal class AppWindows(dir: Path, config: DesktopConfig, mainTitle: String) {
    val main: VideoWindow

    /** Whether the controls window was shown as the app last closed. */
    val controlsShown = ControlsWindowStore(dir)
    val controls: VideoWindow
    val altscreen: VideoWindow

    /**
     * The system tray's icon (window.tray).
     * CarPlay's window does not own the controls window, or it would follow it to another virtual desktop.
     */
    val tray: AppTray

    /** The current settings (start plus saves), for the main window's title bar (ui.*). */
    private var look = config.values

    /** The windows' switches (window.*) as last saved. */
    @Volatile
    var behavior = config.windowBehavior
        private set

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
        // The car's controls: the web UI's controls page in a fixed-size window of its own.
        // Its close button and the settings screen's trigger hide and show it. It opens as it was left;
        // before it was ever left, window.controls decides.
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
        // The AltScreen (altscreen.enabled) gets its own window. It takes no clicks, so a press anywhere drags it.
        // Its close button hides it and the settings screen's trigger shows it again.
        // It opens at every start while on; while off it waits hidden until a connection turns it on.
        val altPlacements = WindowPlacementStore(dir, prefix = "altscreen.")
        altscreen = config.altscreenSize.let { size ->
            val alt = config.altscreen
            VideoWindow(
                size.width, size.height, altPlacements.load(size),
                altscreenTitle(size, alt?.content ?: AltscreenContent.MAP_CARD, alt?.cards ?: AltscreenCards.TOP),
                aspect = size, hideOnClose = true, shown = alt != null,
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
        tray = AppTray(main, listOf(altscreen, controls)).also {
            it.enabled(config.windowBehavior.tray)
            it.closes = config.windowBehavior.trayOnClose
        }
        main.staysOnClose = tray::takesClose
        main.commands.titleBar(titleBarLook(look))
    }

    /**
     * Puts the settings [ui]'s pages in the windows and tells it when one resizes, shows, or hides.
     *
     * Only the window loop calls these handlers, so their order before it starts does not matter.
     */
    fun showUi(ui: ChairPlayUi, altView: AltscreenView) {
        // The CarPlay page offers Actual size while the window's size differs from the picture's.
        main.onResize = { ui.windowsChanged() }
        altscreen.onResize = { ui.windowsChanged() }
        altscreen.onVisibility = {
            ui.windowsChanged()
            altView.visibilityChanged()
        }
        // taskkill without /F may ask any window to close; closing the AltScreen or controls window that way ends the app.
        // Their own close buttons only hide them.
        altscreen.onOutsideClose = { main.close() }
        controls.onOutsideClose = { main.close() }
        controls.onVisibility = { shown ->
            runCatching { controlsShown.save(shown) }.onFailure { log("controls window state not saved: $it") }
            ui.windowsChanged()
        }
        main.child = ui.view
        controls.child = ui.controlsView
    }

    /** Applies the saved [changes]; [now] is the file with them, null when it cannot be read. */
    fun saved(changes: Map<String, String>, now: DesktopConfig?) {
        now?.let { behavior = it.windowBehavior }
        if (changes.keys.any { it.startsWith("ui.") }) {
            look = look + changes
            main.commands.titleBar(titleBarLook(look))
        }
        changes["window.tray"]?.let { tray.enabled(it == "true") }
        changes["window.tray.on.close"]?.let { tray.closes = it == "true" }
        changes["window.keep.aspect"]?.let { main.setKeepsShape(it == "true") }
        changes["window.always.on.top"]?.let { main.commands.setAlwaysOnTop(it == "true") }
        changes["altscreen.always.on.top"]?.let { altscreen.commands.setAlwaysOnTop(it == "true") }
        changes["controls.always.on.top"]?.let { controls.commands.setAlwaysOnTop(it == "true") }
    }
}
