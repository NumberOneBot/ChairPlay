package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.WindowSize
import java.nio.ByteBuffer

/** A pill over the game screens' picture: premultiplied BGRA, [width] x [height], its top-left at [x], [y]. */
class GamePill(val bgra: ByteBuffer, val width: Int, val height: Int, val x: Int, val y: Int)

/**
 * The look of the game screens' picture: ChairPlay's brightness, plus a short-lived pill.
 *
 * The brightness ([percent], from GameBrightness) always applies.
 * For 2 s after a volume or brightness step, or a Binaural 3D switch, a pill or notch shows it.
 * [style] is bridge.osd; null shows no pill. [apply] gets each look ([FrameSink.look]).
 * [later] runs the hide after the given milliseconds. Safe from any thread.
 */
class GameOsd(
    private val size: () -> WindowSize,
    private val apply: (Int, GamePill?) -> Unit,
    private val style: () -> PillPainter.Style?,
    private val later: (Long, () -> Unit) -> Unit,
    private val percent: () -> Int,
    // Referenced at start, so the painter reads its sprites then, not at the first step.
    private val paint: (PillPainter.Icon, Double, Int, Int, PillPainter.Style) -> GamePill = PillPainter::paint,
) {
    private var pill: GamePill? = null
    private var shown = 0

    /** ChairPlay's volume stepped to [level] 0..100; muted or at 0 shows the muted icon. */
    fun volume(level: Int, muted: Boolean) =
        if (muted || level == 0) show(PillPainter.Icon.MUTED, 0) else show(PillPainter.Icon.VOLUME, level)

    /** The brightness stepped, or set by the app after its first value; the bar spans [min] to full. */
    fun brightness(min: Int) =
        show(PillPainter.Icon.SUN, (percent() - min) * 100 / (GameBrightness.FULL - min).coerceAtLeast(1))

    /** Binaural 3D (audio.head) switched [on] or off: its pill shows its name and a switch. */
    fun head(on: Boolean) = show(if (on) PillPainter.Icon.HEAD_ON else PillPainter.Icon.HEAD_OFF, 0)

    /** The brightness changed without a pill (the app's first value, or no app). */
    fun held() = apply(percent(), synchronized(this) { pill })

    private fun show(icon: PillPainter.Icon, value: Int) {
        val frame = size()
        val drawn = style()?.let { paint(icon, value / 100.0, frame.width, frame.height, it) }
        val token = synchronized(this) {
            pill = drawn
            ++shown
        }
        apply(percent(), drawn)
        if (drawn != null) later(SHOWN_MILLIS) { hide(token) }
    }

    private fun hide(token: Int) {
        synchronized(this) {
            if (token != shown) return
            pill = null
        }
        apply(percent(), null)
    }

    companion object {
        const val SHOWN_MILLIS = 2000L
    }
}
