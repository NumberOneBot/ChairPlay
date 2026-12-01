package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.data.Call
import io.github.numberonebot.chairplay.data.CallDirection
import io.github.numberonebot.chairplay.data.CallStatus
import io.github.numberonebot.chairplay.data.DisconnectReason
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * CallNotices: each incoming call one Windows notification, by the call's own tag, kept in the notification center as
 * the call's record: it pops up while the call rings with the CarPlay window not in front, and is replaced, without a
 * pop-up, as the call is answered, missed, or declined; an outgoing call has none (owner, 2026-12-01).
 */
class CallNoticesTest {
    private val shown = mutableListOf<CallNotice>()
    private var inFront = false
    private val notices = CallNotices(show = { shown += it }, inFront = { inFront })

    private fun call(status: CallStatus, direction: CallDirection? = CallDirection.INCOMING, reason: DisconnectReason? = null) =
        Call("a", remoteId = "+380501234567", displayName = "Anna", status = status, direction = direction, disconnectReason = reason)

    private fun kinds() = shown.map { Triple(it.tag, it.kind, it.popup) }

    @Test fun `a call ringing with the window behind pops up, and answered it is replaced quietly`() {
        notices.calls(listOf(call(CallStatus.RINGING)))
        notices.calls(listOf(call(CallStatus.RINGING)))
        notices.calls(listOf(call(CallStatus.ACTIVE)))
        notices.calls(emptyList())
        assertEquals(listOf(Triple("a", CallNotice.Kind.INCOMING, true), Triple("a", CallNotice.Kind.ANSWERED, false)), kinds())
    }

    @Test fun `with the window in front a ringing call goes to the notification center without popping up`() {
        inFront = true
        notices.calls(listOf(call(CallStatus.RINGING)))
        assertEquals(listOf(Triple("a", CallNotice.Kind.INCOMING, false)), kinds())
    }

    @Test fun `a call that stops ringing unanswered is missed`() {
        notices.calls(listOf(call(CallStatus.RINGING)))
        notices.calls(emptyList())
        assertEquals(CallNotice.Kind.MISSED, shown.last().kind)
        assertEquals("Anna", shown.last().name)
    }

    @Test fun `a call declined while it rings is declined`() {
        notices.calls(listOf(call(CallStatus.RINGING)))
        notices.calls(listOf(call(CallStatus.DISCONNECTED, reason = DisconnectReason.DECLINED)))
        assertEquals(Triple("a", CallNotice.Kind.DECLINED, false), kinds().last())
    }

    @Test fun `an outgoing call has no notification`() {
        notices.calls(listOf(call(CallStatus.RINGING, CallDirection.OUTGOING)))
        notices.calls(listOf(call(CallStatus.ACTIVE, CallDirection.OUTGOING)))
        notices.calls(emptyList())
        assertEquals(emptyList<CallNotice>(), shown)
    }

    // A session gone takes its calls along: one still ringing is missed.
    @Test fun `a call ringing as the session goes is missed`() {
        notices.calls(listOf(call(CallStatus.RINGING)))
        notices.cleared()
        assertEquals(CallNotice.Kind.MISSED, shown.last().kind)
    }
}
