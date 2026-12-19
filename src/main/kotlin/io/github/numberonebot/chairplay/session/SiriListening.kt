package io.github.numberonebot.chairplay.session

import java.util.concurrent.atomic.AtomicReference

/**
 * Whether Siri listens, for the controls window's Siri key. Each modesChanged holds every app state, Siri's
 * (appStateID 1) with its speechMode: 1 as it opens and speaks, 2 while it listens, -1 once closed (owner's session,
 * 2026-12-19). The end of the session that set it, which then never closes it, stops the listening. [onChanged] hears
 * each change, on the session's thread.
 */
internal class SiriListening {
    @Volatile
    var onChanged: (Boolean) -> Unit = {}

    private val listeningSession = AtomicReference<Any?>()

    val listening: Boolean get() = listeningSession.get() != null

    fun onCommand(session: Any, type: String, params: Map<String, Any?>) {
        if (type != MODES_CHANGED) return
        val siri = (params["appStates"] as? List<*>)?.firstOrNull { (it as? Map<*, *>)?.get("appStateID").isNumber(SIRI) } as? Map<*, *>
        val now = siri?.get("speechMode").isNumber(LISTENING)
        val was = if (now) listeningSession.getAndSet(session) != null else listeningSession.getAndSet(null) != null
        if (was != now) onChanged(now)
    }

    fun onSessionEnded(session: Any) {
        if (listeningSession.compareAndSet(session, null)) onChanged(false)
    }

    private fun Any?.isNumber(value: Int) = (this as? Number)?.toInt() == value

    private companion object {
        const val MODES_CHANGED = "modesChanged"
        const val SIRI = 1
        const val LISTENING = 2
    }
}
