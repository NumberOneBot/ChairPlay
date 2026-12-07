package io.github.numberonebot.chairplay.platform

import io.github.numberonebot.chairplay.input.GlobalKeyboardCallbacks
import io.github.numberonebot.chairplay.input.GlobalKeyboardSource
import io.github.numberonebot.chairplay.ui.WebViewBackend
import io.github.numberonebot.chairplay.update.UpdateResult
import io.github.numberonebot.chairplay.update.UpdateToast
import java.nio.file.Path

/**
 * What the app asks of the operating system, one contract per concern. [Platforms.current] is the one the app runs on;
 * each adapter is made the first time it is asked for, so a system's libraries load only when they are used.
 */
internal interface Platform {
    /** The system's name the settings page picks its texts by: "windows", "macos". */
    val id: String

    /** What this system can do of what not every system can; the settings page hides the others. */
    val features: Set<Feature>

    /** The desktop's own facts: the system's name, its theme, and the app's data folder; its message box and pages. */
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

    /** What the system adds to the app's windows: their title bar, their close and drag, their taskbar button. */
    val windowHooks: WindowHooks

    /** The picture and the telemetry shared with games; the system's library loads when it is first used. */
    val bridge: GameBridge

    /**
     * The app's icon in the system tray, [tooltip] on hover, until closed: a click calls [clicked], and the menu shows
     * [menu]'s groups, asked each time it opens. Throws when the system has no tray.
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
     * Shows the system's Open dialog for one file kind ([patterns] like `*.gpx`), in [folder] until the user has
     * opened a file elsewhere; null when the user cancelled.
     */
    fun openFile(title: String, filterName: String, patterns: List<String>, folder: Path): Path?

    /** Shows an incoming call's [notice] in the system's notifications, replacing the one before for that call; none here. */
    fun callNotice(notice: io.github.numberonebot.chairplay.CallNotice) {}

    /** Shows a message of the iPhone's as a [notice] in the system's notifications; none here. */
    fun iphoneNotice(notice: io.github.numberonebot.chairplay.notifications.IphoneNotice) {}

    /**
     * Starts the paired iPhone's notifications over Bluetooth LE into the system's notifications while [shown], each one
     * shown told to [noticed], for as long as the app runs; the channel's [status] ("receiving", "out-of-reach",
     * "unpaired") as it changes. Null where the system has none.
     */
    fun iphoneNotifications(
        shown: () -> Boolean,
        noticed: (io.github.numberonebot.chairplay.notifications.IphoneNotice) -> Unit,
        status: (String) -> Unit,
    ): AutoCloseable? = null

    /**
     * Ties the window with the system's handle [window] to the system's media panel: what it returns shows a track
     * there, null takes it out; the panel's buttons come to [pressed] as control actions ("media.playpause"). Null where
     * the system has no such panel.
     */
    fun mediaPanel(window: Long, pressed: (String) -> Unit): ((io.github.numberonebot.chairplay.PanelTrack?) -> Unit)? = null

    /** Pairs the iPhone over Bluetooth LE, which makes its classic pairing too; 0 when paired. The iPhone asks its user. */
    fun pairIphone(): Int = -1

    /** Removes the iPhone's pairings, classic and LE, on this PC. */
    fun unpairIphone() {}

    /** How many of the buttons of the joystick a GLFW [guid] names are real, by its descriptor; null for all of them. */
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
