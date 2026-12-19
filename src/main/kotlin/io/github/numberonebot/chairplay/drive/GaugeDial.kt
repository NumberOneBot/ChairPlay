package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.drive.GaugeStyle.BLACK
import io.github.numberonebot.chairplay.drive.GaugeStyle.BOLD
import io.github.numberonebot.chairplay.drive.GaugeStyle.CAPTION
import io.github.numberonebot.chairplay.drive.GaugeStyle.EDGE
import io.github.numberonebot.chairplay.drive.GaugeStyle.REGULAR
import io.github.numberonebot.chairplay.drive.GaugeStyle.HUB
import io.github.numberonebot.chairplay.drive.GaugeStyle.HUB_FILL
import io.github.numberonebot.chairplay.drive.GaugeStyle.ITALIC
import io.github.numberonebot.chairplay.drive.GaugeStyle.LABEL
import io.github.numberonebot.chairplay.drive.GaugeStyle.OPAQUE
import io.github.numberonebot.chairplay.drive.GaugeStyle.RED
import io.github.numberonebot.chairplay.drive.GaugeStyle.TICK
import io.github.numberonebot.chairplay.drive.GaugeStyle.WHITE
import io.github.numberonebot.chairplay.drive.GaugeStyle.WIDE
import org.lwjgl.nanovg.NanoVG.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws one dial in Audi's style.
 *
 * A thin sweep and red zone (dashed where it begins) run along the rim.
 * Short ticks carry numbers inside them, and a dark hub holds the upright reading.
 */
internal class GaugeDial(private val pen: NanoPen, private val accent: Int) {
    private val vg = pen.vg

    /**
     * Draws the dial with a face of radius [face]; [labelSize] and [reading] are in face radii.
     *
     * [needle] is 0xRRGGBB; [fill] and [redZone] (null for the gauges' red) are 0xAARRGGBB.
     */
    fun draw(
        cx: Float, cy: Float, face: Float, scale: GaugeScale, labelSize: Float, value: Double, digits: String, unit: String,
        needle: Int = accent,
        fill: Int = 0x59000000 or needle,
        redZone: Int? = null,
        reading: Float = 0.40f,
        numbers: String = ITALIC,
    ) {
        // Just inside the knurled ring.
        val track = face * 0.975f
        val band = face * BAND
        nvgLineCap(vg, NVG_BUTT)
        if (value > 0) pen.arc(cx, cy, track, scale.angle(0.0), scale.angle(value), band, fill)
        scale.redFrom?.let { red ->
            pen.arc(cx, cy, track, scale.angle(red), scale.angle(scale.max), band, redZone ?: RED_ZONE)
            scale.warnFrom?.let { dashes(cx, cy, track, scale.angle(it), scale.angle(red), band, face, redZone ?: RED_ZONE) }
        }
        // The red zone's ticks and numbers in its own colour, solid.
        val redMark = redZone?.let { it or OPAQUE } ?: RED
        for (tick in scale.ticks()) {
            val angle = scale.angle(tick.value)
            val red = scale.redFrom?.let { tick.value >= it } == true
            val (from, width) = when (tick.size) {
                GaugeScale.TickSize.MAJOR -> MAJOR_FROM to 0.016f
                GaugeScale.TickSize.MIDDLE -> MIDDLE_FROM to 0.008f
                GaugeScale.TickSize.FINE -> FINE_FROM to 0.005f
            }
            nvgBeginPath(vg)
            pen.ray(cx, cy, angle, face * from, face * TICKS_TO)
            nvgStrokeWidth(vg, face * width)
            pen.stroke(if (red) redMark else if (tick.major) WHITE else TICK)
            if (tick.major) {
                val number = tick.value.toString().removeSuffix(".0")
                label(number, cx, cy, angle, face * MAJOR_FROM, face * labelSize, if (red) redMark else LABEL, numbers, face * OUTLINE)
            }
        }
        needle(cx, cy, face, scale.angle(value), needle)
        nvgBeginPath(vg)
        nvgCircle(vg, cx, cy, face * HUB)
        pen.fill(HUB_FILL)
        nvgStrokeWidth(vg, 1.5f)
        pen.stroke(EDGE)
        pen.text(digits, cx, cy, face * reading, WHITE, BOLD)
        pen.text(unit, cx, cy + face * 0.28f, face * UNIT_SIZE, CAPTION, REGULAR)
    }

    private fun dashes(cx: Float, cy: Float, radius: Float, from: Double, to: Double, width: Float, face: Float, argb: Int) {
        for ((start, end) in redZoneDashes(from, to, radius, face * DASH)) pen.arc(cx, cy, radius, start, end, width, argb)
    }

