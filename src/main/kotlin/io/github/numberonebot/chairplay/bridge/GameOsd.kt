package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.WindowSize
import java.nio.ByteBuffer

/** A pill over the game screens' picture: premultiplied BGRA, [width] x [height], its top-left at [x], [y]. */
class GamePill(val bgra: ByteBuffer, val width: Int, val height: Int, val x: Int, val y: Int)

/**
 * The look of the game screens' picture (owner, 2026-12-12): the brightness ChairPlay holds, always, and for 2 s after
 * a step of ChairPlay's volume or of the brightness, or 3D audio switched, a pill or notch showing it, in [style] (bridge.osd; null, none).
 * [apply] gets each look ([FrameOutput.look]); [later] runs a hide after the given milliseconds. Safe from any thread.
 */
class GameOsd(
    private val size: () -> WindowSize,
    private val apply: (Int, GamePill?) -> Unit,
    private val style: () -> PillPainter.Style?,
    private val later: (Long, () -> Unit) -> Unit,
    // Named here, as ChairPlay starts: the painter reads its sprites then, not at the first step.
    private val paint: (PillPainter.Icon, Double, Int, Int, PillPainter.Style) -> GamePill = PillPainter::paint,
) {
    private var brightness = GameBrightness.FULL
    private var pill: GamePill? = null
    private var shown = 0

    /** ChairPlay's volume stepped: [level] 0..100; muted or at 0, the muted icon. */
    fun volume(level: Int, muted: Boolean) =
        if (muted || level == 0) show(PillPainter.Icon.MUTED, 0) else show(PillPainter.Icon.VOLUME, level)

    /** The brightness stepped (or set by the app after the first): shown from [min] to full, and the picture drawn at it. */
    fun brightness(percent: Int, min: Int) {
        synchronized(this) { brightness = percent }
        show(PillPainter.Icon.SUN, (percent - min) * 100 / (GameBrightness.FULL - min).coerceAtLeast(1))
    }

    /** 3D audio (audio.head) switched [on] or off: its name and switch (owner, 2026-12-13). */
    fun head(on: Boolean) = show(if (on) PillPainter.Icon.HEAD_ON else PillPainter.Icon.HEAD_OFF, 0)

    /** The brightness taken without a pill (the app's first value, or none): the picture drawn at it. */
    fun held(percent: Int) {
        val look = synchronized(this) {
            brightness = percent
            brightness to pill
        }
        apply(look.first, look.second)
    }

    private fun show(icon: PillPainter.Icon, value: Int) {
        val frame = size()
        val drawn = style()?.let { paint(icon, value / 100.0, frame.width, frame.height, it) }
        val (look, token) = synchronized(this) {
            pill = drawn
            (brightness to drawn) to ++shown
        }
        apply(look.first, look.second)
        if (drawn != null) later(SHOWN_MILLIS) { hide(token) }
    }

    private fun hide(token: Int) {
        val b = synchronized(this) {
            if (token != shown) return
            pill = null
            brightness
        }
        apply(b, null)
    }

    companion object {
        const val SHOWN_MILLIS = 2000L
    }
}
