package io.github.numberonebot.chairplay.carplay

/**
 * Back's last press sent to the iPhone (CarPlayControl, whatever sent it), for the request for the car's screen it brings
 * on CarPlay's home screen: one within 300 ms of a Back is Back's, not the car button's (owner, 2026-12-13).
 */
internal object CarBack {
    // The iPhone asked 70 to 146 ms after a Back in 15 presses (owner's test, 2026-12-13); 300 ms by his word.
    private const val WINDOW_NANOS = 300_000_000L

    @Volatile
    private var pressedAt: Long? = null

    fun pressed(now: Long = System.nanoTime()) {
        pressedAt = now
    }

    /** Whether a Back went to the iPhone within the window. */
    fun justPressed(now: Long = System.nanoTime()): Boolean = pressedAt?.let { now - it < WINDOW_NANOS } ?: false

    /** For the log: milliseconds since the last Back, null with none yet. */
    fun sinceMillis(now: Long = System.nanoTime()): Long? = pressedAt?.let { (now - it) / 1_000_000 }
}
