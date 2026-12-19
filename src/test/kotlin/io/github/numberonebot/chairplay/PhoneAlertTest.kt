package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.data.Call
import io.github.numberonebot.chairplay.data.CallDirection
import io.github.numberonebot.chairplay.data.CallStatus
import io.github.numberonebot.chairplay.config.WindowBehavior
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Properties

class PhoneAlertTest {
    private val flashes = mutableListOf<Boolean>()
    private var forwards = 0
    private var front = false
    private var frontOnNotification = false
    private var flashOnNotification = false
    private val timers = mutableListOf<() -> Unit>()
    private val alert = PhoneAlert(flash = { flashes += it }, bringForward = { forwards++ }, behavior = ::behavior, afterNoticeFlash = { timers += it })

    private fun behavior() = WindowBehavior(Properties().apply {
        setProperty("window.front.on.call", front.toString())
        setProperty("window.front.on.notification", frontOnNotification.toString())
        setProperty("window.flash.on.notification", flashOnNotification.toString())
    })

    // Notification flashes are off by default; bringing the window forward has its own switch.
    @Test fun `an iPhone notification flashes nothing by default and its switch brings the window forward`() {
        alert.noticed()
        assertEquals(emptyList<Boolean>(), flashes)
        frontOnNotification = true
        alert.noticed()
        assertEquals(1, forwards)
    }

    // With the switch on, a notification flashes the button for a few seconds only.
    @Test fun `with its switch on a notification flashes the button until its time is up`() {
        flashOnNotification = true
        alert.noticed()
        assertEquals(listOf(true), flashes)
        assertEquals(0, forwards)
        timers.single()()
        assertEquals(listOf(true, false), flashes)
    }

    // Each notification gets its whole time: the previous one's timer stops nothing.
    @Test fun `a second notification keeps the flash to its own time`() {
        flashOnNotification = true
        alert.noticed()
        alert.noticed()
        timers[0]()
        assertEquals(false, false in flashes)
        timers[1]()
        assertEquals(false, flashes.last())
    }

    // A call ringing as a notification's time ends keeps flashing until the ring stops.
    @Test fun `a notification's time ending leaves a ringing call's flash on`() {
        flashOnNotification = true
        alert.noticed()
        alert.calls(listOf(call("a", CallStatus.RINGING)))
        timers.single()()
        assertEquals(false, false in flashes)
        alert.calls(emptyList())
        assertEquals(false, flashes.last())
    }

    @Test fun `a notification during a duck flashes no second time`() {
        flashOnNotification = true
        alert.ducked(true)
        alert.noticed()
        assertEquals(listOf(true), flashes)
    }

    private fun call(id: String, status: CallStatus, direction: CallDirection? = CallDirection.INCOMING) =
        Call(id, status = status, direction = direction)

    // An incoming call flashes the taskbar button while it rings, once, and stops as it is answered.
    @Test fun `an incoming call flashes the button while it rings`() {
        alert.calls(listOf(call("a", CallStatus.RINGING)))
        alert.calls(listOf(call("a", CallStatus.RINGING)))
        alert.calls(listOf(call("a", CallStatus.ACTIVE)))
        assertEquals(listOf(true, false), flashes)
        assertEquals(0, forwards)
    }

    // A call the iPhone ends unanswered leaves the list, which stops the flash too.
    @Test fun `a call that ends unanswered stops the flash`() {
        alert.calls(listOf(call("a", CallStatus.RINGING, direction = null)))
        alert.calls(emptyList())
        assertEquals(listOf(true, false), flashes)
    }

    @Test fun `an outgoing call does not flash`() {
        alert.calls(listOf(call("a", CallStatus.RINGING, CallDirection.OUTGOING)))
        assertEquals(emptyList<Boolean>(), flashes)
    }

    // With the switch on, the window comes forward once as the call starts ringing; a waiting call rings too.
    @Test fun `the switch brings the window forward as a call starts ringing`() {
        front = true
        alert.calls(listOf(call("a", CallStatus.ACTIVE), call("b", CallStatus.RINGING)))
        alert.calls(listOf(call("a", CallStatus.ACTIVE), call("b", CallStatus.RINGING)))
        assertEquals(1, forwards)
        assertEquals(listOf(true), flashes)
    }

    // A navigation prompt ducks the music; the button flashes until the iPhone unducks.
    @Test fun `a duck flashes the button until the iPhone unducks`() {
        alert.ducked(true)
        alert.ducked(true)
        alert.ducked(false)
        assertEquals(listOf(true, false), flashes)
        assertEquals(0, forwards)
    }

    // No switch brings the window forward for a prompt: it would take the focus every few minutes.
    @Test fun `a duck never brings the window forward`() {
        front = true
        frontOnNotification = true
        alert.ducked(true)
        assertEquals(0, forwards)
    }

    // One flash for both: a prompt ending while a call rings, or the other way round, leaves the other's flash on.
    @Test fun `a duck ending while a call rings keeps the flash, and a call ending while ducked too`() {
        alert.calls(listOf(call("a", CallStatus.RINGING)))
        alert.ducked(true)
        alert.ducked(false)
        assertEquals(listOf(true), flashes)
        alert.ducked(true)
        alert.calls(emptyList())
        assertEquals(listOf(true), flashes)
        alert.ducked(false)
        assertEquals(listOf(true, false), flashes)
    }
}
