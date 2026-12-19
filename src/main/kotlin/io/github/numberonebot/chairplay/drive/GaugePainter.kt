package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.drive.GaugeStyle.BLACK
import io.github.numberonebot.chairplay.drive.GaugeStyle.BOLD
import io.github.numberonebot.chairplay.drive.GaugeStyle.REGULAR
import io.github.numberonebot.chairplay.drive.GaugeStyle.EDGE
import io.github.numberonebot.chairplay.drive.GaugeStyle.FACE
import io.github.numberonebot.chairplay.drive.GaugeStyle.FACE_LIGHT
import io.github.numberonebot.chairplay.drive.GaugeStyle.ITALIC
import io.github.numberonebot.chairplay.drive.GaugeStyle.OPAQUE
import io.github.numberonebot.chairplay.drive.GaugeStyle.PANEL
import io.github.numberonebot.chairplay.drive.GaugeStyle.WIDE
import io.github.numberonebot.chairplay.media.WindowOverlay
import org.lwjgl.nanovg.NanoVG.*
import org.lwjgl.nanovg.NanoVGGL3.NVG_ANTIALIAS
import org.lwjgl.nanovg.NanoVGGL3.NVG_STENCIL_STROKES
import org.lwjgl.nanovg.NanoVGGL3.nvgCreate
import org.lwjgl.nanovg.NanoVGGL3.nvgDelete
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * Draws the GPS car's tachometer and speedometer over the AltScreen, laid out like Audi's Virtual Cockpit.
 *
 * The tachometer is on the left and the speedometer on the right (British style swaps them).
 * Each [GaugeDial] sits in a well finished like the controls window's knob: rim, knurled ring, dark face.
 * Each scale's gap holds an inset ([positionInset], [controlsInset]). Nothing is drawn while [view] is null.
 */
