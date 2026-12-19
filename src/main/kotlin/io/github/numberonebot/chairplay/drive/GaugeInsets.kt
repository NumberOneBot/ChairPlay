package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.drive.GaugeStyle.GREEN
import io.github.numberonebot.chairplay.drive.GaugeStyle.RED
import org.lwjgl.nanovg.NanoVG.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// Insets in the dials' scale gaps: coordinates in the tachometer, wheel and pedals in the speedometer.
// German style puts them under the hubs, British on screens set into the dials, Italian as ItalianInsets lays out.

/** The gap between the pedals and the wheel, in face radii. */
internal const val CONTROLS_GAP = 0.045f

/** Throttle bar centre to brake bar centre, in face radii. */
internal const val PEDALS_STEP = 0.08f

/** Pedal bar length and thickness and the wheel's radius, in face radii, the same in every style. */
internal const val BAR_LENGTH = 0.3f
internal const val BAR_THICKNESS = 0.02f
internal const val WHEEL_RADIUS = 0.112f

/** Draws the stacked pedal bars and the wheel in a row centred on [middle]. */
private fun controlsRow(pen: NanoPen, view: GaugeView, middle: Float, cy: Float, face: Float, wheelFirst: Boolean) {
    val start = middle - face * (BAR_LENGTH + CONTROLS_GAP + 2 * WHEEL_RADIUS) / 2
    val barsX = start + face * (if (wheelFirst) 2 * WHEEL_RADIUS + CONTROLS_GAP + BAR_LENGTH / 2 else BAR_LENGTH / 2)
    val wheelX = start + face * (if (wheelFirst) WHEEL_RADIUS else BAR_LENGTH + CONTROLS_GAP + WHEEL_RADIUS)
    pedalBar(pen, barsX, cy - face * PEDALS_STEP / 2, face * BAR_LENGTH, face * BAR_THICKNESS, view.throttle, GREEN)
    pedalBar(pen, barsX, cy + face * PEDALS_STEP / 2, face * BAR_LENGTH, face * BAR_THICKNESS, view.brake, RED)
    wheel(pen, wheelX, cy, face * WHEEL_RADIUS, wheelTurn(view.wheelMode, view.headingDegrees, view.steer))
}

/** The heading wheel and its edge. */
internal const val WHEEL = 0xFF1C1C1F.toInt()
internal const val WHEEL_EDGE = 0xFF55555C.toInt()

/** Draws the tachometer's inset in its [sweep]'s gap: coordinates and heading in a dark box. */
internal fun positionInset(pen: NanoPen, view: GaugeView, cx: Float, cy: Float, face: Float, sweep: Sweep) {
    val height = face * 0.3f
    when (view.design) {
        GaugeDesign.GERMAN -> gaugePosition(pen, cx, cy + face * 0.625f, height, view.position, view.headingDegrees)
        GaugeDesign.BRITISH -> britishPosition(pen, view, cx, cy, face, height, gapSide(sweep))
        GaugeDesign.ITALIAN -> italianPosition(pen, view, cx, cy, face, height)
    }
}

private const val BRITISH_SCREEN = GaugeStyle.HUB_FILL

/** Padding above and below the coordinates on British screens, in face radii: 0.425 high in all. */
private const val BRITISH_PAD = 0.0625f

/**
 * Draws British coordinates, as Aston Martin's displays, on the gap's [side] with the compass beside them.
 *
 * The screen runs from inside the hub out to the well's edge, which clips it.
 */
private fun britishPosition(pen: NanoPen, view: GaugeView, cx: Float, cy: Float, face: Float, height: Float, side: Float) {
    val pad = BRITISH_PAD * face
    britishScreen(pen, britishScreenX(cx, face, side), cy - height / 2 - pad, height + 2 * pad, cx, cy, face)
    gaugePosition(
        pen, cx + side * BRITISH_SCREEN_MIDDLE * face, cy - height / 2, height, view.position, view.headingDegrees,
        boxWidth = BRITISH_SCREEN_WIDTH * face, compassBeside = true, box = false,
    )
}

