package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.bridge.External
import io.github.numberonebot.chairplay.bridge.TelemetryInput
import io.github.numberonebot.chairplay.drive.track.*
import io.github.numberonebot.chairplay.input.ControlsConfig
import io.github.numberonebot.chairplay.platform.*
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.*

/**
 * The simulated GPS car: driven by keys, a gamepad, a track or a game, and sent to the iPhone.
 *
 * It starts at gps.start facing gps.heading. [control] drives it from the window loop.
 * Each connection's [location] sends it to the iPhone, and [state] shows it on the GPS page.
 * The car saves its place back to gps.start and gps.heading when it stops and when the app closes.
 * So the next start begins where the car is.
 * With the GPS on and no start, the car starts where Windows locates the PC ([locate]).
 */
class Driving(
    settings: GpsSettings,
    private val log: (String) -> Unit = {},
    controls: () -> ControlsConfig = { ControlsConfig.DEFAULT },
    val nanoTime: () -> Long = System::nanoTime,
    private val locate: () -> LocationResult = Platforms.current.location::read,
    private val lookup: (Runnable) -> Unit = { Thread(it, "gps-start").apply { isDaemon = true }.start() },
    /** A fresh reader of a game's telemetry, made each time bridge.telemetry comes into force. */
    private val telemetry: () -> TelemetryInput = { TelemetryInput(log = log) },
) {
    /** Wakes the window loop so a switch saved on another thread takes effect. */
    @Volatile var wake: () -> Unit = {}

    /** Saves the car's place as gps.start and gps.heading, the same way the GPS page does. */
    @Volatile var savePlace: (Map<String, String>) -> Unit = {}

    private val looking = AtomicBoolean()

    /** Sets how the car's place is saved, then locates the PC if the car has no start. */
    fun saveTo(save: (Map<String, String>) -> Unit) {
        savePlace = save
        findStart()
    }

    @Volatile var settings: GpsSettings = settings
        private set

    /** False until the car has a place; until then it sends no position. */
    @Volatile var placed: Boolean
        private set

    val drive: Drive

    init {
        placed = settings.start != null
        drive = Drive(settings.driven, settings.start ?: GeoPoint(0.0, 0.0), settings.headingDegrees, nanoTime)
    }

    val control = DriveControl(drive, controls, onStopped = ::remember, nanoTime = nanoTime)
    internal val tracks = DrivingTrack(drive, nanoTime, { placed = true }, ::remember)
    /** The recording loaded on the GPS page. */
    val track: TrackPlayer? get() = tracks.player
    /** Loads a recording stopped at its start; safe from any thread. */
    fun load(recording: TrackRecording) = tracks.load(recording).also { wake() }

    /** The last connection's location, shown on the GPS page. */
    @Volatile var location: LocationLink? = null

    // The game's controls are sent whatever the GPS does.
    internal val game = GameTelemetry(telemetry) { wake() }
    // True when the last pass had a game driving or halting the car. Window loop thread only.
    private var following = false
    private val dials = DrivingGauges(drive, tracks) { this.settings }

    /**
     * One pass of the window loop: reads the game's telemetry, then moves the car.
     *
     * Returns seconds until the next pass is due, the sooner of the game's and the car's.
     */
    fun pass(): Double? {
        val settings = settings
        val said = if (settings.external) game.pass() else External.Absent.also { game.close() }
        return listOfNotNull(carPass(settings, said).also { dials.passed() }, game.due()).minOrNull()
    }

    /**
     * Moves the car by the first source that drives it: a track, then a game, then the keys and gamepad.
     *
     * With the GPS off, the car stays put: a game hands it back, a moving car stops, and drive mode ends.
     * One more pass then hides the gauges.
     */
    private fun carPass(settings: GpsSettings, said: External): Double? {
        val on = settings.enabled && live()
        if (on && inputPaused()) return pause()
        tracks.driver(on)?.let { control.takeKeyboardRequest(); return tracks.pass(it) }
        if (on && settings.external) return external(said)
        // With the GPS off, a game still drives the car for the gauges. Nothing is sent or saved,
        // and the car goes back where it was when the game leaves.
        if (settings.external) follow(said, own = false)?.let { return it }
        guest.giveBack()
        handBack()
        if (on) return control.pass().also { dials.ownControls() }
        if (!control.keyboard && !drive.moving) return null
        if (control.keyboard) control.toggleKeyboard()
        drive.stop()
        return DriveControl.FRAME_SECONDS
    }

    /** True when the GPS output has somewhere to send the car; otherwise the car drives as if the GPS were off. */
    @Volatile var live: () -> Boolean = { true }

    /** True while a GPS operation runs: the car stops and ignores input; drive mode stays on. */
    @Volatile var inputPaused: () -> Boolean = { false }

    // While paused, input is dropped, a track pauses and a game's position waits. Paused time is not caught up later.
    private fun pause(): Double {
        tracks.pause()
        control.scripted = CarInput()
        if (drive.moving || drive.input != CarInput()) drive.stop()
        drive.input = CarInput()
        return DriveControl.GAMEPAD_POLL_SECONDS
    }

    /**
     * A pass with the GPS and bridge.telemetry on. What the game sends decides who drives:
     *  - its position: the car goes there;
     *  - paused or quiet: the car stops where it is;
     *  - gauges only (flag bit 14): the car holds still;
     *  - nothing, or neither (flag bit 8): the keys and gamepad drive, from the place the game left.
     */
    private fun external(said: External): Double? {
        // The drive mode switch still shows or hides the gauges while the game drives.
        control.takeKeyboardRequest()
        guest.end()
        follow(said, own = true)?.let { return it }
        handBack()
        return control.pass().also { dials.ownControls() }
    }

    // Puts the game's position or gauges on the car, or stops it where the game halted.
    // Returns null when the game sends neither.
    private fun follow(said: External, own: Boolean): Double? {
        if (!own && (said is External.Drives && said.record.position || said == External.Halted && game.positioned)) guest.begin()
        when (said) {
            is External.Drives -> if (said.record.position) {
                val record = said.record
                drive.follow(
                    GeoPoint(record.latitude, record.longitude), record.headingDegrees, record.speed, record.rpm, record.gear,
                    // The game's wheel angle as a share of the gauges' lock, so their wheel turns as far.
                    CarInput(record.throttle ?: 0.0, record.brake ?: 0.0, (record.steerDegrees ?: 0.0) / STEER_LOCK_DEGREES),
                )
                dials.game = GaugeLimits(redlineRpm = record.redline, topSpeed = record.topSpeed)
                tracks.releaseGauges()
                if (own) { placed = true; following = true }
                return DriveControl.FRAME_SECONDS
            } else if (said.record.gauges) { dials.follow(said.record); return DriveControl.FRAME_SECONDS }
            External.Halted -> if (game.positioned) {
                if (drive.moving) drive.stop()
                if (own) following = true
                return DriveControl.GAMEPAD_POLL_SECONDS
            }
            External.Absent -> {}
        }
        return null
    }

    /** Looks for a game; the status tick calls it four times a second. */
    fun lookForGame() {
        if (settings.external) game.lookForGame()
    }

    private val guest = DrivingGuest(drive)

    // When the game lets go, the car stops where the game left it and keeps that place.
    // The model never steps on from a game's speed.
    private fun handBack() {
        if (!following) return
        following = false
        drive.stop()
        remember(drive.snapshot())
    }

    /** Toggles drive mode and returns the new state; it stays off while the GPS is off. */
    fun toggleKeyboard(): Boolean = if (settings.enabled || control.keyboard) control.toggleKeyboard() else false

    /**
     * Sets drive mode from the GPS page's switch; the next window loop pass applies it.
     *
     * Returns false while the GPS is off, which keeps drive mode off.
     */
    fun driveMode(on: Boolean): Boolean {
        if (!settings.enabled) return false
        control.requestKeyboard(on)
        return true
    }

    /**
     * Applies saved gps.* settings; [keys] are the ones that changed.
     *  - a new place puts the car there, facing the heading;
     *  - a heading alone turns the car where it is;
     *  - power, mass or handling rebuild the car.
     * A place the car saved itself is where it already is, so it drives on.
     */
    fun saved(now: GpsSettings, keys: Set<String>) {
        val was = settings
        settings = now
        // Turned off, the window loop closes the telemetry on its next pass.
        if (was.external && !now.external) wake()
        val here = drive.snapshot()
        val own = now.start?.let {
            abs(it.latitude - here.position.latitude) < SAME && abs(it.longitude - here.position.longitude) < SAME
        }
        if ("gps.start" in keys && own != true) {
            now.start?.let { start ->
                drive.place(start, now.headingDegrees)
                placed = true
                log("GPS car placed at ${start.latitude}, ${start.longitude}, heading ${now.headingDegrees}°")
            }
        } else if (keys.any { it == "gps.heading" || it == "gps.start" } &&
            headingText(here.car.headingDegrees) != headingText(now.headingDegrees)
        ) {
            drive.turn(now.headingDegrees)
            log("GPS car turned to ${now.headingDegrees}°")
        }
        if (keys.any { it in CAR_KEYS }) {
            drive.respec(now.driven)
            log("GPS car ${now.car.powerHp.roundToInt()} hp, ${now.car.massKg.roundToInt()} kg, ${now.car.handling.key} handling")
        }
        if ("gps.enabled" in keys) findStart()
    }

    /**
     * With the GPS on and the car nowhere, places it where Windows locates the PC and saves that as its start.
     *
     * One lookup runs at a time. A start set meanwhile wins; no answer leaves the car unplaced.
     */
    private fun findStart() {
        if (!settings.enabled || settings.start != null || placed || !looking.compareAndSet(false, true)) return
        lookup {
            try {
                when (val found = locate()) {
                    is LocationResult.Found -> if (!placed) {
                        drive.place(found.place, drive.snapshot().car.headingDegrees)
                        placed = true
                        guest.rebase()
                        log("GPS car placed where Windows locates this PC: ${found.place.latitude}, ${found.place.longitude}")
                        remember(drive.snapshot())
                    }
                    LocationResult.Denied -> log("GPS start not found: Windows does not share this PC's location")
                    LocationResult.Unknown -> log("GPS start not found: Windows found no position")
                }
            } finally {
                looking.set(false)
            }
        }
    }

    /** What the GPS page shows: the car's place and motion, the controls driving it, and what the iPhone asked for. */
    fun state(): Map<String, Any?> = drivingState(this)

    // The GPS page's last state. Status tick thread only.
    private var shown: Map<String, Any?>? = null

    /** Calls [changed] when the GPS page's [state] changed; the status tick calls it four times a second. */
    fun showPage(changed: () -> Unit) {
        val now = state()
        if (now == shown) return
        shown = now
        changed()
    }

    /** What the gauges show while gps.gauges.show is on, null when hidden. */
    fun gauges(): GaugeView? = dials.view()

    /** Saves where the car is for the next start; the app calls it on close. */
    fun close() = remember(drive.snapshot())

    private fun remember(snapshot: DriveSnapshot) {
        if (!placed || guest.active) return
        val place = String.format(Locale.ROOT, "%.5f, %.5f", snapshot.position.latitude, snapshot.position.longitude)
        runCatching { savePlace(mapOf("gps.start" to place, "gps.heading" to headingText(snapshot.car.headingDegrees))) }
            .onFailure { log("GPS car place not saved: $it") }
    }

    private fun headingText(degrees: Double) = (degrees.roundToInt() % 360 + 360).rem(360).toString()

    private companion object {
        /** Settings that rebuild the car: units set its top speed, the gauge style its redline. */
        val CAR_KEYS = setOf("gps.car.power.hp", "gps.car.mass.kg", "gps.car.handling", "gps.units", "gps.gauges.style")
        /** Matches the five decimals the place is saved with. */
        const val SAME = 1e-5
    }
}
