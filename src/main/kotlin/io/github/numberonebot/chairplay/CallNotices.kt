package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.data.Call
import io.github.numberonebot.chairplay.data.CallDirection
import io.github.numberonebot.chairplay.data.CallStatus
import io.github.numberonebot.chairplay.data.DisconnectReason

/**
 * One incoming call's Windows notification.
 * Notices with the same [tag] replace each other; [popup] false adds it to the notification center silently.
 */
data class CallNotice(val tag: String, val kind: Kind, val name: String?, val number: String?, val popup: Boolean) {
    enum class Kind { INCOMING, ANSWERED, MISSED, DECLINED }

    /** Answer and Decline buttons, only on a popped-up incoming call, when the CarPlay window shows no call screen. */
    val buttons: Boolean get() = popup && kind == Kind.INCOMING

    /** The notice's title and its lines, as Windows shows them. */
    fun texts(): List<String> {
        val title = when (kind) {
            Kind.INCOMING -> "Incoming call"
            Kind.ANSWERED -> "Answered call"
            Kind.MISSED -> "Missed call"
            Kind.DECLINED -> "Declined call"
        }
        return listOfNotNull(title, name ?: number ?: "Unknown caller", number?.takeIf { name != null })
    }
}

private val TALKING = setOf(CallStatus.ACTIVE, CallStatus.HELD)
private val ENDING = setOf(CallStatus.DISCONNECTED, CallStatus.DISCONNECTING)

/**
 * Keeps one notice per incoming call in Windows' notification center.
 *
 *  - Ringing: it pops up, unless the CarPlay window is in front ([inFront]) and shows the call itself.
 *  - Answered, missed or declined: it is replaced without a pop-up.
 * Outgoing calls get none. [show] receives each notice.
 */
class CallNotices(
    private val show: (CallNotice) -> Unit,
    private val inFront: () -> Boolean,
    // With "bring to front on a call", the window shows CarPlay's call screen, so no pop-up is needed.
    private val frontOnCall: () -> Boolean = { false },
) {
    private enum class Stage { RINGING, ANSWERED }

    private val stages = HashMap<String, Stage>()
    private val seen = HashMap<String, Call>()

    /** The iPhone's calls as they are now. */
    @Synchronized
    fun calls(now: List<Call>) {
        for (call in now) {
            if (call.direction == CallDirection.OUTGOING) continue
            val stage = stages[call.id]
            if (call.status !in ENDING) seen[call.id] = call
            when {
                stage == null && call.status == CallStatus.RINGING -> {
                    stages[call.id] = Stage.RINGING
                    val quiet = runCatching { inFront() || frontOnCall() }.getOrDefault(false)
                    show(notice(call, CallNotice.Kind.INCOMING, popup = !quiet))
                }
                stage == Stage.RINGING && call.status in TALKING -> {
                    stages[call.id] = Stage.ANSWERED
                    show(notice(call, CallNotice.Kind.ANSWERED, popup = false))
                }
            }
        }
        for (id in stages.keys.toList()) {
            val call = now.firstOrNull { it.id == id }
            if (call == null || call.status in ENDING) ended(id, call)
        }
    }

    /** The session ended, and its calls with it. */
    @Synchronized
    fun cleared() = stages.keys.toList().forEach { ended(it, null) }

    private fun ended(id: String, last: Call?) {
        val stage = stages.remove(id)
        val call = seen.remove(id) ?: last ?: return
        if (stage != Stage.RINGING) return
        val kind = if (last?.disconnectReason == DisconnectReason.DECLINED) CallNotice.Kind.DECLINED else CallNotice.Kind.MISSED
        show(notice(call, kind, popup = false))
    }

    private fun notice(call: Call, kind: CallNotice.Kind, popup: Boolean): CallNotice {
        val name = call.displayName?.takeIf(String::isNotBlank)
        // An app's call (Slack, WhatsApp) has the app's CallKit handle there, "callkit|U9BAQQ3HA|…": no number.
        val number = call.remoteId?.takeIf { it.isNotBlank() && !it.startsWith("callkit|") }
        // An unknown caller's name is the number as the iPhone spells it ("+380 (73) 243 72 34"); show it once.
        val digits = { text: String -> text.filter(Char::isDigit) }
        if (name != null && number != null && digits(name).isNotEmpty() && digits(name) == digits(number)) {
            return CallNotice(call.id, kind, null, name, popup)
        }
        return CallNotice(call.id, kind, name, number, popup)
    }
}
