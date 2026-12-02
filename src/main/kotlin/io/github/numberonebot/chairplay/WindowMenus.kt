package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.ui.ChairPlayUi
import io.github.numberonebot.chairplay.ui.UiWindow

/**
 * The ways to the settings besides CarPlay's car button, which car.button can leave out (owner, 2026-11-29): the
 * settings' key (F1 by default), the CarPlay window's own menu and the tray icon's. The menus also show the controls
 * and AltScreen windows, as the settings page's triggers do ([uiWindows]), the AltScreen's only while there is one; an
 * item shows its window and never hides it.
 */
internal fun windowMenus(ui: ChairPlayUi, controls: AppControls, windows: AppWindows, uiWindows: Map<String, UiWindow>) {
    // The key toggles, as F does full screen; a menu's item, chosen by sight, only opens them.
    controls.settings = ui::toggleSettings
    // The windows in the toolbar's order, AltScreen before Controls (owner, 2026-12-02).
    val items = listOf(
        MenuItem("Settings") { ui.showSettings() },
        windowItem("AltScreen", uiWindows.getValue("altscreen")),
        windowItem("Controls", uiWindows.getValue("controls")),
    )
    windows.main.commands.menu = items
    windows.tray.menu = items
}

private fun windowItem(label: String, window: UiWindow) =
    MenuItem(label, available = { window.available }) { if (window.available) window.setShown(true) }
