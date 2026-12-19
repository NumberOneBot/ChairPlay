package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.input.ClientLease
import io.github.numberonebot.chairplay.media.TrayWindows
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.platform.Platforms
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * ChairPlay's icon in the system tray while window.tray is on (owner, 2026-11-26): a click on it shows the windows
 * waiting there or hides them ([TrayWindows]); its menu (owner, 2026-11-29) holds [menu]'s items and Exit. The system
 * draws both (Platform.trayIcon): AWT's tray drew its menu items itself, in no system's style.
 * While another app keeps the tray for ChairPlay ([hosts], TrayWindows.HOSTS), the windows still go there, without
 * ChairPlay's own icon.
 */
internal class AppTray(
    private val main: VideoWindow,
    others: List<VideoWindow>,
    private val hosts: ClientLease = TrayWindows.HOSTS,
    private val trayIcon: (String, () -> Unit, () -> List<List<MenuItem>>) -> AutoCloseable = Platforms.current::trayIcon,
) {
    // Back by the way its trigger shows a window, so it counts as shown again (VideoWindow.visible)
    private val windows = TrayWindows(main, others, { it.visible }) { window, on -> if (on) window.commands.toTray() else window.setShown(true) }

    @Volatile
    private var icon: AutoCloseable? = null

    // window.tray as last set
    private var wanted = false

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
        // A host's lease that ran out brings the icon back within a second (owner, 2026-12-19)
        Executors.newSingleThreadScheduledExecutor { Thread(it, "tray host").apply { isDaemon = true } }
            .scheduleWithFixedDelay(::sync, 1, 1, TimeUnit.SECONDS)
    }

    /** Brings back what waits in the tray, as a menu item does before it shows its window. */
    fun restore() = windows.restore()

    /** Adds or removes the icon; waits for it, so a window minimized after this goes to the tray. */
    @Synchronized
    fun enabled(on: Boolean) {
        wanted = on
        sync()
    }

    /**
     * The icon while window.tray is on and no other app keeps the tray; the windows go there while it is on and an
     * icon, its own or the host's, brings them back.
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
            // Each item brings back what waits in the tray first; then Exit, the close button's way out.
            listOf(menu.map { item -> item.copy(picked = { windows.restore(); item.picked() }) }, listOf(MenuItem("Exit") { main.close() }))
        }
    }

    private fun remove() {
        icon?.close()
        icon = null
    }
}
