package io.github.numberonebot.chairplay.input

import java.util.concurrent.atomic.AtomicReference

/**
 * The bindings in force: another app's profile keeps to the keys that bring CarPlay back while the cab's screen shows
 * none (owner, 2026-12-16): the car-screen and Siri keys on the car's own screen, none on a dark one, the car switched
 * off, or while the app's window is not in front (owner, 2026-12-17). A profile of the user's own, or held.screen.lock off, keeps them all. Siri and calls show CarPlay on the car's
 * screen, and every key acts while they last.
 */
class ScreenGate(private val bindings: AtomicReference<ControlsConfig>) {
    private var full = bindings.get()
    private var kept: Set<ControlAction>? = null

    /** New bindings: a profile held or let go, or the Input page's save. */
    @Synchronized fun set(config: ControlsConfig) {
        full = config
        apply()
    }

    /** Whether the held profile is kept to fewer keys now: the Input page's lock (owner, 2026-12-17). */
    val limited: Boolean @Synchronized get() = kept != null && full.held && full.screenLock

    /** What the cab's screen shows now: nothing ([off]), the car's own picture ([car]), or else CarPlay; true when [limited] changed. */
    @Synchronized fun screen(off: Boolean, car: Boolean): Boolean {
        val now = when {
            off -> emptySet()
            car -> CARPLAY_KEYS
            else -> null
        }
        if (now == kept) return false
        val was = limited
        kept = now
        apply()
        return limited != was
    }

    private fun apply() = bindings.set(kept?.takeIf { limited }?.let(full::only) ?: full)

    private companion object {
        val CARPLAY_KEYS = setOf(ControlAction.CAR_SCREEN, ControlAction.SIRI)
    }
}
