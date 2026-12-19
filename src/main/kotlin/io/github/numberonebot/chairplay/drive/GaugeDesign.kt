package io.github.numberonebot.chairplay.drive

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign

/**
 * The dial style (gps.gauges.style): each dial's [Sweep], needle colour and fill.
 *
 * [needle] is 0xRRGGBB and [fill] 0xAARRGGBB; null takes the accent (faint for the fill).
 *  - German, as Audi's: both dials clockwise over the top from the lower left; coordinates and wheel under the hubs.
 *  - Italian: both clockwise from 6 o'clock to 3; coordinates in a corner cut from the tachometer, pedals and wheel
 *    on an arc across the speedometer's gap; yellow needles over an orange-red fill.
 *  - British, as Aston Martin's: speedometer left, clockwise from 5 o'clock to 1; tachometer right, anticlockwise
 *    from 7 to 11; insets on facing screens (coordinates at 9 o'clock, wheel and pedals at 3); teal needles.
 */
enum class GaugeDesign(
    val key: String, val tachometer: Sweep, val speedometer: Sweep, val needle: Int?, val fill: Int?,
    /** The red zone's colour, 0xAARRGGBB; null for the gauges' red. */
    val redZone: Int? = null,
    /** The hubs' readings' size, in face radii. */
    val reading: Float = 0.40f,
    /** The scales' numbers' font: italic, as Audi's, unless given. */
    val numbersFont: String = GaugeStyle.ITALIC,
    /** The GPS car's red line in rpm when no game gives one; null keeps the car's own. */
    val redlineRpm: Double? = null,
) {
    GERMAN("german", Sweep.GERMAN, Sweep.GERMAN, null, null),
    // Ferrari's Giallo Modena (an on-screen match of the paint); bold upright numbers; revs to 8500.
    ITALIAN("italian", Sweep(90.0, 270.0), Sweep(90.0, 270.0), 0xF9C80E, 0xB3FF7A3D.toInt(),
        numbersFont = GaugeStyle.BOLD, redlineRpm = 8500.0,
    ),
    // Aston Martin's current racing green, a teal lit to read on the dark face; the fill lightened towards white.
    // A metallic grey red zone; smaller readings that clear the screens either side; bold upright numbers.
    BRITISH("british", Sweep(120.0, -240.0), Sweep(60.0, 240.0), 0x16A27E, 0xB396D5C5.toInt(), 0xD97A8087.toInt(), 0.34f,
        numbersFont = GaugeStyle.BOLD,
    );

    /** True when the tachometer is the right-hand dial, as Aston Martin's. */
    val tachometerOnRight: Boolean get() = this == BRITISH
}

/**
 * A dial scale's start and length, in NanoVG degrees (0 at 3 o'clock, clockwise, y down).
 *
 * Negative [degrees] run anticlockwise.
 */
data class Sweep(val startDegrees: Double, val degrees: Double) {
    /** The part of the dial the scale leaves free, in degrees. */
    val gapDegrees: Double get() = 360 - abs(degrees)

    /** The middle of that gap, measured on from the scale's end. */
    val gapMiddleDegrees: Double get() = startDegrees + degrees + sign(degrees) * gapDegrees / 2

    companion object {
        val GERMAN = Sweep(GaugeScale.START_DEGREES, GaugeScale.SWEEP_DEGREES)
    }
}

/** An inset's centre off the dial's centre, in face radii, and its drawing scale. */
data class InsetPlace(val x: Float, val y: Float, val scale: Float)

/** The British coordinates' box at 3 o'clock, in face radii: from inside the hub out past the well's rim, which clips it. */
const val BRITISH_POSITION_FROM = 0.35f
const val BRITISH_POSITION_TO = 1.15f

/** Which side of the dial [sweep]'s gap is on: 1 the right (3 o'clock), -1 the left (9 o'clock). */
fun gapSide(sweep: Sweep): Float = if (cos(Math.toRadians(sweep.gapMiddleDegrees)) >= 0) 1f else -1f
