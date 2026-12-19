package io.github.numberonebot.chairplay.drive

/**
 * Animates the gauges in and out with drive mode, and between sizes.
 *
 * They come in over [IN_SECONDS] and leave over [OUT_SECONDS], keeping their last view while leaving.
 * Reversed midway, they turn back from where they are.
 */
class GaugeMotion(private val nanoTime: () -> Long = System::nanoTime) {
    /** What to draw: [view], coming or leaving, [progress] from 0 to 1 (1 when settled). */
    data class Frame(val view: GaugeView, val coming: Boolean, val progress: Double)

    private var last: GaugeView? = null
    private var coming = false
    private var startNanos = 0L
    private var progress = 1.0

    // Smallness, 0 large to 1 small, linear in time, and its target.
    private var small = 0f
    private var smallAim = 0f
    private var sizeNanos = 0L
    private var sized = false

    // One extra frame after motion ends: the HUD draws before the gauges and reads the motion a frame late,
    // so without it the HUD would keep the second-to-last step until the next repaint.
    private var settling = false
    private val moving: Boolean get() = last != null && (progress < 1.0 || small != smallAim)

    /** True while the gauges move in, out or between sizes, or just settled, so the window keeps drawing. */
    val animating: Boolean get() = moving || settling

    /**
     * Smallness at the last [frame], linear in time: 0 large, 1 small, over [SIZE_SECONDS].
     *
     * Gauges shown anew start at their size. The HUD makes room by it too. Safe to read from any thread.
     */
    @Volatile var smallness = 0f
        private set

    /**
     * How far in the gauges were at the last [frame], linear in time: 0 gone, 1 in place.
     *
     * The HUD makes room by it, so the two move together. Safe to read from any thread.
     */
    @Volatile var there = 0f
        private set

    /** The frame for the gauges' [now] view, null when they are gone. */
    fun frame(now: GaugeView?): Frame? {
        val before = moving
        return step(now).also { settling = before && !moving }
    }

    private fun step(now: GaugeView?): Frame? {
        val time = nanoTime()
        val wantsShown = now != null
        if (wantsShown != coming && (last != null || wantsShown)) {
            // Reversed midway, start from the same place: as far in as it was out.
            val from = if (last == null) 0.0 else 1 - progress
            coming = wantsShown
            startNanos = time - (from * seconds() * 1e9).toLong()
        }
        if (now != null) {
            last = now
            resize(if (now.size == GaugeSize.SMALL) 1f else 0f, time)
        }
        val view = last ?: return null.also { there = 0f }
        progress = ((time - startNanos) / 1e9 / seconds()).coerceIn(0.0, 1.0)
        if (!coming && progress >= 1.0) {
            last = null
            there = 0f
            sized = false
            return null
        }
        there = (if (coming) progress else 1 - progress).toFloat()
        return Frame(view, coming, progress)
    }

    // Moves toward [aim] at a steady pace, counting time only from the frame that set the aim.
    private fun resize(aim: Float, time: Long) {
        if (!sized) {
            small = aim
            sized = true
        } else if (aim == smallAim) {
            val step = ((time - sizeNanos) / 1e9 / SIZE_SECONDS).toFloat()
            small = if (aim > small) minOf(aim, small + step) else maxOf(aim, small - step)
        }
        smallAim = aim
        sizeNanos = time
        smallness = small
    }

    private fun seconds() = if (coming) IN_SECONDS else OUT_SECONDS

    companion object {
        const val IN_SECONDS = 0.45
        const val OUT_SECONDS = 0.4
        const val SIZE_SECONDS = 0.35

        /** Eases [smallness] in and out, cubic. */
        fun sized(smallness: Float): Float =
            if (smallness < 0.5f) 4 * smallness * smallness * smallness else 1 - (2 - 2 * smallness).let { it * it * it } / 2

        /** Eases [there] out, cubic; the HUD's blocks follow the same curve as they make room. */
        fun eased(there: Float): Float = 1 - (1 - there) * (1 - there) * (1 - there)
    }
}
