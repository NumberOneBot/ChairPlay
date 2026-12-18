package io.github.numberonebot.chairplay.media

/**
 * When a window going to the system tray hides (owner, 2026-12-19): [MS] after it was minimized, so Windows plays its
 * minimize to the taskbar first, as hidden at once the window vanished without it. A window back from minimized by
 * then stays. On the window's GL thread.
 */
internal class TrayHide(private val clock: () -> Long = System::currentTimeMillis) {
    private var at = 0L

    fun arm() { at = clock() + MS }

    fun cancel() { at = 0L }

    /** Whether to hide the window now, once: the time has come and it is still [minimized]. */
    fun due(minimized: Boolean): Boolean {
        if (at == 0L || clock() < at) return false
        at = 0L
        return minimized
    }

    companion object {
        /** About Windows' minimize animation. */
        const val MS = 250L
    }
}
