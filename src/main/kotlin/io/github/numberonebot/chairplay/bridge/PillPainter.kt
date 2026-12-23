package io.github.numberonebot.chairplay.bridge

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Builds the volume or brightness pill from ready [Sprite]s; nothing is drawn here.
 *
 * Sizes at 480 lines, centred and black:
 *  - pill: 220 x 46, 16 px from the top;
 *  - notch (a MacBook's): 220 x 40 on the top edge, bottom corners 12, fillets 12 into the edge each side.
 * In both the icon is 23 px, 16 px in. A 9 px bar starts 13 px after it and runs to 20 px from the end,
 * white over white at 28 %. Each shape sprite carries its Lucide icon; sprites are sized once per [Sprite.linesFor].
 */
object PillPainter {
    /** The sprite's icon; [bar] false: a whole sprite with its own text and switch instead of the bar (Binaural 3D). */
    enum class Icon(internal val key: String, internal val bar: Boolean = true) {
        VOLUME("volume"), MUTED("muted"), SUN("sun"), HEAD_ON("head-on", false), HEAD_OFF("head-off", false),
    }

    /** bridge.osd's pill or notch. */
    enum class Style(internal val key: String) { PILL("pill"), NOTCH("notch") }

    private const val TRACK_ALPHA = 71  // white at 28 %

    // Read once, in the background, from the start (GameOsd references this object then).
    private val sprites = Sprite.readAhead(
        (Style.entries.flatMap { s -> Icon.entries.map { "${s.key}-${it.key}" } } + "bar").map { "/osd/$it.bgra" },
    )
    private val sized = ConcurrentHashMap<Triple<String, Int, Double>, Sprite>()

    private fun sprite(name: String, lines: Int, aspect: Double) =
        sized.getOrPut(Triple(name, lines, aspect)) { sprites().getValue("/osd/$name.bgra").forLines(lines, aspect) }

    /**
     * The [style]'s pill showing [fraction] (0..1) of [icon]'s value, for a [frameWidth] x [frameHeight] picture
     * whose pixels are [aspect] times taller than wide on the screen.
     */
    fun paint(icon: Icon, fraction: Double, frameWidth: Int, frameHeight: Int, style: Style = Style.PILL, aspect: Double = 1.0): GamePill {
        val lines = Sprite.linesFor(frameWidth, frameHeight, aspect)
        val s = lines / 480.0
        val base = sprite("${style.key}-${icon.key}", lines, aspect)
        val pixels = base.argb.copyOf()
        if (icon.bar) {
            val bar = sprite("bar", lines, aspect)
            val x = (((if (style == Style.NOTCH) 12 else 0) + 52) * s * aspect).roundToInt()
            val y = (base.height - bar.height) / 2
            bar.over(pixels, base.width, base.height, x, y, alpha = TRACK_ALPHA)
            val level = (bar.width * fraction.coerceIn(0.0, 1.0)).roundToInt()
            if (level > 0) bar.over(pixels, base.width, base.height, x, y, cut = level)
        }
        val top = if (style == Style.NOTCH) 0 else (16 * s).roundToInt()
        return GamePill(Sprite.bgra(pixels), base.width, base.height, (frameWidth - base.width) / 2, top)
    }
}
