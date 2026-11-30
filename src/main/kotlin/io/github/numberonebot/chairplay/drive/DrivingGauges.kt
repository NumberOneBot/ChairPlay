package io.github.numberonebot.chairplay.drive

/**
 * What [Driving]'s gauges show: the car's, with the game's last limits ([game]) until the gamepad or keys drive again
 * ([ownControls]). They show by gps.gauges.show alone: not tied to drive mode or to the GPS.
 */
internal class DrivingGauges(
    private val drive: Drive,
    private val tracks: DrivingTrack,
    private val settings: () -> GpsSettings,
) {
    /** The game's last limits; set from the window loop's thread. */
    @Volatile var game = GaugeLimits.DEFAULT

    // The gamepad or keys driving the car put a game's dials away: from their first press, the gauges are the GPS car's.
    // A game sending again brings its own back.
    fun ownControls() {
        if (drive.snapshot().input == CarInput()) return
        game = GaugeLimits.DEFAULT
        tracks.releaseGauges()
    }

    /** The view while gps.gauges.show is on; null when they are gone. */
    fun view(): GaugeView? {
        val settings = settings()
        if (!settings.gaugesShown) return null
        val snapshot = drive.snapshot()
        return gaugeView(settings, snapshot, snapshot, drive.spec.redlineRpm, settings.gauges, tracks.gaugeLimits ?: game)
    }
}
