package io.github.numberonebot.chairplay.media

/**
 * Which of the app's windows, [main] and [others] (the AltScreen, the controls), wait in the system tray while [enabled]
 * (window.tray): each minimized goes there alone (owner, 2026-12-19). A click on the icon brings back all that wait
 * there, or takes each window [shown] (not hidden by its close button) there when none does. [move] hides a window
 * into the tray (true) or brings it back (false).
 */
internal class TrayWindows<W>(
    private val main: W,
    private val others: List<W>,
    private val shown: (W) -> Boolean,
    private val move: (W, Boolean) -> Unit,
) {
    private val waiting = LinkedHashSet<W>()

    /** Turned off, it brings back what waits in the area. */
    @Volatile
    var enabled = false
        set(value) = synchronized(this) {
            field = value
            if (!value) bringBack()
        }

    /** [window] was minimized: by its button, [main] as it started, or by [move] hiding it, heard once more. */
    @Synchronized
    fun minimized(window: W) {
        if (!enabled || window in waiting) return
        waiting += window
        move(window, true)
    }

    /** The window came back from minimized, by [move] or another way (a call, the AltScreen's trigger). */
    @Synchronized
    fun restored(window: W) {
        waiting -= window
    }

    @Synchronized
    fun clicked() {
        if (!enabled) return
        if (waiting.isEmpty()) (listOf(main) + others.filter(shown)).forEach(::minimized) else bringBack()
    }

    /** Brings back all that waits in the tray, before the tray menu's item shows a window; none waiting moves nothing. */
    @Synchronized
    fun restore() = bringBack()

    // The main window last: the window brought back last takes the focus.
    private fun bringBack() {
        val back = waiting.sortedBy { it == main }
        waiting.clear()
        back.forEach { move(it, false) }
    }
}
