package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.data.Call
import io.github.numberonebot.chairplay.data.CallDirection
import io.github.numberonebot.chairplay.data.CallStatus
import io.github.numberonebot.chairplay.data.DisconnectReason
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * CallNotices: one Windows notification per incoming call, kept in the notification center as its record.
 *
 * It pops up while the call rings and the CarPlay window is not in front.
 * Answering, missing or declining the call replaces it without a pop-up. An outgoing call gets none.
 */
class CallNoticesTest {
    private val shown = mutableListOf<CallNotice>()
    private var inFront = false
    private var frontOnCall = false
    private val notices = CallNotices(show = { shown += it }, inFront = { inFront }, frontOnCall = { frontOnCall })

    // The window coming forward shows CarPlay's own call screen, so no pop-up beside it.
    @Test fun `with Bring to front on a call a ringing call goes to the notification center without popping up`() {
        frontOnCall = true
        notices.calls(listOf(call(CallStatus.RINGING)))
        assertEquals(listOf(Triple("a", CallNotice.Kind.INCOMING, false)), kinds())
    }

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

    // Answer and Decline only where nothing else offers them: on the ringing call's pop-up, never on a record.
    @Test fun `only the ringing call's pop-up has the call buttons`() {
        notices.calls(listOf(call(CallStatus.RINGING)))
        notices.calls(listOf(call(CallStatus.ACTIVE)))
        inFront = true
        notices.calls(listOf(call(CallStatus.RINGING).copy(id = "b")))
        assertEquals(listOf(true, false, false), shown.map { it.buttons })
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

    // For an unknown caller the iPhone spells out the number as the name: show the number once.
    @Test fun `a name that is the number spelled out is the number, not a name`() {
        notices.calls(listOf(Call("a", remoteId = "+380732437234", displayName = "+380 (73) 243 72 34", status = CallStatus.RINGING)))
        assertEquals(null, shown.last().name)
        assertEquals("+380 (73) 243 72 34", shown.last().number)
    }

    // An app's call (Slack) carries the app's CallKit handle where the number goes: no number to show.
    @Test fun `an app's call shows its caller's name without the app's handle`() {
        val handle = "callkit|U9BAQQ3HA|D06PEJ70GJ0|T9BB9KHHQ|D06PEJ70GJ0"
        notices.calls(listOf(Call("a", remoteId = handle, displayName = "Kostiantyn", status = CallStatus.RINGING)))
        assertEquals("Kostiantyn", shown.last().name)
        assertEquals(null, shown.last().number)
    }

    // A session gone takes its calls along: one still ringing is missed.
    @Test fun `a call ringing as the session goes is missed`() {
        notices.calls(listOf(call(CallStatus.RINGING)))
        notices.cleared()
        assertEquals(CallNotice.Kind.MISSED, shown.last().kind)
    }
}
