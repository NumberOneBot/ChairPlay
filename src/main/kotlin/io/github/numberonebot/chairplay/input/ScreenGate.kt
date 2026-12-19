package io.github.numberonebot.chairplay.input

import java.util.concurrent.atomic.AtomicReference

/**
 * Puts bindings in force, cutting a game's profile down while the cab's screen shows no CarPlay.
 *
 * A game's profile then keeps only the keys that can bring CarPlay back:
 *  - car's own screen shown: only Car screen and Siri;
 *  - screen dark, car off, or app not in front: none.
 * The user's own profile, or held.screen.lock off, keeps every key.
 * Siri and calls show CarPlay on the car's screen, so every key acts while they last.
 */
class ScreenGate(private val bindings: AtomicReference<ControlsConfig>) {
    private var full = bindings.get()
    private var kept: Set<ControlAction>? = null

    /** New bindings: a game's profile taken or dropped, or the Input page's save. */
    @Synchronized fun set(config: ControlsConfig) {
        full = config
        publish()
    }

    /** Whether the game's profile is cut to fewer keys now; the Input page shows a lock then. */
    val limited: Boolean @Synchronized get() = kept != null && full.fromGame && full.screenLock

    /** Tells what the cab's screen shows: nothing ([off]), the car's own picture ([car]), or CarPlay; true when [limited] changed. */
    @Synchronized fun screen(off: Boolean, car: Boolean): Boolean {
        val now = when {
            off -> emptySet()
            car -> PHONE_KEYS
            else -> null
        }
        if (now == kept) return false
        val was = limited
        kept = now
        publish()
        return limited != was
    }

    private fun publish() {
        val keys = kept
        bindings.set(if (keys != null && limited) full.only(keys) else full)
    }

    private companion object {
        val PHONE_KEYS = setOf(ControlAction.CAR_SCREEN, ControlAction.SIRI)
    }
}
