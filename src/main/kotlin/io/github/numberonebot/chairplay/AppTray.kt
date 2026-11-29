package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.media.TrayWindows
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.platform.MenuItem
import java.awt.EventQueue
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.image.BaseMultiResolutionImage
import javax.imageio.ImageIO
import java.awt.MenuItem as AwtMenuItem

/**
 * ChairPlay's icon in the system tray while window.tray is on (owner, 2026-11-26): a click on it shows the windows
 * waiting there or hides them ([TrayWindows]); its menu (owner, 2026-11-29) holds [menu]'s items and Exit. The icon is new to the app: the toast (toast.cc) is a
 * WinRT notification that needs none, and AWT's SystemTray, in the image already (java.desktop), saves native code.
 * AWT starts only once the setting is on.
 */
internal class AppTray(private val main: VideoWindow, others: List<VideoWindow>) {
    private val windows = TrayWindows(main, others, { it.visible }) { window, on -> window.commands.tray(on) }

    @Volatile
    private var icon: TrayIcon? = null

    /** The menu's items before Exit (WindowMenus); set once the UI exists, which can be after the icon. */
    @Volatile
    var menu: List<MenuItem> = emptyList()
        set(value) {
            field = value
            // Without the icon AWT is not started; the icon takes the items as it is made.
            if (icon != null) EventQueue.invokeLater { icon?.popupMenu = popup() }
        }

    init {
        main.commands.onMinimized = { minimized -> if (minimized) windows.minimized() else windows.restored(main) }
        // The AltScreen or the controls minimized alone goes to the taskbar: only its return (a call, its trigger)
        // matters here.
        others.forEach { other -> other.commands.onMinimized = { minimized -> if (!minimized) windows.restored(other) } }
        // No shutdown hook of its own: SystemTray.remove there waits for AWT's event thread, which no longer answers,
        // and the process never ends. AWT's own shutdown (WToolkit) deletes the icon.
    }

    /** Adds or removes the icon, on AWT's thread; waits for it, so a window minimized after this goes to the tray. */
    fun enabled(on: Boolean) {
        if (!on && icon == null) return
        EventQueue.invokeAndWait {
            runCatching { if (on) add() else remove() }.onFailure { log("system tray icon not ${if (on) "added" else "removed"}: $it") }
        }
    }

    private fun add() {
        if (icon != null) return
        if (!SystemTray.isSupported()) return log("no system tray: window.tray does nothing")
        val made = TrayIcon(image(), "ChairPlay").apply {
            isImageAutoSize = true
            popupMenu = popup()
            addMouseListener(object : MouseAdapter() {
                // A double click's second click does nothing more.
                override fun mouseClicked(event: MouseEvent) {
                    if (event.button == MouseEvent.BUTTON1 && event.clickCount == 1) windows.clicked()
                }

                // AWT tells nothing before its menu opens, which Windows does as the button comes up: greyed here.
                override fun mousePressed(event: MouseEvent) {
                    if (event.button == MouseEvent.BUTTON3) popupMenu?.let(::grey)
                }
            })
        }
        SystemTray.getSystemTray().add(made)
        icon = made
        windows.enabled = true
    }

    private fun remove() {
        windows.enabled = false
        icon?.let { SystemTray.getSystemTray().remove(it) }
        icon = null
    }

    // The items, each bringing back what waits in the tray first; then Exit, the close button's way out.
    private fun popup() = PopupMenu().apply {
        for (item in menu) add(AwtMenuItem(item.label).apply { addActionListener { windows.restore(); item.picked() } })
        if (menu.isNotEmpty()) addSeparator()
        add(AwtMenuItem("Exit").apply { addActionListener { main.close() } })
    }

    private fun grey(popup: PopupMenu) = menu.forEachIndexed { index, item -> popup.getItem(index).isEnabled = item.available() }

    // The window's icons (packaging/icon/make_icon.py): AWT picks the size the display scale needs.
    private fun image() = BaseMultiResolutionImage(*listOf(16, 32, 48).map { size ->
        checkNotNull(AppTray::class.java.getResourceAsStream("/icons/chairplay-$size.png")).use(ImageIO::read)
    }.toTypedArray())
}
