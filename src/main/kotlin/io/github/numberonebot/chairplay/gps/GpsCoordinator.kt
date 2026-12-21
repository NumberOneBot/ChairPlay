package io.github.numberonebot.chairplay.gps

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns the GPS output: the chosen method, the one in force, the saved switch, and the one writer.
 *
 * A chosen method is only saved; the next CarPlay connection puts it in force ([connected]).
 * Commands come from the page and the USB wizard's final button ([UsbSetupPort.onFinish]).
 * Their operations run on one thread, as does [reconcile], run on channel changes and each [GpsTiming.tickMillis].
 * [reconcile] keeps the method in force sending, the other quiet, and resumes USB when the iPhone comes back.
 */
class GpsCoordinator(
    store: GpsSettingsStore,
    car: GpsCar,
    carplay: GpsChannel,
    usb: GpsChannel,
    setup: UsbSetupPort,
    hold: InputHold = InputHold.NONE,
    private val log: (String) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
    private val timing: GpsTiming = GpsTiming(),
    private val worker: ScheduledExecutorService = daemonThread("gps-coordinator"),
    watchdog: ScheduledExecutorService = daemonThread("gps-watchdog"),
) : GpsCommands {
    /** Set by the app; called when [output] or [usbSetup] changes. */
    @Volatile var changed: () -> Unit = {}

    private val notices = GpsNotices(clock)
    // Each operation step updates the page; its end also asks for a reconcile, which waits while one runs.
    private val ops = GpsOperations(clock, hold, worker, watchdog, timing.operationMillis, log) { changed(); poke() }
    private val flows = GpsFlows(store, car, carplay, usb, setup, ops, log)
    private val queued = AtomicBoolean()
    @Volatile private var connecting = false
    // Until this time a CarPlay bring-up calls the iPhone over Bluetooth, so USB stays closed ([connected]).
    @Volatile private var callEnds = 0L
    private var wizardWasOpen = false
    private var usbWasRunning = false
    private var lastOutput: GpsOutput? = null

    init {
        carplay.onChanged = ::poke
        usb.onChanged = ::poke
        setup.onFinish = ::finishSetup
        setup.onChanged = { changed() }
    }

    /** Reconciles now and on each tick. */
    fun start() {
        worker.scheduleWithFixedDelay(::reconcile, 0, timing.tickMillis, TimeUnit.MILLISECONDS)
    }

    /** Asks for one reconcile soon, however often it is called meanwhile. */
    fun poke() {
        if (queued.compareAndSet(false, true)) worker.execute { queued.set(false); reconcile() }
    }

    /**
     * Closes the USB session before a CarPlay bring-up calls the iPhone over Bluetooth.
     *
     * The iPhone refuses that call while a USB session is open.
     * Nothing starts again until [called] or [GpsTiming.operationMillis]; then the chosen method goes in force.
     */
    fun connected() {
        callEnds = clock() + timing.operationMillis
        connecting = true
        if (!flows.usb.running) return
        val operation = synchronized(flows.lock) { ops.begin(OperationKind.APPLY, flows.generation, null) } ?: return
        val closed = CountDownLatch(1)
        ops.run(operation) {
            try {
                flows.stopUsb(operation)
                flows.resumeArmed = true
            } finally {
                closed.countDown()
            }
        }
        closed.await(timing.shutdownMillis, TimeUnit.MILLISECONDS)
    }

    /** The bring-up's call to the iPhone ended, answered or failed, so waiting work goes on. */
    fun called() {
        callEnds = 0
        poke()
    }

    override fun usbSetup(): UsbSetupView = flows.setup.view()

    /** Only saves the method; the next connection puts it in force, and the page marks a reconnect as due. */
    override fun selectMethod(method: GpsMethod, generation: Long): CommandOutcome {
        synchronized(flows.lock) {
            if (generation != flows.generation) return CommandOutcome.STALE
            if (method == flows.selected) return CommandOutcome.NO_CHANGE
            flows.selected = method
            flows.generation++
            flows.store.save(mapOf("gps.method" to method.key))
        }
        log("GPS: method ${method.key} chosen; in force from the next connection")
        poke()
        return CommandOutcome.ACCEPTED
    }

    override fun setEnabled(enabled: Boolean): CommandOutcome {
        synchronized(flows.lock) {
            if (ops.current != null) return CommandOutcome.BUSY
            if (enabled == flows.enabled) return CommandOutcome.NO_CHANGE
        }
        if (enabled && flows.applied == GpsMethod.USB) return enableUsb()
        val operation = synchronized(flows.lock) {
            flows.enabled = enabled
            flows.reason = null
            flows.store.save(mapOf("gps.enabled" to enabled.toString()))
            if (!enabled && flows.usb.running) ops.begin(OperationKind.DISABLE, flows.generation, null) else null
        }
        log("GPS: simulation ${if (enabled) "on" else "off"}")
        if (operation != null) ops.run(operation) { flows.stopUsb(operation) } else poke()
        return CommandOutcome.ACCEPTED
    }

    // Enabling USB with no prepared iPhone opens the wizard at once.
    // Otherwise the iPhone is checked, and the wizard opens unless it is ready.
    // Nothing is saved until the wizard's final Enable.
    private fun enableUsb(): CommandOutcome {
        if (flows.store.current().usbDevice == null) {
            return flows.setup.open(SetupIntent.ENABLE).let { if (it == CommandOutcome.ACCEPTED) CommandOutcome.SETUP_OPENED else it }
        }
        val operation = synchronized(flows.lock) { ops.begin(OperationKind.ENABLE, flows.generation, GpsMethod.USB) }
            ?: return CommandOutcome.BUSY
        ops.run(operation) {
            when (val ready = flows.setup.readiness()) {
                is UsbReadiness.NotReady -> flows.setup.open(SetupIntent.ENABLE)
                is UsbReadiness.Ready -> {
                    saveEnabled()
                    flows.enableUsb(operation, ready.device)
                }
            }
        }
        return CommandOutcome.ACCEPTED
    }

    override fun openUsbSetup(intent: SetupIntent): CommandOutcome {
        if (ops.current != null) return CommandOutcome.BUSY
        return flows.setup.open(intent)
    }

    override fun usbSetupAction(operationId: Long, action: SetupAction, step: SetupStep?): CommandOutcome =
        flows.setup.act(operationId, action, step)

    /**
     * Saves the prepared iPhone when the wizard finishes with ENABLE or DONE.
     *
     * ENABLE also saves the switch on and USB chosen. It starts USB now when USB is in force, else the next connection does.
     */
    private fun finishSetup(operationId: Long, device: UsbDevice, enable: Boolean): CommandOutcome {
        flows.store.save(mapOf("gps.usb.device" to device.udid))
        synchronized(flows.lock) { flows.reason = null }
        if (!enable) return CommandOutcome.ACCEPTED.also { poke() }
        val operation = synchronized(flows.lock) {
            if (flows.selected != GpsMethod.USB) {
                flows.selected = GpsMethod.USB
                flows.generation++
                flows.store.save(mapOf("gps.method" to "usb"))
            }
            if (flows.applied == GpsMethod.USB) ops.begin(OperationKind.ENABLE, flows.generation, GpsMethod.USB) ?: return CommandOutcome.BUSY
            else null
        }
        saveEnabled()
        log("GPS: USB setup finished with Enable USB GPS (wizard operation $operationId)")
        if (operation != null) ops.run(operation) { flows.enableUsb(operation, device) } else poke()
        return CommandOutcome.ACCEPTED
    }

    private fun saveEnabled() = synchronized(flows.lock) {
        flows.enabled = true
        flows.store.save(mapOf("gps.enabled" to "true"))
    }

    /** Runs on the coordinator's thread, never during an operation or a bring-up's call. */
    private fun reconcile() {
        if (ops.current != null || clock() < callEnds) return
        val (selected, applied, enabled) = synchronized(flows.lock) { Triple(flows.selected, flows.applied, flows.enabled) }
        if (connecting) {
            connecting = false
            if (selected != applied) return begin(OperationKind.APPLY) { flows.switchMethod(it, applied) }
        }
        // With the switch off nothing sends, so a chosen method goes in force at once, with no reconnect.
        if (!enabled && selected != applied && !flows.carplay.running && !flows.usb.running) {
            synchronized(flows.lock) { flows.applied = selected }
            log("GPS: ${selected.key} in force at once, the simulation being off")
            return reconcile()
        }
        // USB never sends with CarPlay in force; CarPlay sends beside USB.
        if (applied == GpsMethod.CARPLAY && flows.usb.running) flows.usb.quiesce()
        if (applied == GpsMethod.USB && enabled && !flows.carplay.running) flows.startCarPlayBeside()
        if (!enabled && flows.carplay.running) flows.carplay.quiesce()
        val usbState = flows.usb.state()
        val wizardOpen = flows.setup.view().open
        // A wizard closed without its final Enable does not start USB on the next tick; the next arrival may.
        if (wizardWasOpen && !wizardOpen) flows.resumeArmed = false
        wizardWasOpen = wizardOpen
        if (usbState.device == null) flows.resumeArmed = true
        // A session lost by itself (its link dropped, the cable still in) starts again once, as an arrival would.
        val usbRunning = flows.usb.running
        if (usbWasRunning && !usbRunning && applied == GpsMethod.USB && enabled) flows.resumeArmed = true
        usbWasRunning = usbRunning
        when {
            applied == GpsMethod.USB && enabled && !flows.usb.running && !wizardOpen -> resumeUsb(usbState)
            applied == GpsMethod.CARPLAY && enabled && !flows.carplay.running -> flows.startSelected(wizardBounds = true)
            !enabled && flows.channel(applied).running -> flows.channel(applied).quiesce()
        }
        keepNotices(applied, enabled)
        // Tell the page only of a change, not of every tick.
        val now = output()
        if (now != lastOutput) changed()
        lastOutput = now
    }

    private fun resumeUsb(state: ChannelState) {
        if (state.device == null) {
            // Prefer the channel's own reason: a silent usbmux is not a missing cable.
            synchronized(flows.lock) { flows.reason = state.reason ?: GpsReason.USB_NOT_CONNECTED }
            return
        }
        // An Enable that waited for the car's position starts once the user places the car, armed or not.
        val placedSince = flows.reason == GpsReason.NO_POSITION && flows.hasPosition()
        if (!flows.resumeArmed && !placedSince) return
        flows.resumeArmed = false
        begin(OperationKind.RESUME) { flows.resume(it) }
    }

    private fun begin(kind: OperationKind, body: (GpsOperation) -> Unit) {
        val operation = synchronized(flows.lock) { ops.begin(kind, flows.generation, null) } ?: return
        ops.run(operation) { body(operation) }
    }

    // A pending reconnect shows as the settings' own mark (UiSettings' reconnect pending), not as a notice.
    private fun keepNotices(applied: GpsMethod, enabled: Boolean) {
        val waiting = applied == GpsMethod.USB && enabled && !flows.usb.running
        notices.keep(NoticeCode.USB_UNAVAILABLE, NoticeTone.WARN, waiting && flows.reason == GpsReason.USB_NOT_CONNECTED)
        notices.keep(NoticeCode.USB_DRIVER_OFF, NoticeTone.WARN, waiting && flows.reason == GpsReason.USB_DRIVER_OFF)
    }

    /** Whether the car may drive; with USB in force but no cable it stands still. */
    fun carLive(): Boolean = synchronized(flows.lock) {
        flows.enabled && (flows.applied == GpsMethod.CARPLAY || flows.usb.running)
    }

    /** Whether a track may drive the car; tracks play over USB only. */
    fun trackLive(): Boolean = synchronized(flows.lock) {
        flows.enabled && flows.applied == GpsMethod.USB && flows.usb.running
    }

    /** Shows a notice from another part of the app, such as track playback. */
    fun showNotice(code: NoticeCode, tone: NoticeTone, args: Map<String, String> = emptyMap()) {
        notices.show(code, tone, args)
        changed()
    }

    fun dropNotice(code: NoticeCode) {
        notices.drop(code)
        changed()
    }

    /** True while an operation runs: the switch waits and the car stands still. */
    val holding: Boolean get() = ops.current != null

    /** The method in force, without the lock: the settings' reconnect mark reads it inside saves made under the lock. */
    val appliedMethod: GpsMethod get() = flows.applied

    override fun output(): GpsOutput = synchronized(flows.lock) { GpsOutputs.of(flows, ops.current, notices.current()) }

    /** Stops a USB simulation as an explicit stop does, within [GpsTiming.shutdownMillis]; the switch stays saved. */
    fun close() {
        val stopping = Thread({
            runCatching {
                flows.carplay.quiesce()
                if (flows.usb.running) {
                    val operation = synchronized(flows.lock) { ops.begin(OperationKind.SHUTDOWN, flows.generation, null) }
                    if (operation != null) flows.stopUsb(operation)
                }
            }.onFailure { log("GPS: closing failed: $it") }
        }, "gps-close").apply { isDaemon = true; start() }
        stopping.join(timing.shutdownMillis)
        if (stopping.isAlive) log("GPS: the USB simulation's end did not finish in ${timing.shutdownMillis} ms")
        worker.shutdownNow()
    }

    private companion object {
        fun daemonThread(name: String): ScheduledExecutorService =
            Executors.newSingleThreadScheduledExecutor { Thread(it, name).apply { isDaemon = true } }
    }
}
