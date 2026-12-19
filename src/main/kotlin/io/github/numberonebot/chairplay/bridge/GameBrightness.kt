package io.github.numberonebot.chairplay.bridge

/**
 * A brightness for the game screens an app gives ChairPlay to take, [percent] once per change of [seq]; ChairPlay
 * raises it to its minimum.
 */
data class GameBrightnessSet(val percent: Int, val seq: Int) {
    companion object {
        /** A value given: 0 is none. */
        val RANGE = 1..100
    }
}

/**
 * The brightness ChairPlay draws the game screens' picture at (owner, 2026-12-12): an app sets it ([given], once per
 * change of its sequence, as it connects and as its own control moves), the bindings [step] it 5 % at a time down to
 * [min] (bridge.brightness.min) while an app sends, and ChairPlay holds it, telling [status] each value it takes for
 * the app to keep. No app: 100 %. [look] hears once that the picture is to be drawn at [percent]: true for a step, or
 * an app's value after its first, shown with the pill. Safe from any thread.
 */
class GameBrightness(private val status: (Int) -> Unit, private val look: (Boolean) -> Unit = {}, private val min: () -> Int = { MIN }) {
    @Volatile var percent = FULL
        private set
    private var seq: Int? = null
    private var app = false

    /** The latest fresh record's brightness, [sending] whether an app sends at all; none sending goes back to full. */
    @Synchronized fun given(set: GameBrightnessSet?, sending: Boolean = set != null) {
        app = sending
        if (!sending) {
            seq = null
            if (take(FULL)) look(false)
        } else if (set != null && set.seq != seq) {
            val later = seq != null  // the app's own control moved, not its first value: shown as a step is
            seq = set.seq
            if (take(set.percent.coerceIn(min()..FULL)) || later) look(later)
        }
    }

    /** [steps] of 5 % (below 0 darker), while an app sends. */
    @Synchronized fun step(steps: Int) {
        if (!app || steps == 0) return
        take((percent + steps * STEP).coerceIn(min()..FULL))
        look(true)
    }

    /** Whether [value] is new: then taken and told to [status]. */
    private fun take(value: Int): Boolean {
        if (value == percent) return false
        percent = value
        status(value)
        return true
    }

    companion object {
        const val FULL = 100
        const val STEP = 5
        /** bridge.brightness.min's default. */
        const val MIN = 50
    }
}
