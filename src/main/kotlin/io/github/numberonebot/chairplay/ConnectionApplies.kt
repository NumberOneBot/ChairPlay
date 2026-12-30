package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.log.LogLevel
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.ui.ChairPlayUi

/**
 * Applies a connection's settings ([now]), read once at its bring-up.
 *
 * Screen settings saved since the last connection take effect here: the main window's shape and size,
 * and the AltScreen's on/off, size, and first view.
 */
internal fun connectionApplies(ui: ChairPlayUi, window: VideoWindow, title: MainTitle, altView: AltscreenView, appGps: AppGps, audio: AppAudio):
    (DesktopConfig) -> Unit = { now ->
    screenApplies(ui, window, title, audio)(now)
    now.altscreenWarnings.forEach { appLog.log(LogLevel.WARNING, it) }
    altView.connected(now)
    appGps.carplay.identified(now.gps.carPlayGps)
    // A GPS method chosen since the last connection takes effect with this one.
    appGps.coordinator.connected()
}

/**
 * The main screen's part of [connectionApplies]: the page, the game screens' pill, the window, and its title.
 * Runs again if a game's display arrived after the bring-up read the settings (WirelessBootstrap.onScreens).
 */
internal fun screenApplies(ui: ChairPlayUi, window: VideoWindow, title: MainTitle, audio: AppAudio): (DesktopConfig) -> Unit = { now ->
    ui.connected(now)
    audio.connected(now)
    val size = WindowSize(now.displayWidth, now.displayHeight)
    val pixelAspect = now.display.pixelAspect
    if (size != window.stream || pixelAspect != window.pixelAspect) {
        log("display ${size.width}x${size.height} px from this connection on")
        window.setStream(size, pixelAspect = pixelAspect)
        title.connecting(size)
    }
}
