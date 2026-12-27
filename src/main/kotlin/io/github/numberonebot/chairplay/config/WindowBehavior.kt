package io.github.numberonebot.chairplay.config

import java.util.Properties

/** How the desktop windows behave: on top, on a call, in the system tray. None changes the iPhone's session. */
class WindowBehavior(settings: Properties) {
    val mainOnTop = settings.booleanSetting("window.always.on.top", false)

    /** window.title.signal: the iPhone's cellular signal in the CarPlay window's title while a session runs. */
    val titleSignal = settings.booleanSetting("window.title.signal", false)

    /** window.title.battery: the iPhone's battery in the CarPlay window's title while a session runs. */
    val titleBattery = settings.booleanSetting("window.title.battery", false)
    val altscreenOnTop = settings.booleanSetting("altscreen.always.on.top", false)

    /** controls.always.on.top: the Controls window above the others, independent of window.always.on.top. */
    val controlsOnTop = settings.booleanSetting("controls.always.on.top", false)

    /** window.front.on.call: an incoming call shows the CarPlay window and brings it to the front. */
    val frontOnCall = settings.booleanSetting("window.front.on.call", false)

    /**
     * window.iphone.notifications: the iPhone's notifications as Windows' own, over Bluetooth LE,
     * and its messages, over the plain pairing.
     */
    val iphoneNotifications = settings.booleanSetting("window.iphone.notifications", true)

    /** window.flash.on.notification: an iPhone notification flashes the CarPlay window's taskbar button a few seconds. */
    val flashOnNotification = settings.booleanSetting("window.flash.on.notification", false)

    /** window.front.on.notification: an iPhone notification with its sound brings the CarPlay window to the front. */
    val frontOnNotification = settings.booleanSetting("window.front.on.notification", false)

    /** window.tray: ChairPlay's icon in the system tray, where minimized windows go (AppTray). */
    val tray = settings.booleanSetting("window.tray", false)

    /** window.tray.on.close: with [tray], the CarPlay window's close button takes the windows there too. */
    val trayOnClose = settings.booleanSetting("window.tray.on.close", false)
}
