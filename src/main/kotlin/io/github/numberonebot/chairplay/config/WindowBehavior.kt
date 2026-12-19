package io.github.numberonebot.chairplay.config

import java.util.Properties

/** How the desktop windows behave: on top, on a call, in the system tray. None changes the iPhone's session. */
class WindowBehavior(settings: Properties) {
    val mainOnTop = settings.booleanSetting("window.always.on.top", false)

    /** window.title.battery: the iPhone's battery in the CarPlay window's title while a session runs (owner, 2026-12-06). */
    val titleBattery = settings.booleanSetting("window.title.battery", false)
    val altscreenOnTop = settings.booleanSetting("altscreen.always.on.top", false)

    /** controls.always.on.top: the Controls window above the others, on its own (owner, 2026-12-11). */
    val controlsOnTop = settings.booleanSetting("controls.always.on.top", false)

    /** window.front.on.call: an incoming call shows the CarPlay window and brings it to the front. */
    val frontOnCall = settings.booleanSetting("window.front.on.call", false)

    /**
     * window.iphone.notifications: the iPhone's notifications, over Bluetooth LE, as Windows' own (owner, 2026-12-05),
     * and its messages, over the plain pairing (owner, 2026-12-07).
     */
    val iphoneNotifications = settings.booleanSetting("window.iphone.notifications", true)

    /** window.flash.on.notification: an iPhone notification flashes the CarPlay window's taskbar button a few seconds. */
    val flashOnNotification = settings.booleanSetting("window.flash.on.notification", false)

    /** window.front.on.notification: an iPhone notification with its sound brings the CarPlay window to the front. */
    val frontOnNotification = settings.booleanSetting("window.front.on.notification", false)

    /** window.tray: ChairPlay's icon in the system tray, where minimized windows go (AppTray); on by default (owner, 2026-12-19). */
    val tray = settings.booleanSetting("window.tray", true)
}
