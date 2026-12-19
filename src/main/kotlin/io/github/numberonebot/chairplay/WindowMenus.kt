package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.input.ControlAction
import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.ui.ChairPlayUi
import io.github.numberonebot.chairplay.ui.UiWindow

/**
 * The ways to the settings besides CarPlay's car button, which car.button can turn off.
 *
 * They are the settings key (F1 by default), the CarPlay window's menu, and the tray icon's menu.
 * The menus also show the controls and AltScreen windows, like the page's triggers ([uiWindows]).
 * The AltScreen item appears only while there is one. An item shows its window and never hides it.
 */
internal fun windowMenus(ui: ChairPlayUi, controls: AppControls, windows: AppWindows, uiWindows: Map<String, UiWindow>) {
    // The key toggles, as F does full screen; a menu's item, chosen by sight, only opens them.
    controls.settings = ui::toggleSettings
    // A window's key shows or hides it; the AltScreen's works only while there is one.
    // A minimized window counts as hidden (asUiWindow), and the toolbar's triggers follow its minimizing.
    fun toggle(name: String) = uiWindows.getValue(name).let { if (it.available) it.setShown(!it.visible) }
    windows.tray.minimizedChanged = ui::windowsChanged
    controls.controlsWindow = { toggle("controls") }
    controls.altscreenWindow = { toggle("altscreen") }
    // The windows in the toolbar's order, AltScreen before Controls, each with its current key.
    val items = listOf(
        MenuItem("Settings", key = { controls.keyOf(ControlAction.SETTINGS) }) { ui.showSettings() },
        windowItem("AltScreen", uiWindows.getValue("altscreen")) { controls.keyOf(ControlAction.ALTSCREEN_WINDOW) },
        windowItem("Controls", uiWindows.getValue("controls")) { controls.keyOf(ControlAction.CONTROLS) },
    )
    windows.main.commands.menu = items
    windows.tray.menu = items
}

private fun windowItem(label: String, window: UiWindow, key: () -> String?) =
    MenuItem(label, available = { window.available }, key = key) { if (window.available) window.setShown(true) }
