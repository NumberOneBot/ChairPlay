package io.github.numberonebot.chairplay.media

/**
 * Switches a window's contents through black.
 *
 * When the wanted content changes, the shown one dims to black over [millis]. The wanted one takes its place and
 * comes up over [millis], once it may rise. Taken back halfway, the shown content comes back up from where it was.
 * [update] runs on each pass of the window's loop; [moving] asks for more passes until it is done.
 */
class Fade<T>(initial: T, private val millis: Long = FADE_MILLIS, private val now: () -> Long = System::nanoTime) {
    /** The content on screen now, which lags the wanted one while it dims away. */
    var shown = initial
        private set

    /** How bright the content on screen is: 1 as it is, 0 black. */
    var brightness = 1f
        private set

    private var target = initial
    private var last = now()

    val moving: Boolean get() = brightness < 1f || target != shown

    /** [mayRise] false keeps new content on black, as the iPhone's picture of another view is not in yet. */
    fun update(target: T, mayRise: Boolean = true) {
        val time = now()
        val step = ((time - last).coerceAtLeast(0) / (millis * 1_000_000.0)).toFloat()
        last = time
        this.target = target
        if (target != shown) {
            brightness -= step
            if (brightness <= 0f) {
                // The new content starts from black, whatever was left of the step.
                brightness = 0f
                shown = target
            }
        } else if (mayRise || brightness > 0f) {
            brightness = (brightness + step).coerceAtMost(1f)
        }
    }

    companion object {
        /** Each half of a fade. */
        const val FADE_MILLIS = 150L
    }
}
