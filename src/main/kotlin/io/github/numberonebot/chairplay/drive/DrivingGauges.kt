package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.bridge.TelemetryRecord

/**
 * What [Driving]'s gauges show: the car's, with the game's last limits ([game]) until the gamepad or keys drive again
 * ([ownControls]), or a game's engine while it sends the gauges without a place ([follow]). They show by
 * gps.gauges.show alone: not tied to drive mode or to the GPS.
 */
internal class DrivingGauges(
    private val drive: Drive,
    private val tracks: DrivingTrack,
    private val settings: () -> GpsSettings,
) {
    /** The game's last limits; set from the window loop's thread. */
    @Volatile var game = GaugeLimits.DEFAULT

    // The game's engine heard this pass (the window loop's thread only), and the one the gauges show from the last pass.
    private var heard: DriveSnapshot? = null
    @Volatile private var engine: DriveSnapshot? = null

    // The gamepad or keys driving the car put a game's dials away: from their first press, the gauges are the GPS car's.
    // A game sending again brings its own back.
    fun ownControls() {
        if (drive.snapshot().input == CarInput()) return
        game = GaugeLimits.DEFAULT
        tracks.releaseGauges()
    }

    /**
     * A game's record without a place (flag bit 14) on the gauges for this pass, with its limits as one with a place has;
     * the car stands where it is.
     */
    fun follow(record: TelemetryRecord) {
        if (drive.moving) drive.stop()
        // As Drive.follow makes the car's state: the engine at idle at least when the game gives no rpm.
        val state = CarModel(drive.spec, CarState(record.speed, rpm = record.rpm ?: 0.0, gear = record.gear ?: 1)).state
        val input = CarInput(record.throttle ?: 0.0, record.brake ?: 0.0, (record.steerDegrees ?: 0.0) / STEER_LOCK_DEGREES)
        heard = DriveSnapshot(drive.snapshot().position, state, input)
        game = GaugeLimits(redlineRpm = record.redline, topSpeed = record.topSpeed)
        tracks.releaseGauges()
    }

    /** The window loop's pass is over: the gauges show the game's engine it heard, or the car's own. */
    fun passed() {
        engine = heard
        heard = null
    }

    /** The view while gps.gauges.show is on; null when they are gone. */
    fun view(): GaugeView? {
        val settings = settings()
        if (!settings.gaugesShown) return null
        val car = drive.snapshot()
        val engine = engine
        // The game's wheel on the car where it stands.
        val wheel = engine?.let { car.copy(input = it.input) } ?: car
        return gaugeView(settings, engine ?: car, wheel, drive.spec.redlineRpm, settings.gauges, tracks.gaugeLimits ?: game)
    }
}
