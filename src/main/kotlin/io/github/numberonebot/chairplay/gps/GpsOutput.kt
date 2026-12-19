package io.github.numberonebot.chairplay.gps

// The GPS output's state as the page reads it (state.gps.output).
// The chosen method and the saved switch are kept apart from whether the phone is reachable and positions go.
// The page and the USB setup both read these shapes, so a change here changes them too.

/** gps.method: which channel takes the car's position to the iPhone. */
enum class GpsMethod(val key: String) {
    CARPLAY("carplay"),
    USB("usb");

    companion object {
        fun of(key: String): GpsMethod? = entries.firstOrNull { it.key == key }
    }
}

/** Whether the selected method can send now. */
enum class Availability(val key: String) { READY("ready"), UNAVAILABLE("unavailable"), PREPARING("preparing"), ERROR("error") }

/** Why the selected method does not send; codes, never English, for the page to word. */
enum class GpsReason(val key: String) {
    CARPLAY_NOT_CONNECTED("carplay-not-connected"),
    /** The connected session identified without the GPS this method needs, so the user reconnects. */
    CARPLAY_RECONNECT_NEEDED("carplay-reconnect-needed"),
    USB_SETUP_NEEDED("usb-setup-needed"),
    USB_NOT_CONNECTED("usb-not-connected"),
    /** Plugged in but a prerequisite is gone (trust, Developer Mode, the image); [UsbSetupView] says which. */
    USB_NOT_READY("usb-not-ready"),
    /** usbmux does not answer (Apple Devices closed, or no drivers), so we cannot tell if the cable is in. */
    USB_DRIVER_OFF("usb-driver-off"),
    USB_HELPER_FAILED("usb-helper-failed"),
    /** The car has no position yet (placed=false); the page lets the user place it. */
    NO_POSITION("no-position"),
}

enum class OperationKind(val key: String) {
    /** APPLY: a reconnect puts the chosen method in force; the old one stops, the new one starts. */
    APPLY("apply"), ENABLE("enable"), DISABLE("disable"), RESUME("resume"), SHUTDOWN("shutdown"),
}

enum class OperationStage(val key: String) {
    QUIESCE("quiesce"), CLOSE("close"), START("start"),
}

/** The one operation running; meanwhile the switch waits and the car stands still. */
data class GpsOperation(
    val id: Long,
    val generation: Long,
    val kind: OperationKind,
    val stage: OperationStage,
    val target: GpsMethod?,
    val startedAtMillis: Long,
)

enum class NoticeTone(val key: String) { INFO("info"), WARN("warn"), BAD("bad") }

enum class NoticeCode(val key: String) {
    /** USB and the switch saved on, but no phone: a warning above the settings, kept while that lasts. */
    USB_UNAVAILABLE("usb-unavailable"),
    /** Track playback cannot play the chosen file; args.reason says why. Stays until the next file. */
    TRACK_UNREADABLE("track-unreadable"),
    /** USB and the switch saved on, but usbmux silent: the same warning, with Open Apple Devices. */
    USB_DRIVER_OFF("usb-driver-off"),
}

data class GpsNotice(
    val id: Long,
    val tone: NoticeTone,
    val code: NoticeCode,
    val args: Map<String, String> = emptyMap(),
    val expiresAtMillis: Long? = null,
)

/** The USB iPhone as the page names it: [ref] is opaque (never the UDID), [name] the phone's own. */
data class UsbDeviceView(val ref: String, val name: String)

data class GpsOutput(
    /** The method the user chose (gps.method). */
    val selected: GpsMethod,
    /** The method in force: [selected] once a CarPlay reconnect applied it. */
    val applied: GpsMethod,
    val enabledIntent: Boolean,
    val activeMethod: GpsMethod?,
    val running: Boolean,
    val availability: Availability,
    val reason: GpsReason?,
    /** A USB iPhone was prepared before (gps.usb.device saved), so the page hides its "complete setup" hint. */
    val usbPrepared: Boolean,
    val device: UsbDeviceView?,
    /** Commands the method's channel took this run: CarPlay updates, or helper-acknowledged USB sets. */
    val successfulSends: Long,
    /** The method's fixes a second: gps.carplay.rate for CarPlay, gps.usb.rate for USB. */
    val rateHz: Int,
    /** Grows with each accepted method change; a gps-method command names the one it saw, so stale ones fail. */
    val generation: Long,
    val operation: GpsOperation?,
    val notices: List<GpsNotice>,
) {
    fun toPage(): Map<String, Any?> = linkedMapOf(
        "selected" to selected.key,
        "applied" to applied.key,
        "enabledIntent" to enabledIntent,
        "activeMethod" to activeMethod?.key,
        "running" to running,
        "availability" to availability.key,
        "reason" to reason?.key,
        "usbPrepared" to usbPrepared,
        "device" to device?.let { mapOf("ref" to it.ref, "name" to it.name) },
        "successfulSends" to successfulSends,
        "rateHz" to rateHz,
        "generation" to generation,
        "operation" to operation?.let {
            linkedMapOf(
                "id" to it.id, "generation" to it.generation, "kind" to it.kind.key, "stage" to it.stage.key,
                "target" to it.target?.key, "startedAt" to it.startedAtMillis,
            )
        },
        "notices" to notices.map {
            linkedMapOf("id" to it.id, "tone" to it.tone.key, "code" to it.code.key, "args" to it.args, "expiresAt" to it.expiresAtMillis)
        },
    )
}
