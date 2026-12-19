package io.github.numberonebot.chairplay.gps

// The page's GPS commands, and the coordinator's calls into the USB setup.
// gps.method, gps.enabled and gps.usb.device change only through these: the settings endpoint refuses them.

enum class CommandOutcome(val key: String) {
    ACCEPTED("accepted"),
    /** The same method again, or nothing to do: no operation runs. */
    NO_CHANGE("no-change"),
    /** The generation or operation named is no longer the current one. */
    STALE("stale"),
    /** Another operation holds the app; the page waits for it. */
    BUSY("busy"),
    INVALID("invalid"),
    /** Enable with USB not ready opened the setup; the switch stays saved off until its final Enable. */
    SETUP_OPENED("setup-opened"),
}

enum class SetupAction(val key: String) {
    REVEAL("reveal"),
    TOOLS("tools"),
    RETRY("retry"),
    /** The final Enable USB GPS: one atomic command, even with USB already chosen. */
    ENABLE("enable"),
    /** Finishes the setup and leaves the switch as it was. */
    DONE("done"),
    CANCEL("cancel");

    companion object {
        fun of(key: String): SetupAction? = entries.firstOrNull { it.key == key }
    }
}

interface GpsCommands {
    fun output(): GpsOutput
    fun usbSetup(): UsbSetupView

    fun selectMethod(method: GpsMethod, generation: Long): CommandOutcome

    fun setEnabled(enabled: Boolean): CommandOutcome

    fun openUsbSetup(intent: SetupIntent): CommandOutcome

    /** [step] is used only by retry. */
    fun usbSetupAction(operationId: Long, action: SetupAction, step: SetupStep? = null): CommandOutcome
}

/** Whether the prepared USB iPhone can send now; checked when the coordinator starts or resumes USB. */
sealed interface UsbReadiness {
    data class Ready(val device: UsbDevice) : UsbReadiness
    data class NotReady(val reason: GpsReason, val step: SetupStep?) : UsbReadiness
}

/** The USB setup wizard, driven by the coordinator. */
interface UsbSetupPort {
    fun view(): UsbSetupView

    /** Opens the wizard on the first step not done; sends no position. */
    fun open(intent: SetupIntent): CommandOutcome

    fun act(operationId: Long, action: SetupAction, step: SetupStep? = null): CommandOutcome

    /** Probes the prepared phone without opening the wizard: at start, and when a USB iPhone arrives. */
    fun readiness(): UsbReadiness

    /**
     * Called on the wizard's ENABLE or DONE, after readiness is checked again.
     *
     * The coordinator saves gps.usb.device. For ENABLE it also chooses USB, saves the switch on and starts
     * the one writer, atomically.
     */
    var onFinish: (operationId: Long, device: UsbDevice, enable: Boolean) -> CommandOutcome

    /** Tells the coordinator the view changed, so the page gets a new state. */
    var onChanged: () -> Unit
}