class GaugePainter(
    private val view: () -> GaugeView?,
    private val log: (String) -> Unit = {},
    /** The needles' and sweep's 0xRRGGBB: the palette's blue, whatever accent the settings choose. */
    accent: Int = 0x52C4FF,
    private val motion: GaugeMotion = GaugeMotion(),
    /** The small wells' scale for a window's width and height, relative to the large ones. */
    private val smallScale: (Float, Float) -> Float = { _, _ -> 0.65f },
) : WindowOverlay {
    private val accent = accent and 0xFFFFFF
    private var pen: NanoPen? = null
    private var dial: GaugeDial? = null
    private var failed = false
    // NanoVG reads the font files from these buffers for as long as the context lives.
    private val fontData = mutableListOf<ByteBuffer>()

    // Lazy: an app that never drives the car makes no context and loads no fonts.
    override fun open() = Unit

    /** Makes the NanoVG context when the gauges first show; on failure logs once and draws nothing. */
    private fun create(): NanoPen? {
        pen?.let { return it }
        if (failed) return null
        val vg = nvgCreate(NVG_ANTIALIAS or NVG_STENCIL_STROKES)
        if (vg == 0L) {
            failed = true
            log("gauges: cannot create their NanoVG context; they are not drawn")
            return null
        }
        fun font(name: String, file: String): Boolean {
            val bytes = GaugePainter::class.java.getResourceAsStream("/fonts/$file")?.use { it.readBytes() } ?: return false
            val buffer = ByteBuffer.allocateDirect(bytes.size).put(bytes).flip()
            fontData += buffer
            return nvgCreateFontMem(vg, name, buffer, false) >= 0
        }
        val made = NanoPen(vg)
        made.fonts = font(REGULAR, "RobotoFlexWide-Regular.ttf") && font(WIDE, "RobotoFlexWide-SemiBold.ttf") &&
            font(BOLD, "RobotoFlexWide-ExtraBold.ttf") && font(ITALIC, "RobotoFlexWide-ExtraBoldItalic.ttf")
        if (!made.fonts) log("gauges: the fonts are missing from the app; the gauges draw no numbers")
        pen = made
        dial = GaugeDial(made, accent)
        return made
    }

    override fun close() {
        pen?.let { nvgDelete(it.vg) }
        pen = null
        dial = null
        fontData.clear()
    }

    override val animating: Boolean get() = motion.animating

    override fun paint(width: Int, height: Int) {
        val frame = motion.frame(view()) ?: return
        val now = frame.view
        if (width == 0 || height == 0) return
        val pen = create() ?: return
        val dial = dial ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        // Laid out large; small wells are scaled down about their lower corners.
        val r = GaugeLayout.radius(w, h)
        val face = r * FACE
        val cy = h / 2
        val left = GaugeLayout.margin(h) + r
        val right = w - left
        val small = smallScale(w, h)
        val scale = GaugeLayout.scale(GaugeMotion.sized(motion.smallness), small)
        val (cornerX, cornerY) = GaugeLayout.corner(w, h, small)
        val needle = now.design.needle ?: accent
        val fill = now.design.fill ?: (0x59000000 or needle)
        val numbers = now.design.numbersFont
        // Single-digit tachometer numbers are 1.5 times the speedometer's; past 9 they take its size to fit.
        val tachLabels = if (now.tachometer.max > 9) LABEL_SIZE else LABEL_SIZE * 1.5f
        val engine = { x: Float ->
            dial.draw(
                x, cy, face, now.tachometer, tachLabels, now.rpm / 1000, now.gear, "×1000 rpm", needle, fill,
                now.design.redZone, now.design.reading, numbers,
            )
            positionInset(pen, now, x, cy, face, now.tachometer.sweep)
        }
        val speed = { x: Float ->
            dial.draw(
                x, cy, face, now.speedometer, LABEL_SIZE, now.speed, now.speed.roundToInt().toString(), now.units.symbol,
                needle, fill, reading = now.design.reading, numbers = numbers,
            )
            controlsInset(pen, now, x, cy, face, now.speedometer.sweep)
        }
        val swapped = now.design.tachometerOnRight
        nvgBeginFrame(pen.vg, w, h, 1f)
        // Both wells come in and go out together, about the screen's middle.
        moving(pen.vg, frame, w / 2, h / 2) {
            scaled(pen.vg, cornerX, cornerY, scale) {
                well(pen, left, cy, r, face)
                if (swapped) speed(left) else engine(left)
            }
            scaled(pen.vg, w - cornerX, cornerY, scale) {
                well(pen, right, cy, r, face)
                if (swapped) engine(right) else speed(right)
            }
        }
        nvgEndFrame(pen.vg)
    }

    /** Draws [draw] scaled by [scale] about [x], [y]. */
    private inline fun scaled(vg: Long, x: Float, y: Float, scale: Float, draw: () -> Unit) {
        nvgSave(vg)
        nvgTranslate(vg, x, y)
        nvgScale(vg, scale, scale)
        nvgTranslate(vg, -x, -y)
        draw()
        nvgRestore(vg)
    }

    /** Draws [draw] fading in while shrinking onto its place about [cx], [cy]; leaving runs it backwards. */
    private inline fun moving(vg: Long, frame: GaugeMotion.Frame, cx: Float, cy: Float, draw: () -> Unit) {
        val there = (if (frame.coming) frame.progress else 1 - frame.progress).toFloat()
        val eased = GaugeMotion.eased(there)
        val scale = COME_SCALE - (COME_SCALE - 1) * eased
        nvgSave(vg)
        nvgGlobalAlpha(vg, eased)
        nvgTranslate(vg, cx, cy)
        nvgScale(vg, scale, scale)
        nvgTranslate(vg, -cx, -cy)
        draw()
        nvgRestore(vg)
    }

    /** Draws a well: its shadow, a rounded rim lit from above, a knurled ring lit from the top left, and a dark face. */
    private fun well(pen: NanoPen, cx: Float, cy: Float, r: Float, face: Float) {
        val vg = pen.vg
        val knurl = (r + face) / 2
        nvgBeginPath(vg)
        nvgCircle(vg, cx, cy + r * 0.03f, r * 1.06f)
        nvgRadialGradient(
            vg, cx, cy + r * 0.03f, r * 0.94f, r * 1.06f,
            pen.rgba(0xB3000000.toInt(), pen.inner), pen.rgba(0, pen.outer), pen.paint,
        )
        nvgFillPaint(vg, pen.paint)
        nvgFill(vg)

        // The rim, rounded as a tube: dark at both edges, lightest along its crest.
        val crest = (r + knurl) / 2
        ring(pen, cx, cy, knurl, crest) {
            nvgRadialGradient(vg, cx, cy, knurl, crest, pen.rgba(RIM_EDGE, pen.inner), pen.rgba(RIM_CREST, pen.outer), pen.paint)
        }
        ring(pen, cx, cy, crest, r) {
            nvgRadialGradient(vg, cx, cy, crest, r, pen.rgba(RIM_CREST, pen.inner), pen.rgba(RIM_EDGE, pen.outer), pen.paint)
        }
        // Lit from above: brighter over the top, in shadow under the bottom.
        ring(pen, cx, cy, knurl, r) {
            nvgLinearGradient(vg, cx, cy - r, cx, cy + r, pen.rgba(0x40FFFFFF, pen.inner), pen.rgba(0x99000000.toInt(), pen.outer), pen.paint)
        }

        nvgBeginPath(vg)
        nvgCircle(vg, cx, cy, knurl)
        pen.fill(PANEL)
        // Fine ridges round the inner ring, like the knob's.
        nvgBeginPath(vg)
        for (i in 0 until RIDGES) pen.ray(cx, cy, i * 2 * PI / RIDGES, face, knurl)
        nvgStrokeWidth(vg, (2 * PI * knurl / RIDGES).toFloat() * 0.35f)
        pen.stroke(EDGE)
        ring(pen, cx, cy, face, knurl) {
            nvgLinearGradient(
                vg, cx - r * 0.6f, cy - r * 0.8f, cx + r * 0.6f, cy + r * 0.8f,
                pen.rgba(0x1FFFFFFF, pen.inner), pen.rgba(0x66000000, pen.outer), pen.paint,
            )
        }
        nvgStrokeWidth(vg, 1.5f)
        for (edge in listOf(r, knurl)) {
            nvgBeginPath(vg)
            nvgCircle(vg, cx, cy, edge)
            pen.stroke(BLACK)
        }

        nvgBeginPath(vg)
        nvgCircle(vg, cx, cy, face)
        nvgRadialGradient(
            vg, cx, cy - face * 0.44f, 0f, face * 1.25f, pen.rgba(FACE_LIGHT, pen.inner), pen.rgba(PANEL, pen.outer), pen.paint,
        )
        nvgFillPaint(vg, pen.paint)
        nvgFill(vg)
        nvgStrokeWidth(vg, 1.5f)
        pen.stroke(BLACK)
    }

    /** Fills the ring between [inner] and [outer] with the paint [gradient] sets in the pen. */
    private inline fun ring(pen: NanoPen, cx: Float, cy: Float, inner: Float, outer: Float, gradient: () -> Unit) {
        val vg = pen.vg
        nvgBeginPath(vg)
        nvgCircle(vg, cx, cy, outer)
        nvgCircle(vg, cx, cy, inner)
        nvgPathWinding(vg, NVG_HOLE)
        gradient()
        nvgFillPaint(vg, pen.paint)
        nvgFill(vg)
    }

    private companion object {
        /** The speedometer's number size, in face radii. */
        const val LABEL_SIZE = 0.13f
        const val RIDGES = 180
        /** The wells' scale at the start of coming in and the end of leaving. */
        const val COME_SCALE = 1.6f
        /** The rim's edges and its crest: dark steel lit to a soft grey. */
        const val RIM_EDGE = 0xFF141416.toInt()
        const val RIM_CREST = 0xFF6A6A72.toInt()
    }
}