    /**
     * Draws a scale number on the ray at [angle], just inside the ticks' inner end [edge].
     *
     * It is set back by its own width and height along the ray, so wide side numbers sit as far from their ticks as top ones.
     */
    private fun label(text: String, cx: Float, cy: Float, angle: Double, edge: Float, size: Float, argb: Int, font: String, outline: Float) {
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        val halfWidth = pen.textWidth(text, size, font) / 2
        val at = edge - size * LABEL_GAP - (halfWidth * abs(dx) + size * HALF_CAP * abs(dy))
        val x = cx + dx * at
        val y = cy + dy * at
        // NanoVG cannot stroke text, so the outline is the number drawn in black around a small circle.
        val ring = maxOf(1f, outline)
        for (i in 0 until 8) {
            val around = i * PI / 4
            pen.text(text, x + cos(around).toFloat() * ring, y + sin(around).toFloat() * ring, size, BLACK, font)
        }
        pen.text(text, x, y, size, argb, font)
    }

    /** A needle from the hub's rim to the scale, tapering, in [rgb] with a faint glow. */
    private fun needle(cx: Float, cy: Float, face: Float, angle: Double, rgb: Int) {
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        val base = face * (HUB + 0.02f)
        val tip = face * TICKS_TO
        nvgLineCap(vg, NVG_ROUND)
        nvgBeginPath(vg)
        nvgMoveTo(vg, cx + dx * base, cy + dy * base)
        nvgLineTo(vg, cx + dx * tip, cy + dy * tip)
        nvgStrokeWidth(vg, face * 0.05f)
        pen.stroke(0x40000000 or rgb)
        val wide = face * 0.018f
        val narrow = face * 0.004f
        nvgBeginPath(vg)
        nvgMoveTo(vg, cx + dx * base - dy * wide, cy + dy * base + dx * wide)
        nvgLineTo(vg, cx + dx * tip - dy * narrow, cy + dy * tip + dx * narrow)
        nvgLineTo(vg, cx + dx * tip + dy * narrow, cy + dy * tip - dx * narrow)
        nvgLineTo(vg, cx + dx * base + dy * wide, cy + dy * base - dx * wide)
        nvgClosePath(vg)
        pen.fill(OPAQUE or rgb)
        nvgLineCap(vg, NVG_BUTT)
    }

    private companion object {
        /** The sweep's and red zone's width, and one red-zone dash, in face radii. */
        const val BAND = 0.0175f
        const val DASH = 0.03f
        val RED_ZONE = 0xD9000000.toInt() or (RED and 0xFFFFFF)
        /** Where the ticks run, in face radii: short, to leave the numbers room. */
        // As far inside the band as the band is inside the knurled ring.
        const val TICKS_TO = 0.95f
        const val MAJOR_FROM = TICKS_TO - 0.16f / 3
        const val MIDDLE_FROM = TICKS_TO - 0.09f / 3
        const val FINE_FROM = TICKS_TO - 0.018f
        /** The numbers' gap from the ticks, and half a digit's height, in number sizes. */
        const val LABEL_GAP = 0.35f
        const val HALF_CAP = 0.36f
        /** The numbers' outline in face radii, whatever their size: 4 px on the large gauges' 300 px face at 1920 x 720. */
        const val OUTLINE = 4f / 300f
        /** The hubs' unit size under the readings, in face radii, the same in every style. */
        const val UNIT_SIZE = 0.088f
    }
}

/**
 * Splits the red zone's start, [from] to [to] in radians, into dashes about [dash] long.
 *
 * Dashes and gaps are equal, with a dash at each end and at least two.
 */
internal fun redZoneDashes(from: Double, to: Double, radius: Float, dash: Float): List<Pair<Double, Double>> {
    val count = maxOf(2, (abs(to - from) * radius / (dash * 2)).roundToInt())
    val part = (to - from) / (2 * count - 1)
    return (0 until count).map { i -> (from + 2 * i * part) to (from + (2 * i + 1) * part) }
}

/** Fonts, face proportions and colours shared by the gauges and the controls window's knob. */
internal object GaugeStyle {
    const val REGULAR = "wide-regular"
    const val WIDE = "wide"
    const val BOLD = "wide-bold"
    const val ITALIC = "wide-italic"
    /** The face inside the bezel, and the hub inside the face, as radius ratios. */
    const val FACE = 0.92f
    const val HUB = 0.5506f
    const val OPAQUE = 0xFF000000.toInt()
    const val BLACK = 0xFF000000.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val GREY = 0xFF9A9AA0.toInt()
    /** For the hubs' units and the coordinates: darker than the scale's numbers. */
    const val CAPTION = 0xFF6E6E75.toInt()
    const val LABEL = 0xFFD1D1D6.toInt()
    const val TICK = 0xFF8E8E93.toInt()
    const val RED = 0xFFFF453A.toInt()
    const val GREEN = 0xFF30D158.toInt()
    // The controls window's knob: --panel, --edge and the pad's light.
    const val PANEL = 0xFF111113.toInt()
    const val EDGE = 0xFF3A3A3F.toInt()
    const val FACE_LIGHT = 0xFF29292D.toInt()
    const val HUB_FILL = 0xFF0B0B0D.toInt()
}
