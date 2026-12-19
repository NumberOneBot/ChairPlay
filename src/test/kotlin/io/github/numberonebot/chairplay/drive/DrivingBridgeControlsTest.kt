package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.bridge.BridgeTouch
import io.github.numberonebot.chairplay.bridge.GameControls
import io.github.numberonebot.chairplay.bridge.GameTouch
import io.github.numberonebot.chairplay.bridge.TelemetryInput
import io.github.numberonebot.chairplay.bridge.TelemetryRecord
import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.phone.Dock
import io.github.numberonebot.chairplay.phone.KnobInput
import io.github.numberonebot.chairplay.phone.TouchPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A game's controls through the telemetry file while bridge.telemetry is on, whatever the GPS does (owner, 2026-11-24);
 * DrivingExternalTest covers the car a game's position drives.
 */
class DrivingBridgeControlsTest {
    private val kyiv = GeoPoint(50.4501, 30.5234)
    private val paris = GeoPoint(48.85, 2.29)
    private var now = 0L
    private val source = FakeTelemetrySource()
    private val sent = mutableListOf<Control>()

    private fun record(counter: Int, buttons: Int = 0, knob: Int = 0, position: Boolean = false, paused: Boolean = false) =
        TelemetryRecord(
            counter = counter, paused = paused, gear = null, speed = 20.0, headingDegrees = 135.0,
            latitude = paris.latitude, longitude = paris.longitude, rpm = null, source = "Bridge test",
            position = position, controls = GameControls(buttons, knob, 0, 0),
        )

    private val on = GpsSettings(true, start = kyiv, external = true)

    private fun driving(settings: GpsSettings = on) = Driving(
        settings,
        nanoTime = { now },
        lookup = { it.run() },
        telemetry = { TelemetryInput(source, {}, { now }) },
    ).also { it.game.controls.send = { control -> sent += control } }

    private fun at(seconds: Double) { now = (seconds * 1e9).toLong() }

    /** The status tick's look for a game, then a pass of the window loop. */
    private fun Driving.step(): Double? {
        lookForGame()
        return pass()
    }

    /** A game found and its first news read: where it stands, from which its next records count. */
    private fun Driving.found(): Driving = also {
        source.record = record(0)
        it.step()
        source.record = record(1)
        it.step()
    }

    @Test
    fun `a game's controls work with the GPS off`() {
        val driving = driving(on.copy(enabled = false)).found()
        source.record = record(2, buttons = SELECT, position = true)
        driving.step()
        assertEquals(listOf(Control.Knob(KnobInput(select = true), false)), sent)
    }

    @Test
    fun `a record with no position sends its controls and leaves the car alone`() {
        val driving = driving().found()
        source.record = record(2, knob = 2)

        driving.step()
        assertEquals(listOf(Control.Knob(KnobInput(wheel = 2), true)), sent)
        assertEquals(kyiv, driving.drive.snapshot().position)
        assertFalse(driving.drive.moving)
    }

    // In a game's pause menu the controls are what is wanted most: they are read 60 times a second there too.
    @Test
    fun `a paused game's controls are read every frame`() {
        val driving = driving().found()
        at(0.1)
        source.record = record(2, paused = true)

        assertEquals(DriveControl.FRAME_SECONDS, driving.step()!!, 0.0)
    }

    // A game gone quiet for half a second, its writer stopped or stuck, cannot leave select held.
    @Test
    fun `a game gone quiet lets go of the knob`() {
        val driving = driving().found()
        source.record = record(2, buttons = SELECT)
        driving.step()
        sent.clear()
        at(0.6)

        driving.step()
        assertEquals(listOf(Control.Knob(KnobInput(), false)), sent)
    }

    @Test
    fun `the switch off lets go of the knob`() {
        val driving = driving().found()
        source.record = record(2, buttons = BACK)
        driving.step()
        sent.clear()

        driving.saved(on.copy(external = false), setOf("bridge.telemetry"))
        driving.step()
        assertEquals(listOf(Control.Knob(KnobInput(), false)), sent)
        assertEquals(1, source.closes)
    }

    // The GPS turned off keeps the game reading, its controls going on.
    @Test
    fun `the GPS off keeps reading the game`() {
        val driving = driving().found()
        source.record = record(2, position = true)
        driving.step()
        assertEquals(paris, driving.drive.snapshot().position)

        driving.saved(on.copy(enabled = false), setOf("gps.enabled"))
        driving.step()
        assertEquals(0, source.closes)
        source.record = record(3, buttons = HOME, position = true)
        driving.step()
        assertTrue(Control.Knob(KnobInput(home = true), false) in sent)
    }

