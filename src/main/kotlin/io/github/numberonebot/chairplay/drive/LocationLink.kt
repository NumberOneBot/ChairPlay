package io.github.numberonebot.chairplay.drive

/** A location source that sends at its own pace, rather than DiPlay's once a second. */
interface PacedLocation {
    /**
     * Starts sending with [send], which puts one LocationInformation on the link, each text its own NMEA parameter.
     *
     * [send] throws once the link is gone.
     */
    fun attach(send: (List<String>) -> Unit)
}

/** The iPhone's GPS state for the GPS page: listening, requested sentence types, and updates sent. */
data class LocationStatus(val listening: Boolean, val requested: Set<Int>, val sent: Long)

/** One connection's location, read by the GPS page ([Driving.location]). */
fun interface LocationLink {
    fun status(): LocationStatus
}
