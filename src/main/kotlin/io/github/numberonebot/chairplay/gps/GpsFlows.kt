package io.github.numberonebot.chairplay.gps

import io.github.numberonebot.chairplay.drive.GeoPoint

/**
 * The GPS output's state and the bodies of its operations; [GpsCoordinator] takes the commands.
 *
 * The state is guarded by [lock]. The operations run on the coordinator's one thread:
 *  - putting the chosen method in force at a connection;
 *  - turning USB on and off;
 *  - resuming USB when the iPhone comes back.
 */
internal class GpsFlows(
    val store: GpsSettingsStore,
    private val car: GpsCar,
    val carplay: GpsChannel,
    val usb: GpsChannel,
    val setup: UsbSetupPort,
    val ops: GpsOperations,
    private val log: (String) -> Unit,
) {
    val lock = Any()

    /** The method the user chose, saved as gps.method. */
    var selected: GpsMethod

    /**
     * The method in force: the one the app started with, or the one the last connection put in force.
     *
     * Volatile because the settings' reconnect marks read it without the lock, inside saves made under the lock.
     */
    @Volatile
    var applied: GpsMethod

    var enabled: Boolean
    var generation = 1L

    /** Why the method in force did not start the last time it was asked to; null once it sends. */
    var reason: GpsReason? = null

    /** A USB iPhone's arrival may resume the saved simulation once; armed again when it goes away. */
    var resumeArmed = true

    init {
        val saved = store.current()
        selected = saved.method
        applied = saved.method
        enabled = saved.enabled
    }

    fun channel(method: GpsMethod) = if (method == GpsMethod.USB) usb else carplay

    fun hasPosition() = car.position() != null

    /** Puts the chosen method in force at a connection: the old one stops as an explicit stop does. */
    fun switchMethod(operation: GpsOperation, from: GpsMethod) {
        if (from == GpsMethod.USB && usb.running) stopUsb(operation) else {
            ops.stage(operation, OperationStage.QUIESCE)
            channel(from).quiesce()
        }
        synchronized(lock) {
            applied = selected
            reason = null
        }
        log("GPS: ${from.key} -> ${selected.key} in force from this connection")
        if (!ops.live(operation)) return
        ops.stage(operation, OperationStage.START)
        startSelected(wizardBounds = true, operation = operation)
    }

    /** Stops the stream, then closes; the simulated position is not cleared, so the car stays where it is. */
    fun stopUsb(operation: GpsOperation) {
        ops.stage(operation, OperationStage.QUIESCE)
        usb.quiesce()
        letGo(operation)
    }

    /** Restarts the saved USB simulation when the iPhone comes back. */
    fun resume(operation: GpsOperation) {
        ops.stage(operation, OperationStage.START)
        startSelected(wizardBounds = true, operation = operation)
    }

    /** The explicit Enable, from the wizard's final button or the switch, just after USB was checked ready. */
    fun enableUsb(operation: GpsOperation, device: UsbDevice) {
        ops.stage(operation, OperationStage.START)
        val seed = car.position()
        if (seed == null) synchronized(lock) { reason = GpsReason.NO_POSITION } else startUsb(seed, device)
    }

    /**
     * Starts the method in force when the switch is on and the car has a position; else records why not.
     *
     * With [wizardBounds], an open USB wizard keeps USB from starting: only its final button starts it.
     */
    fun startSelected(wizardBounds: Boolean, operation: GpsOperation? = null) {
        val (method, on) = synchronized(lock) { applied to enabled }
        if (!on) {
            synchronized(lock) { reason = null }
            return
        }
        val seed = car.position()
        if (seed == null) {
            synchronized(lock) { reason = GpsReason.NO_POSITION }
            return
        }
        if (method == GpsMethod.CARPLAY) {
            val why = carplay.state().reason ?: carplay.start(seed, null)
            synchronized(lock) { reason = why }
            return
        }
        if (wizardBounds && setup.view().open) return
        val ready = setup.readiness()
        // The deadline may have ended the operation while readiness was probed; then start nothing.
        if (operation != null && !ops.live(operation)) return
        when (ready) {
            is UsbReadiness.NotReady -> synchronized(lock) { reason = ready.reason }
            is UsbReadiness.Ready -> startUsb(seed, ready.device)
        }
    }

    /** With USB in force, CarPlay sends the same place beside it: its course turns the map's arrow, USB has none. */
    fun startCarPlayBeside() {
        if (carplay.state().reason != null) return
        car.position()?.let { carplay.start(it, null) }
    }

    private fun startUsb(seed: GeoPoint, device: UsbDevice) {
        val why = usb.start(seed, device)
        synchronized(lock) { reason = why }
        log(if (why == null) "GPS: USB simulation started" else "GPS: USB simulation did not start: ${why.key}")
    }

    /** Closes the session only; the simulated position stays on the iPhone. */
    private fun letGo(operation: GpsOperation) {
        val closed = usb.release { ops.stage(operation, it) }
        log("GPS: USB let go: close $closed")
    }
}
