package io.github.numberonebot.chairplay.gps

import io.github.numberonebot.chairplay.drive.GpsSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** GpsCoordinator: a chosen method is saved and goes in force with the next CarPlay connection. */
class GpsSwitchTest {
    private val usbOn = GpsSettings(enabled = true, method = GpsMethod.USB, usbDevice = "UDID-1")
    private val attached = ChannelState(null, device = UsbDeviceView("r", "iPhone"))

    private fun runningUsb() = GpsHarness(usbOn).apply {
        usb.state = attached
        reconcile()
        assertTrue(usb.running)
        calls.clear()
    }

    @Test
    fun `choosing a method only saves it`() {
        val h = runningUsb()

        assertEquals(CommandOutcome.ACCEPTED, h.gps.selectMethod(GpsMethod.CARPLAY, h.output().generation))
        h.idle()

        assertEquals(listOf("save gps.method=carplay"), h.calls)
        val out = h.output()
        assertEquals(GpsMethod.CARPLAY, out.selected)
        assertEquals(GpsMethod.USB, out.applied)
        assertTrue(h.usb.running)
        assertNull(out.operation)
    }

    // At the connection the old USB stops as an explicit stop does, then CarPlay starts; the car stays.
    @Test
    fun `the next connection stops the old method and starts the chosen one`() {
        val h = runningUsb()
        h.gps.selectMethod(GpsMethod.CARPLAY, h.output().generation)
        h.idle()
        h.calls.clear()

        h.gps.connected()
        h.gps.called()
        h.idle()

        assertEquals(listOf("usb.quiesce", "usb.release", "usb.quiesce", "carplay.start 40.7,-74.0"), h.calls)
        val out = h.output()
        assertEquals(GpsMethod.CARPLAY, out.applied)
        assertEquals(emptyList<GpsNotice>(), out.notices)
        assertEquals(0, h.hold.held)
    }

    // An open USB session makes the iPhone refuse the Bluetooth call, so it closes before connected() returns.
    // Nothing starts while the call lasts, and the saved simulation resumes once the iPhone answers.
    @Test
    fun `a connection closes the USB session before the call and resumes it once the iPhone answered`() {
        val h = runningUsb()

        h.gps.connected()

        assertEquals(listOf("usb.quiesce", "usb.release"), h.calls)
        assertFalse(h.usb.running)
        h.reconcile()
        assertFalse(h.usb.running)
        h.gps.called()
        h.idle()
        assertEquals(listOf("usb.quiesce", "usb.release", "setup.readiness", "usb.start 40.7,-74.0 UDID-1"), h.calls)
        assertTrue(h.usb.running)
        assertTrue(h.store.current().enabled)
    }

    // A call whose end is never reported (Disconnect meanwhile) holds USB no longer than an operation may last.
    @Test
    fun `a call never reported over holds USB only until the operation deadline`() {
        val h = runningUsb()

        h.gps.connected()
        h.now += GpsTiming().operationMillis + 1
        h.reconcile()

        assertTrue(h.usb.running)
    }

    // The same method again is no change; a page that saw an older generation is refused.
    @Test
    fun `the same method again is no change, and a stale generation is refused`() {
        val h = GpsHarness()
        val seen = h.output().generation

        assertEquals(CommandOutcome.NO_CHANGE, h.gps.selectMethod(GpsMethod.CARPLAY, seen))
        assertEquals(CommandOutcome.ACCEPTED, h.gps.selectMethod(GpsMethod.USB, seen))
        assertEquals(CommandOutcome.STALE, h.gps.selectMethod(GpsMethod.CARPLAY, seen))
        assertEquals(listOf("save gps.method=usb"), h.calls)
    }

    // With the simulation off nothing sends, so a chosen method goes in force at once, with no reconnect.
    @Test
    fun `a method chosen with the simulation off is in force at once and starts nothing`() {
        val h = GpsHarness(GpsSettings(enabled = false))

        h.gps.selectMethod(GpsMethod.USB, h.output().generation)
        h.idle()

        assertEquals(GpsMethod.USB, h.output().applied)
        assertFalse(h.calls.any { it.contains(".start") || it.contains("release") })
    }

    // While USB stops only the switch waits; the hold lasts as long as the operation.
    // USB's simulation carries no course; CarPlay sends the same place beside it, so the map's arrow turns.
    @Test
    fun `with USB in force CarPlay sends beside it, and both stop when the GPS goes off`() {
        val h = runningUsb()
        assertTrue(h.carplay.running)

        h.gps.setEnabled(false)
        h.idle()
        h.reconcile()

        assertFalse(h.usb.running)
        assertFalse(h.carplay.running)
    }

    @Test
    fun `CarPlay sends beside USB only in a session that identified with the GPS`() {
        val h = GpsHarness(usbOn)
        h.carplay.state = ChannelState(GpsReason.CARPLAY_RECONNECT_NEEDED, sessionGps = false)
        h.usb.state = attached
        h.reconcile()

        assertTrue(h.usb.running)
        assertFalse(h.carplay.running)
    }

    @Test
    fun `turning off while an operation runs is busy, and the car is held meanwhile`() {
        val h = runningUsb()
        val inside = java.util.concurrent.CountDownLatch(1)
        val letGo = java.util.concurrent.CountDownLatch(1)
        h.usb.onQuiesce = { inside.countDown(); letGo.await() }

        h.gps.setEnabled(false)
        inside.await()
        assertEquals(1, h.hold.held)
        assertEquals(OperationKind.DISABLE, h.output().operation?.kind)
        assertEquals(CommandOutcome.BUSY, h.gps.setEnabled(true))
        letGo.countDown()
        h.idle()
        assertEquals(0, h.hold.held)
        assertNull(h.output().operation)
    }

    // An operation whose body hangs ends at its deadline.
    @Test
    fun `an operation that hangs ends at its deadline`() {
        val h = GpsHarness(usbOn, timing = GpsTiming(tickMillis = 60_000, operationMillis = 200)).apply {
            usb.state = attached
            reconcile()
        }
        val letGo = java.util.concurrent.CountDownLatch(1)
        h.usb.onQuiesce = { letGo.await() }

        h.gps.setEnabled(false)
        Thread.sleep(600)

        assertNull(h.output().operation)
        assertEquals(0, h.hold.held)
        assertFalse(h.store.current().enabled)
        letGo.countDown()
        h.idle()
    }
}
