package io.github.numberonebot.chairplay.drive

import kotlin.math.cos
import kotlin.math.sin

/** A place on the earth in degrees, north and east positive. */
data class GeoPoint(val latitude: Double, val longitude: Double) {
    /**
     * Moves [meters] along [headingDegrees] (0 north, 90 east) in one flat local step.
     *
     * Accurate for the few metres a car covers between fixes. Latitude stops at the poles; longitude wraps.
     */
    fun moved(headingDegrees: Double, meters: Double): GeoPoint {
        val heading = Math.toRadians(headingDegrees)
        val latitude = (latitude + meters * cos(heading) / METERS_PER_DEGREE).coerceIn(-90.0, 90.0)
        val longitude = longitude + meters * sin(heading) / (METERS_PER_DEGREE * cos(Math.toRadians(this.latitude)))
        return GeoPoint(latitude, wrapLongitude(longitude))
    }

    // By remainder, not steps of 360: near a pole a step's longitude can be enormous or NaN.
    private fun wrapLongitude(value: Double): Double =
        if (!value.isFinite()) longitude else ((value + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

    companion object {
        /** A degree of latitude on the mean earth (radius 6,371,008.8 m). */
        const val METERS_PER_DEGREE = 111_195.0
    }
}

/** Parses gps.start from a pair of degrees or a map app's shared link. */
object Coordinates {
    private const val NUMBER = """(-?\d{1,3}(?:\.\d+)?)"""
    private val pair = Regex("""^\s*$NUMBER\s*[,\s]\s*$NUMBER\s*$""")
    // Google Maps' @lat,lon and q=lat,lon; Apple Maps' ll= and coordinate=.
    private val inLink = Regex("""(?:@|[?&](?:q|ll|coordinate)=)$NUMBER,$NUMBER""")

    /** The place [text] names, or null when none or off the globe. */
    fun parse(text: String): GeoPoint? {
        val match = inLink.find(text) ?: pair.find(text) ?: return null
        val latitude = match.groupValues[1].toDoubleOrNull() ?: return null
        val longitude = match.groupValues[2].toDoubleOrNull() ?: return null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        return GeoPoint(latitude, longitude)
    }
}
