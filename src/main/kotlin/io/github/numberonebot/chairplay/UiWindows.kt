package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.ui.UiMainWindow
import io.github.numberonebot.chairplay.ui.UiWindow

/**
 * A window for the settings screen's triggers and keys, present while [available] says so.
 * A minimized window, on the taskbar or in the tray, counts as hidden, so a trigger shows it.
 */
internal fun VideoWindow.asUiWindow(available: () -> Boolean = { true }) = object : UiWindow {
    override val visible get() = this@asUiWindow.visible && !commands.minimized
    override val available get() = available()
    override fun setShown(shown: Boolean) = this@asUiWindow.setShown(shown)
}

/**
 * The main window for Bridge's buttons (POST window "main"): restored and brought to the front, never hidden.
 * The page's state lists only its own triggers' windows (UiController.WINDOWS), so it leaves this one out.
 */
internal fun AppWindows.asUiWindow() = object : UiWindow {
    override val visible get() = main.visible
    override fun setShown(shown: Boolean) {
        if (!shown) return
        tray.restore()
        main.setShown(true)
    }
}

/** A window for its page's Actual size, which fits it to the picture it shows now; present while [available]. */
internal fun VideoWindow.asUiMainWindow(available: () -> Boolean = { true }) = object : UiMainWindow {
    override val available get() = available()
    override val width get() = framebufferSize.width
    override val height get() = framebufferSize.height
    override val minWidth get() = minimumSize.width
    override val minHeight get() = minimumSize.height
    override val picture get() = shownStream
    override fun resizeTo(width: Int, height: Int) = this@asUiMainWindow.resizeTo(width, height)
}
