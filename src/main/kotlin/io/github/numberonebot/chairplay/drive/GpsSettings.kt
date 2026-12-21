package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.gps.GpsMethod

/**
 * The gps.* settings: whether the iPhone navigates by the simulated car, and how.
 *
 * [start] is null until set; the car saves it each time it stops.
 * [headingDegrees] goes as the course when [sendHeading]; [wheelSpeed] adds $PASCD.
 * [rate], [nmea] and [framing] are experiments in how fixes are sent.
 */
data class GpsSettings(
    val enabled: Boolean,
    val wheelSpeed: Boolean = true,
    val start: GeoPoint? = null,
    val headingDegrees: Double = 0.0,
    /** gps.heading.send: sends the heading as the course in the position sentences. */
    val sendHeading: Boolean = true,
    val car: CarSpec = CarSpec(),
    /** gps.carplay.rate: fixes a second on the tunnel (the iPhone asks for 4). */
    val rate: Int = 4,
    val nmea: NmeaDialect = NmeaDialect.CLASSIC,
    val framing: NmeaFraming = NmeaFraming.PARAMETERS,
    /** gps.gauges: drive mode's gauge size. */
    val gauges: GaugeSize = GaugeSize.LARGE,
    /** gps.gauges.show: shows the gauges, independent of the GPS and drive mode. */
    val gaugesShown: Boolean = false,
    /** gps.gauges.style: scales and needle colours. */
    val design: GaugeDesign = GaugeDesign.GERMAN,
    /** gps.wheel: the gauges' wheel shows the car's heading or its steering input. */
    val wheel: WheelMode = WheelMode.STEERING,
    /** gps.units: the speedometer scale and speed readouts; applied immediately. */
    val units: SpeedUnits = SpeedUnits.METRIC,
    /**
     * bridge.telemetry: reads a game's telemetry file and sends its controls.
     *
     * With the GPS on, the game's position drives the car instead of the gamepad and keys.
     */
    val external: Boolean = false,
    /** gps.method: CarPlay's location messages or USB developer simulation. */
    val method: GpsMethod = GpsMethod.CARPLAY,
    /** gps.usb.device: the UDID of the iPhone that USB setup prepared; null until set up. */
    val usbDevice: String? = null,
    /** gps.usb.rate: positions a second over USB; set by hand only. */
    val usbRate: Int = 10,
) {
    /** The car as it drives: limited to the speedometer's end, revving as far as its [design] allows. */
    val driven: CarSpec get() = car.copy(
        limiterKmh = units.toKmh(GaugeScale.speedometer(units).max),
        redlineRpm = design.redlineRpm ?: car.redlineRpm,
    )

    /** True when CarPlay connections identify with the GPS: on, with either method, as CarPlay also sends beside USB. */
    val carPlayGps: Boolean get() = enabled

    /** CarPlay's fixes a second: beside USB, USB's rate. */
    val carPlayRate: Int get() = if (method == GpsMethod.USB) usbRate else rate

    companion object {
        /** Allowed fixes a second: the iPhone asks for 4; 20 is one every 50 ms. */
        val RATE = 1..20
        val POWER_HP = 20.0..2000.0
        val MASS_KG = 300.0..10000.0

        /** Parses a heading in degrees, 0 up to but not 360. */
        fun heading(text: String): Double? = text.trim().toDoubleOrNull()?.takeIf { it >= 0.0 && it < 360.0 }
    }
}

/** Drive mode's gauge size: as tall as the window, or smaller in its lower corners. */
enum class GaugeSize(val key: String) {
    LARGE("large"),
    SMALL("small");

    fun other(): GaugeSize = if (this == LARGE) SMALL else LARGE
}

/**
 * What the gauges' steering wheel shows, to match the map's orientation.
 *  - [HEADING]: the red mark points where the car faces, north up, for a north-up map like Apple Maps;
 *  - [STEERING]: the wheel turns with the input like a real one, for a track-up map like Google Maps.
 */
enum class WheelMode(val key: String) {
    HEADING("heading"),
    STEERING("steering"),
}
