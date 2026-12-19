package io.github.numberonebot.chairplay.carplay

/**
 * Back's last press sent to the iPhone (CarPlayControl, whatever sent it).
 *
 * On CarPlay's home screen a Back brings a request for the car's screen. One within 300 ms of a Back is Back's,
 * not the car button's.
 */
internal object CarBack {
    // The iPhone asks 70 to 146 ms after a Back (15 presses measured); 300 ms leaves a margin.
    private const val WINDOW_NANOS = 300_000_000L

    @Volatile
    private var pressedAt: Long? = null

    fun pressed(now: Long = System.nanoTime()) {
        pressedAt = now
    }

    /** Whether a Back went to the iPhone within the window. */
    fun justPressed(now: Long = System.nanoTime()): Boolean = pressedAt?.let { now - it < WINDOW_NANOS } ?: false
}
