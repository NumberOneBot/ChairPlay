package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.ui.ChairPlayUi
import io.github.numberonebot.chairplay.ui.UiWindow

/**
 * The ways to the settings besides CarPlay's car button, which car.button can leave out (owner, 2026-11-29): the
 * settings' key (F1 by default), and the CarPlay window's own menu. That menu also shows the controls and AltScreen
 * windows, as the settings page's triggers do ([uiWindows]), the AltScreen's only while there is one; an item shows its
 * window and never hides it.
 */
internal fun windowMenus(ui: ChairPlayUi, controls: AppControls, windows: AppWindows, uiWindows: Map<String, UiWindow>) {
    controls.settings = ui::showSettings
    windows.main.commands.menu = listOf(
        MenuItem("Settings") { ui.showSettings() },
        windowItem("Controls", uiWindows.getValue("controls")),
        windowItem("AltScreen", uiWindows.getValue("altscreen")),
    )
}

private fun windowItem(label: String, window: UiWindow) =
    MenuItem(label, available = { window.available }) { if (window.available) window.setShown(true) }
