package io.github.numberonebot.chairplay.bridge

/**
 * A brightness for the game screens that an app asks ChairPlay to take, once per change of [seq].
 * ChairPlay raises it to its minimum.
 */
data class GameBrightnessSet(val percent: Int, val seq: Int) {
    companion object {
        /** A value given; 0 means none. */
        val RANGE = 1..100
    }
}

/**
 * The brightness ChairPlay draws the game screens' picture at; 100 % with no app sending.
 *
 * An app sets it through [given] as it connects and as its own control moves.
 * While an app sends, the bindings [step] it 5 % at a time down to [min] (bridge.brightness.min).
 * Each value taken goes to [status], for the app to keep.
 * [look] is told once per change; true (show the pill) for a step or an app's value after its first.
 * Safe from any thread.
 */
class GameBrightness(
    private val status: (Int) -> Unit, private val look: (Boolean) -> Unit = {}, private val min: () -> Int = { MIN },
    /** Takes the steps meant for an app's own screen, whose brightness the app keeps. */
    val stepApp: (Int) -> Unit = {},
) {
    @Volatile var percent = FULL
        private set
    private var seq: Int? = null
    /** Whether an app sends a brightness now. */
    @Volatile var app = false
        private set

    /** The latest fresh record's brightness; [sending] false (no app) goes back to full. */
    @Synchronized fun given(set: GameBrightnessSet?, sending: Boolean = set != null) {
        app = sending
        if (!sending) {
            seq = null
            if (change(FULL)) look(false)
        } else if (set != null && set.seq != seq) {
            val later = seq != null  // the app's own control moved, not its first value: shown like a step
            seq = set.seq
            if (change(set.percent.coerceIn(min()..FULL)) || later) look(later)
        }
    }

    /** Steps 5 % at a time (below 0 darker); only while an app sends. */
    @Synchronized fun step(steps: Int) {
        if (!app || steps == 0) return
        change((percent + steps * STEP).coerceIn(min()..FULL))
        look(true)
    }

    /** Sets [value] and tells [status] if it is new; returns whether it was. */
    private fun change(value: Int): Boolean {
        if (value == percent) return false
        percent = value
        status(value)
        return true
    }

    companion object {
        const val FULL = 100
        const val STEP = 5
        /** bridge.brightness.min's default. */
        const val MIN = 30
    }
}
