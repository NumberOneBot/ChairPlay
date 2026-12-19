package io.github.numberonebot.chairplay.platform

import io.github.numberonebot.chairplay.input.GlobalKeyboardCallbacks
import io.github.numberonebot.chairplay.input.GlobalKeyboardSource
import io.github.numberonebot.chairplay.ui.WebViewBackend
import io.github.numberonebot.chairplay.update.UpdateResult
import io.github.numberonebot.chairplay.update.UpdateToast
import java.nio.file.Path

/**
 * What the app asks of the operating system, one contract per concern.
 *
 * [Platforms.current] is the one the app runs on. Each adapter is made on first use, so a system's libraries
 * load only when needed.
 */
internal interface Platform {
    /** The system's name the settings page picks its texts by: "windows", "macos". */
    val id: String

    /** Optional features this system has; the settings page hides the others. */
    val features: Set<Feature>

    /** The desktop: system name, theme, data folder, message box and system pages. */
    val shell: DesktopShell

    /** The claim that keeps a second copy from running on this PC. */
    val oneCopy: OneCopyClaim

    /** TCP keep-alive timing for the session's sockets. */
    val keepAlive: KeepAliveTuning

    /** Where the system locates this PC. */
    val location: LocationSource

    /** The system firewall: whether the iPhone can get in, and adding the rule that lets it. */
    val firewall: Firewall

    /** The PC's Wi-Fi, its wired adapters and the addresses of its physical adapters. */
    val network: PcNetwork

    /** The PC's Bluetooth radio, its paired devices, and RFCOMM to them. */
    val bluetooth: Bluetooth

    /** The PC's default sound devices and its multichannel outputs. */
    val audio: SystemAudio

    /** The GPU video decoding FFmpeg can use here; null decodes in software only. */
    val video: HardwareVideo?

    /** What the system adds to the app's windows: title bar, close and drag, taskbar button. */
    val windowHooks: WindowHooks

    /** The picture and the telemetry shared with games; the system's library loads when it is first used. */
    val bridge: GameBridge

    /**
     * Shows the app's icon in the system tray until closed; throws when the system has no tray.
     *
     * A click calls [clicked]. The menu asks [menu] for its groups each time it opens.
     */
    fun trayIcon(tooltip: String, clicked: () -> Unit, menu: () -> List<List<MenuItem>>): AutoCloseable

    /** The source of keys pressed while another window has focus; it listens once started. */
    fun globalKeyboard(callbacks: GlobalKeyboardCallbacks): GlobalKeyboardSource

    /** The web view that holds the settings page in a window; the library loads when this is called. */
    fun webView(userData: Path, debug: Boolean): WebViewBackend

    /** Shows the update dialog for [result]; true when the user chose to open the releases page. */
    fun updateDialog(result: UpdateResult): Boolean

    /** Shows [toast] as the system's notification, which takes no focus. */
    fun updateToast(toast: UpdateToast)

    /**
     * Shows the system's Open dialog for one file kind ([patterns] like `*.gpx`); null when the user cancels.
     *
     * It starts in [folder] until the user has opened a file elsewhere.
     */
    fun openFile(title: String, filterName: String, patterns: List<String>, folder: Path): Path?

    /** Shows a call's [notice] in the system's notifications, replacing that call's last one; does nothing by default. */
    fun callNotice(notice: io.github.numberonebot.chairplay.CallNotice) {}

    /** Shows a message of the iPhone's as a [notice] in the system's notifications; none here. */
    fun iphoneNotice(notice: io.github.numberonebot.chairplay.notifications.IphoneNotice) {}

    /**
     * Forwards the paired iPhone's notifications over Bluetooth LE to the system's, for as long as the app runs.
     *
     * Only while [shown]; each one shown goes to [noticed].
     * [status] gets the channel's state as it changes: "receiving", "out-of-reach" or "unpaired".
     * Null where the system has no such channel.
     */
    fun iphoneNotifications(
        shown: () -> Boolean,
        noticed: (io.github.numberonebot.chairplay.notifications.IphoneNotice) -> Unit,
        status: (String) -> Unit,
    ): AutoCloseable? = null

    /**
     * Ties [window] (the system's handle) to the system's media panel; null where there is no such panel.
     *
     * The returned function shows a track there, or with null takes the window out.
     * The panel's buttons reach [pressed] as control actions ("media.playpause").
     */
    fun mediaPanel(window: Long, pressed: (String) -> Unit): ((io.github.numberonebot.chairplay.PanelTrack?) -> Unit)? = null

    /** Pairs the iPhone over Bluetooth LE, which makes its classic pairing too; 0 when paired. The iPhone asks its user. */
    fun pairIphone(): Int = -1

    /** Removes the iPhone's pairings, classic and LE, on this PC. */
    fun unpairIphone() {}

    /** How many of a joystick's buttons are real, by its HID descriptor; null when all are. */
    fun joystickButtons(guid: String): Int? = null
}

/** A part of the app only some systems have, by the [key] the settings page knows it by. */
internal enum class Feature(val key: String) {
    USB_GPS("usbGps"),
    GAME_BRIDGE("gameBridge"),
    GLOBAL_KEYBOARD("globalKeyboard"),
    LOCATION("location"),
    /** The iPhone's notifications over Bluetooth LE, with ChairPlay's own LE pairing that they need. */
    IPHONE_NOTIFICATIONS("iphoneNotifications"),
    /** The iPhone's messages over the plain Bluetooth pairing, as notifications. */
    IPHONE_MESSAGES("iphoneMessages"),
}
