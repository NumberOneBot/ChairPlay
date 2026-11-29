package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.ui.ChairPlayUi

/**
 * The ways to the settings besides CarPlay's car button, which car.button can leave out (owner, 2026-11-29): the
 * settings' key (F1 by default).
 */
internal fun windowMenus(ui: ChairPlayUi, controls: AppControls) {
    controls.settings = ui::showSettings
}
