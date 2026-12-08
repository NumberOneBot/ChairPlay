package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.media.TrayWindows
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.platform.Platforms

/**
 * ChairPlay's icon in the system tray while window.tray is on (owner, 2026-11-26): a click on it shows the windows
 * waiting there or hides them ([TrayWindows]); its menu (owner, 2026-11-29) holds [menu]'s items and Exit. The system
 * draws both (Platform.trayIcon): AWT's tray drew its menu items itself, in no system's style.
 */
internal class AppTray(private val main: VideoWindow, others: List<VideoWindow>) {
    private val windows = TrayWindows(main, others, { it.visible }) { window, on -> window.commands.tray(on) }

    @Volatile
    private var icon: AutoCloseable? = null

    /** The menu's items before Exit (WindowMenus), read each time the menu opens. */
    @Volatile
    var menu: List<MenuItem> = emptyList()

    init {
        main.commands.onMinimized = { minimized -> if (minimized) windows.minimized() else windows.restored(main) }
        // The AltScreen or the controls minimized alone goes to the taskbar: only its return (a call, its trigger)
        // matters here.
        others.forEach { other -> other.commands.onMinimized = { minimized -> if (!minimized) windows.restored(other) } }
    }

    /** Brings back what waits in the tray, as a menu item does before it shows its window. */
    fun restore() = windows.restore()

    /** Adds or removes the icon; waits for it, so a window minimized after this goes to the tray. */
    @Synchronized
    fun enabled(on: Boolean) {
        runCatching { if (on) add() else remove() }.onFailure { log("system tray icon not ${if (on) "added" else "removed"}: $it") }
    }

    private fun add() {
        if (icon != null) return
        icon = Platforms.current.trayIcon("ChairPlay", windows::clicked) {
            // Each item brings back what waits in the tray first; then Exit, the close button's way out.
            listOf(menu.map { item -> item.copy(picked = { windows.restore(); item.picked() }) }, listOf(MenuItem("Exit") { main.close() }))
        }
        windows.enabled = true
    }

    private fun remove() {
        windows.enabled = false
        icon?.close()
        icon = null
    }
}