    // A game's look goes to the app once per change, paused too; a record without it, the game quiet for half a second,
    // or the switch off gives it back (null), as the knob is let go.
    @Test
    fun `a game's theme is told once per change and given back`() {
        val themes = mutableListOf<Boolean?>()
        val driving = driving(on.copy(enabled = false)).also { it.game.theme = { dark -> themes += dark } }.found()
        for ((counter, dark) in listOf(true, true, false, null, true).withIndex()) {
            source.record = record(counter + 2, paused = true).copy(dark = dark)
            driving.step()
        }
        at(0.6)
        driving.step()
        source.record = record(7).copy(dark = false)
        driving.step()
        driving.saved(on.copy(enabled = false, external = false), setOf("bridge.telemetry"))
        driving.step()

        assertEquals(listOf(true, false, null, true, null, false, null), themes)
    }

    // A game's input profile goes to the app once per change; a record without it or the game quiet for half a second
    // gives it back (null), as its look (owner, 2026-12-11).
    @Test
    fun `a game's input profile is told once per change and given back`() {
        val profiles = mutableListOf<String?>()
        val driving = driving(on.copy(enabled = false)).also { it.game.profile = { name, _ -> profiles += name } }.found()
        for ((counter, name) in listOf("ETS2", "ETS2", null, "ATS").withIndex()) {
            source.record = record(counter + 2).copy(profile = name)
            driving.step()
        }
        at(0.6)
        driving.step()

        assertEquals(listOf("ETS2", null, "ATS", null), profiles)
    }

    // A profile held over the game's (its cockpit cursor's, owner 2026-12-12) goes with it, once per change of either.
    @Test
    fun `a profile held over the game's is told with it, once per change`() {
        val told = mutableListOf<Pair<String?, String?>>()
        val driving = driving(on.copy(enabled = false)).also { it.game.profile = { name, over -> told += name to over } }.found()
        for ((counter, over) in listOf(null, "ETS2 Cursor", "ETS2 Cursor", null).withIndex()) {
            source.record = record(counter + 2).copy(profile = "ETS2", profileOver = over)
            driving.step()
        }

        assertEquals(listOf("ETS2" to null, "ETS2" to "ETS2 Cursor", "ETS2" to null), told)
    }

    // bridge.telemetry off while a game holds its profile gives it back, as the look (owner, 2026-12-11: it stayed held).
    @Test
    fun `turning the telemetry off gives the game's input profile back`() {
        val profiles = mutableListOf<String?>()
        val driving = driving(on.copy(enabled = false)).also { it.game.profile = { name, _ -> profiles += name } }.found()
        source.record = record(2).copy(profile = "ETS2")
        driving.step()
        driving.saved(on.copy(enabled = false, external = false), setOf("bridge.telemetry"))
        driving.step()

        assertEquals(listOf("ETS2", null), profiles)
    }

    // A game's finger works paused too; a record without it, the game quiet for half a second, or the switch off lifts
    // it, as the knob is let go.
    @Test
    fun `a game's touch is lifted as the knob is let go`() {
        val touches = mutableListOf<TouchPoint>()
        val driving = driving(on.copy(enabled = false)).also { it.game.touch.send = { point -> touches += point } }.found()
        fun touch(counter: Int, touch: GameTouch?) {
            source.record = record(counter, paused = true).copy(touch = touch)
            driving.step()
        }
        touch(2, GameTouch(0.5, 0.5, true))
        touch(3, null)
        touch(4, GameTouch(0.25, 0.375, true))
        at(0.6)
        driving.step()
        touch(5, GameTouch(0.75, 0.875, true))
        driving.saved(on.copy(enabled = false, external = false), setOf("bridge.telemetry"))
        driving.step()

        fun point(x: Double, y: Double, down: Boolean) = TouchPoint(BridgeTouch.ID, x, y, down)
        assertEquals(
            listOf(0.5 to 0.5, 0.25 to 0.375, 0.75 to 0.875).flatMap { (x, y) -> listOf(point(x, y, true), point(x, y, false)) },
            touches,
        )
    }

    // A game's car display goes to the app once per change, of its driving side or dock alone too, the GPS on or off:
    // the app reconnects for each. A record without one (the game gone, or Bridge's own for the preview's mouse) tells
    // null once, and the display after it is told again.
    @Test
    fun `a game's car display is told once per change, and its end once`() {
        val shown = mutableListOf<CarDisplay?>()
        val driving = driving(on.copy(enabled = false)).also { it.game.display = { display -> shown += display } }.found()
        val small = CarDisplay(800, 480, 180, rightHandDrive = false, dock = Dock.AUTO)
        val large = CarDisplay(1280, 720, 300, rightHandDrive = false, dock = Dock.AUTO)
        val docked = large.copy(rightHandDrive = true, dock = Dock.BOTTOM)
        for ((counter, display) in listOf(small, small, large, docked, null, null, docked).withIndex()) {
            source.record = record(counter + 2).copy(display = display)
            driving.step()
        }

        assertEquals(listOf(small, large, docked, null, docked), shown)
    }

    private companion object {
        const val SELECT = 1 shl 4
        const val BACK = 1 shl 5
        const val HOME = 1 shl 6
    }
}
