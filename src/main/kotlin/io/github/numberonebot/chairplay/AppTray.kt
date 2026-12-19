package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.input.KeyboardFocusLease
import io.github.numberonebot.chairplay.media.TrayWindows
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.platform.Platforms
import java.util.Timer
import java.util.TimerTask

/**
 * ChairPlay's icon in the system tray while window.tray is on (owner, 2026-11-26): a click on it shows the windows
 * waiting there or hides them ([TrayWindows]); its menu (owner, 2026-11-29) holds [menu]'s items and Exit. The system
 * draws both (Platform.trayIcon): AWT's tray drew its menu items itself, in no system's style.
 * While another app keeps the tray for ChairPlay ([HOSTS]), the windows still go there, without ChairPlay's own icon.
 */
internal class AppTray(private val main: VideoWindow, others: List<VideoWindow>) {
    private val windows = TrayWindows(main, others, { it.visible }) { window, on -> window.commands.tray(on) }

    @Volatile
    private var icon: AutoCloseable? = null

    // window.tray as last set
    private var wanted = false

    /** The menu's items before Exit (WindowMenus), read each time the menu opens. */
    @Volatile
    var menu: List<MenuItem> = emptyList()

    init {
        main.commands.onMinimized = { minimized -> if (minimized) windows.minimized() else windows.restored(main) }
        // The AltScreen or the controls minimized alone goes to the taskbar: only its return (a call, its trigger)
        // matters here.
        others.forEach { other -> other.commands.onMinimized = { minimized -> if (!minimized) windows.restored(other) } }
        // A host's lease that ran out brings the icon back within a second (owner, 2026-12-19)
        Timer("tray host", true).schedule(object : TimerTask() { override fun run() = sync() }, 1_000, 1_000)
    }

    /** Brings back what waits in the tray, as a menu item does before it shows its window. */
    fun restore() = windows.restore()

    /** Adds or removes the icon; waits for it, so a window minimized after this goes to the tray. */
    @Synchronized
    fun enabled(on: Boolean) {
        wanted = on
        sync()
    }

    // The icon while window.tray is on and no other app keeps the tray; the windows go there while it is on and an
    // icon, its own or the host's, brings them back.
    @Synchronized
    private fun sync() {
        val hosted = HOSTS.active()
        val shown = wanted && !hosted
        if (shown != (icon != null)) {
            runCatching { if (shown) add() else remove() }.onFailure { log("system tray icon not ${if (shown) "added" else "removed"}: $it") }
        }
        val toTray = wanted && (hosted || icon != null)
        if (windows.enabled != toTray) windows.enabled = toTray
    }

    private fun add() {
        icon = Platforms.current.trayIcon("ChairPlay", windows::clicked) {
            // Each item brings back what waits in the tray first; then Exit, the close button's way out.
            listOf(menu.map { item -> item.copy(picked = { windows.restore(); item.picked() }) }, listOf(MenuItem("Exit") { main.close() }))
        }
    }

    private fun remove() {
        icon?.close()
        icon = null
    }

    companion object {
        /**
         * The apps keeping the tray for ChairPlay (ChairPlay Bridge, its setting; owner, 2026-12-19): each renews its
         * lease through the local API (POST tray-host) within 2 s, so one that quits or fails gives the icon back.
         */
        val HOSTS = KeyboardFocusLease()

        /** [client] keeps the tray ([held]) or lets it go: the page's API, as keyboard-focus is. */
        fun host(client: String, held: Boolean) { HOSTS.update(client, held) }
    }
}