/** The British screens' edge where the well clips them, near black where glass meets rim. */
private const val BRITISH_RIM = 0xFF0E0E10.toInt()

/** Draws a British screen set into the dial at [cx], [cy], clipped by the well's circle. */
private fun britishScreen(pen: NanoPen, x: Float, y: Float, height: Float, cx: Float, cy: Float, face: Float) {
    val vg = pen.vg
    val radius = face / GaugeStyle.FACE
    val width = BRITISH_SCREEN_WIDTH * face
    val outline = roundedRectInCircle(x, y, width, height, height * 0.12f, cx, cy, radius)
    insetBox(pen, x, y, width, height, BRITISH_SCREEN, { _, _, _, _ -> trace(vg, outline) })
    val edge = circleEdge(outline, cx, cy, radius)
    if (edge.size < 2) return
    nvgBeginPath(vg)
    nvgMoveTo(vg, edge[0].first, edge[0].second)
    for ((px, py) in edge.drop(1)) nvgLineTo(vg, px, py)
    nvgStrokeWidth(vg, 2f)
    pen.stroke(BRITISH_RIM)
}

/** The British screens' width, and the middle of their visible part, from the inner end to the well's edge. */
private const val BRITISH_SCREEN_WIDTH = BRITISH_POSITION_TO - BRITISH_POSITION_FROM
private const val BRITISH_SCREEN_MIDDLE = (BRITISH_POSITION_FROM + 1 / GaugeStyle.FACE) / 2

/** A British screen's left edge on the [side] of the dial at [cx]. */
private fun britishScreenX(cx: Float, face: Float, side: Float) =
    cx + face * if (side > 0) BRITISH_POSITION_FROM else -BRITISH_POSITION_TO

/** Draws the British speedometer's screen, mirroring the coordinates': pedal bars toward the hub, wheel toward the rim. */
private fun britishControls(pen: NanoPen, view: GaugeView, cx: Float, cy: Float, face: Float, side: Float) {
    val height = face * (0.3f + 2 * BRITISH_PAD)
    britishScreen(pen, britishScreenX(cx, face, side), cy - height / 2, height, cx, cy, face)
    controlsRow(pen, view, cx + side * BRITISH_SCREEN_MIDDLE * face, cy, face, wheelFirst = side < 0)
}

/** Adds the closed outline through [points] to the path. */
internal fun trace(vg: Long, points: List<Pair<Float, Float>>) {
    nvgMoveTo(vg, points[0].first, points[0].second)
    for ((x, y) in points.drop(1)) nvgLineTo(vg, x, y)
    nvgClosePath(vg)
}

/**
 * Outlines a rounded rectangle clipped by a circle, since NanoVG clips to rectangles only.
 *
 * Points outside the circle move onto it along rays from its centre, so the cut follows the circle.
 */
internal fun roundedRectInCircle(
    x: Float, y: Float, width: Float, height: Float, corner: Float, circleX: Float, circleY: Float, radius: Float,
): List<Pair<Float, Float>> {
    // Corners clockwise from the top right, each a quarter turn, with the straight sides between in short steps.
    val turns = listOf(
        Triple(x + width - corner, y + corner, -PI / 2), Triple(x + width - corner, y + height - corner, 0.0),
        Triple(x + corner, y + height - corner, PI / 2), Triple(x + corner, y + corner, PI),
    ).map { (cx, cy, start) ->
        (0..CORNER_STEPS).map { i ->
            val angle = start + PI / 2 * i / CORNER_STEPS
            (cx + corner * cos(angle).toFloat()) to (cy + corner * sin(angle).toFloat())
        }
    }
    val outline = turns.indices.flatMap { i ->
        val end = turns[i].last()
        val next = turns[(i + 1) % turns.size].first()
        turns[i] + (1 until SIDE_STEPS).map { step ->
            val t = step.toFloat() / SIDE_STEPS
            (end.first + (next.first - end.first) * t) to (end.second + (next.second - end.second) * t)
        }
    }
    return outline.map { (px, py) ->
        val distance = hypot(px - circleX, py - circleY)
        if (distance <= radius) px to py
        else (circleX + (px - circleX) * radius / distance) to (circleY + (py - circleY) * radius / distance)
    }
}

