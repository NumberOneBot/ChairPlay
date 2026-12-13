package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.log.LogLevel
import io.github.numberonebot.chairplay.media.VideoWindow
import io.github.numberonebot.chairplay.ui.ChairPlayUi

/**
 * What each connection's settings ([now], read once at its bring-up) put in force. The screens saved since come with
 * the next connection: the main window takes the new picture's shape and size, and the AltScreen turns on or off, or
 * takes its new size and the view it starts with.
 */
internal fun connectionApplies(ui: ChairPlayUi, window: VideoWindow, title: MainTitle, altView: AltscreenView, appGps: AppGps, audio: AppAudio):
    (DesktopConfig) -> Unit = { now ->
    screenApplies(ui, window, title, audio)(now)
    now.altscreenWarnings.forEach { appLog.log(LogLevel.WARNING, it) }
    altView.connected(now)
    appGps.carplay.identified(now.gps.carPlayGps)
    // The GPS method chosen since the last connection goes in force with this one (D8).
    appGps.coordinator.connected()
}

/**
 * The main screen's part of [connectionApplies]: the page, the game screens' pill, the window and its title. Run again
 * when the iPhone connects with a game's display taken since the bring-up's reading (WirelessBootstrap.onScreens).
 */
internal fun screenApplies(ui: ChairPlayUi, window: VideoWindow, title: MainTitle, audio: AppAudio): (DesktopConfig) -> Unit = { now ->
    ui.connected(now)
    audio.connected(now)
    val size = WindowSize(now.displayWidth, now.displayHeight)
    if (size != window.stream) {
        log("display ${size.width}x${size.height} px from this connection on")
        window.setStream(size)
        title.connecting(size)
    }
}
