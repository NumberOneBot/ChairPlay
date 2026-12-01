package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.data.Call
import io.github.numberonebot.chairplay.data.CallDirection
import io.github.numberonebot.chairplay.data.CallStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneAlertTest {
    private val flashes = mutableListOf<Boolean>()
    private var forwards = 0
    private var front = false
    private var frontOnNotification = false
    private val alert = PhoneAlert(
        flash = { flashes += it }, bringForward = { forwards++ }, frontOnCall = { front },
        frontOnNotification = { frontOnNotification },
    )

    // Siri speaking is an announced message: a notification, by its switch (owner, 2026-12-01).
    @Test fun `Siri speaking flashes, and the notification switch, brings the window forward`() {
        alert.speaking(true)
        alert.ducked(true)
        alert.speaking(false)
        assertEquals(listOf(true), flashes)
        alert.ducked(false)
        assertEquals(listOf(true, false), flashes)
        frontOnNotification = true
        alert.speaking(true)
        assertEquals(1, forwards)
    }

    // A notification's sound flashes the button while it plays; its own switch brings the window forward (owner, 2026-12-01).
    @Test fun `a notification flashes while its sound plays and its own switch brings the window forward`() {
        alert.notified(true)
        alert.notified(false)
        assertEquals(listOf(true, false), flashes)
        assertEquals(0, forwards)
        frontOnNotification = true
        alert.notified(true)
        assertEquals(1, forwards)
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

    // One the iPhone ends unanswered stops the flash too: it leaves the list.
    @Test fun `a call that ends unanswered stops the flash`() {
        alert.calls(listOf(call("a", CallStatus.RINGING, direction = null)))
        alert.calls(emptyList())
        assertEquals(listOf(true, false), flashes)
    }

    // Calling out is not something to be told of.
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

    // While the iPhone ducks the music to speak (a navigation prompt), the button flashes; unducked, it stops (owner, 2026-12-01).
    @Test fun `a duck flashes the button until the iPhone unducks`() {
        alert.ducked(true)
        alert.ducked(true)
        alert.ducked(false)
        assertEquals(listOf(true, false), flashes)
        assertEquals(0, forwards)
    }

    // A navigation prompt has no switch to bring the window forward: every few minutes it would take the focus (owner,
    // 2026-12-01). The other switches are not its either.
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