/**
 * Returns the cut edge of a [roundedRectInCircle] outline: its points on the circle, in order.
 *
 * Empty when the circle does not cut the box.
 */
internal fun circleEdge(outline: List<Pair<Float, Float>>, circleX: Float, circleY: Float, radius: Float): List<Pair<Float, Float>> {
    fun on(p: Pair<Float, Float>) = abs(hypot(p.first - circleX, p.second - circleY) - radius) < radius * 1e-4f
    // Starting from a point off the circle, the run on it cannot wrap round the list's end.
    val off = outline.indexOfFirst { !on(it) }
    if (off < 0) return outline
    val turned = outline.drop(off) + outline.take(off)
    return turned.dropWhile { !on(it) }.takeWhile(::on)
}

private const val CORNER_STEPS = 6
private const val SIDE_STEPS = 48

/** Draws the speedometer's inset in its [sweep]'s gap: the wheel and both pedals. */
internal fun controlsInset(pen: NanoPen, view: GaugeView, cx: Float, cy: Float, face: Float, sweep: Sweep) {
    when (view.design) {
        // Under the hub, wheel on the left.
        GaugeDesign.GERMAN -> controlsRow(pen, view, cx, cy + face * 0.76f, face, wheelFirst = true)
        GaugeDesign.BRITISH -> britishControls(pen, view, cx, cy, face, gapSide(sweep))
        GaugeDesign.ITALIAN -> italianControls(pen, view, cx, cy, face)
    }
}

/** Draws [draw] scaled by [scale] about [x], [y]. */
internal inline fun scaledAbout(vg: Long, x: Float, y: Float, scale: Float, draw: () -> Unit) {
    nvgSave(vg)
    nvgTranslate(vg, x, y)
    nvgScale(vg, scale, scale)
    nvgTranslate(vg, -x, -y)
    draw()
    nvgRestore(vg)
}

/** Draws a pedal's travel bar, coloured as far as the pedal is pressed. */
private fun pedalBar(pen: NanoPen, cx: Float, cy: Float, width: Float, height: Float, pressed: Double, rgb: Int) {
    val vg = pen.vg
    nvgBeginPath(vg)
    nvgRoundedRect(vg, cx - width / 2, cy - height / 2, width, height, height / 2)
    pen.fill(WHEEL)
    if (pressed > 0) {
        nvgBeginPath(vg)
        nvgRoundedRect(vg, cx - width / 2, cy - height / 2, maxOf(height, width * pressed.toFloat()), height, height / 2)
        pen.fill(rgb)
    }
    nvgBeginPath(vg)
    nvgRoundedRect(vg, cx - width / 2, cy - height / 2, width, height, height / 2)
    nvgStrokeWidth(vg, 1.25f)
    pen.stroke(WHEEL_EDGE)
}

/**
 * Draws a schematic three-spoke steering wheel turned by [turn] radians, with a red centre mark.
 *
 * A lighter edge sets it off the face.
 */
internal fun wheel(pen: NanoPen, cx: Float, cy: Float, radius: Float, turn: Double) {
    val vg = pen.vg
    val rim = radius * 0.86f
    val thick = radius * 0.13f
    fun shape(widen: Float, argb: Int) {
        nvgLineCap(vg, NVG_ROUND)
        nvgBeginPath(vg)
        nvgCircle(vg, cx, cy, rim)
        for (spoke in listOf(0.0, PI / 2, PI)) pen.ray(cx, cy, spoke + turn, radius * 0.3f, rim)
        nvgStrokeWidth(vg, thick + widen)
        pen.stroke(argb)
        nvgBeginPath(vg)
        nvgCircle(vg, cx, cy, radius * 0.36f + widen / 2)
        pen.fill(argb)
    }
    // A slightly wider light shape under the dark one leaves an edge round it.
    shape(2.5f, WHEEL_EDGE)
    shape(0f, WHEEL)
    nvgLineCap(vg, NVG_BUTT)
    pen.arc(cx, cy, rim, -PI / 2 + turn - 0.085, -PI / 2 + turn + 0.085, thick + 2.5f, RED)
}
