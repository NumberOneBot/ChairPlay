package io.github.numberonebot.chairplay.drive

/**
 * Display units only; GPS output and the car's physics keep their own.
 *
 * The car's top speed is still the speedometer's end in these units ([GpsSettings.driven]).
 */
enum class SpeedUnits(val key: String, val symbol: String) {
    METRIC("metric", "km/h"),
    IMPERIAL("imperial", "mph");

    fun fromKmh(speed: Double): Double = if (this == IMPERIAL) speed / 1.609344 else speed

    fun toKmh(speed: Double): Double = if (this == IMPERIAL) speed * 1.609344 else speed
}
