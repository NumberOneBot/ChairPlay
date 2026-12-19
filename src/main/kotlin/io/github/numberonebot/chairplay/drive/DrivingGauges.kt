package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.bridge.TelemetryRecord

/**
 * Picks what [Driving]'s gauges show: the car, or a game's engine when it sends gauges only.
 *
 * A game's limits ([game]) stay until the gamepad or keys drive again ([ownControls]).
 * The gauges follow gps.gauges.show alone, not drive mode or the GPS.
 */
internal class DrivingGauges(
    private val drive: Drive,
    private val tracks: DrivingTrack,
    private val settings: () -> GpsSettings,
) {
    /** The game's last limits; set from the window loop's thread. */
    @Volatile var game = GaugeLimits.DEFAULT

    // The game's engine heard this pass (window loop thread only), and the one shown from the last pass.
    private var heard: DriveSnapshot? = null
    @Volatile private var engine: DriveSnapshot? = null

    // From the first gamepad or key press, the gauges show the GPS car again. A game sending again takes them back.
    fun ownControls() {
        if (drive.snapshot().input == CarInput()) return
        game = GaugeLimits.DEFAULT
        tracks.releaseGauges()
    }

    /** Shows a game's record without a position (flag bit 14) for this pass; the car stands where it is. */
    fun follow(record: TelemetryRecord) {
        if (drive.moving) drive.stop()
        // Same state as Drive.follow makes: the engine at least at idle when the game gives no rpm.
        val state = CarModel(drive.spec, CarState(record.speed, rpm = record.rpm ?: 0.0, gear = record.gear ?: 1)).state
        val input = CarInput(record.throttle ?: 0.0, record.brake ?: 0.0, (record.steerDegrees ?: 0.0) / STEER_LOCK_DEGREES)
        heard = DriveSnapshot(drive.snapshot().position, state, input)
        game = GaugeLimits(redlineRpm = record.redline, topSpeed = record.topSpeed)
        tracks.releaseGauges()
    }

    /** Ends the window loop's pass: the gauges show the game's engine heard in it, or else the car. */
    fun passed() {
        engine = heard
        heard = null
    }

    /** The gauges' view while gps.gauges.show is on, null when hidden. */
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
