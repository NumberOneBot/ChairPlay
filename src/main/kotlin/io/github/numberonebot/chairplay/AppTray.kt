package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.input.ClientLease
import io.github.numberonebot.chairplay.media.TrayWindows
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.platform.Platforms
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * ChairPlay's system tray icon while window.tray is on.
 *
 * A click shows or hides the windows waiting there ([TrayWindows]); its menu holds [menu]'s items and Exit.
 * The system draws both (Platform.trayIcon), so the menu looks native, unlike AWT's tray.
 * While another app keeps the tray for ChairPlay ([hosts], TrayWindows.HOSTS), windows still go there without our icon.
 */
internal class AppTray(
    private val main: VideoWindow,
    others: List<VideoWindow>,
    private val hosts: ClientLease = TrayWindows.HOSTS,
    private val trayIcon: (String, () -> Unit, () -> List<List<MenuItem>>) -> AutoCloseable = Platforms.current::trayIcon,
) {
    // Restore through the trigger's own way of showing a window, so it counts as shown again (VideoWindow.visible).
    private val windows = TrayWindows(main, others, { it.visible }) { window, on -> if (on) window.commands.toTray() else window.setShown(true) }

    @Volatile
    private var icon: AutoCloseable? = null

    // window.tray as last set.
    private var wanted = false

    /** window.tray.on.close: the main window's close button takes the windows to the tray. */
    @Volatile
    var closes = false

    /** The menu's items before Exit (WindowMenus), read each time the menu opens. */
    @Volatile
    var menu: List<MenuItem> = emptyList()

    /** Runs as a window is minimized or comes back from minimized, so the settings page shows it hidden or shown. */
    @Volatile
    var minimizedChanged: () -> Unit = {}

    init {
        (listOf(main) + others).forEach { window ->
            window.commands.onMinimized = { minimized ->
                if (minimized) windows.minimized(window) else windows.restored(window)
                minimizedChanged()
            }
        }
        // When a host's lease runs out, our icon comes back within a second.
        Executors.newSingleThreadScheduledExecutor { Thread(it, "tray host").apply { isDaemon = true } }
            .scheduleWithFixedDelay(::sync, 1, 1, TimeUnit.SECONDS)
    }

    /**
     * The user closes the main window: true once all windows went to the tray instead, where Exit ends the app.
     * False while no icon is there to bring them back, so the close ends the app.
     */
    fun takesClose(): Boolean = closes && windows.hideAll()

    /** Brings back what waits in the tray, as a menu item does before it shows its window. */
    fun restore() = windows.restore()

    /** Adds or removes the icon; waits for it, so a window minimized after this goes to the tray. */
    @Synchronized
    fun enabled(on: Boolean) {
        wanted = on
        sync()
    }

    /**
     * Shows our icon while window.tray is on and no other app keeps the tray.
     * Windows go to the tray while it is on; either icon, ours or the host's, brings them back.
     */
    @Synchronized
    internal fun sync() {
        val hosted = hosts.active()
        val shown = wanted && !hosted
        if (shown != (icon != null)) {
            runCatching { if (shown) add() else remove() }.onFailure { log("system tray icon not ${if (shown) "added" else "removed"}: $it") }
        }
        val toTray = wanted && (hosted || icon != null)
        if (windows.enabled != toTray) windows.enabled = toTray
    }

    private fun add() {
        icon = trayIcon("ChairPlay", windows::clicked) {
            // Each item first restores what waits in the tray; Exit ends the app.
            listOf(menu.map { item -> item.copy(picked = { windows.restore(); item.picked() }) }, listOf(MenuItem("Exit") { main.close() }))
        }
    }

    private fun remove() {
        icon?.close()
        icon = null
    }
}
