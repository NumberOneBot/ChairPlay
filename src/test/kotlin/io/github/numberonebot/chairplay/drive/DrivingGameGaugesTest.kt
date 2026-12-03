package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.bridge.TelemetryInput
import io.github.numberonebot.chairplay.bridge.TelemetryRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * A game sending the gauges without a place (flag bit 14, owner 2026-12-03): its speed, rpm, gear, and pedals on the
 * gauges, with the GPS on or off, and the GPS car standing where it is.
 */
class DrivingGameGaugesTest {
    private val kyiv = GeoPoint(50.4501, 30.5234)
    private var now = 0L
    private val source = FakeTelemetrySource()
    private var counter = 0
    // The gamepad's right trigger, -1 let go.
    private var throttle = -1f
        set(value) { field = value; current.control.axes = padAxes(floatArrayOf(0f, 0f, 0f, 0f, -1f, value)) }
    private lateinit var current: Driving

    private fun record() = TelemetryRecord(
        counter = counter++, paused = false, gear = 3, speed = 20.0, headingDegrees = 0.0, latitude = 0.0, longitude = 0.0,
        rpm = 4200.0, source = "ETS2", redline = 9000.0, throttle = 0.8, brake = 0.1, steerDegrees = -450.0, topSpeed = 100.0,
        position = false, gauges = true,
    )

    // Drive mode on, the gauges shown, and a game found.
    private fun driving(enabled: Boolean = true): Driving {
        current = Driving(
            GpsSettings(enabled, gaugesShown = true, start = kyiv, external = true),
            nanoTime = { now },
            lookup = { it.run() },
            telemetry = { TelemetryInput(source, {}, { now }) },
        )
        current.toggleKeyboard()
        source.record = record()
        current.lookForGame()
        current.pass()
        return current
    }

    private fun Driving.sent(): GaugeView {
        now += 16_666_667L
        source.record = record()
        lookForGame()
        pass()
        return gauges()!!
    }

    private fun assertGame(view: GaugeView) {
        assertEquals(72.0, view.speedKmh, 1e-9)
        assertEquals(4200.0, view.rpm, 0.0)
        assertEquals("D3", view.gear)
        assertEquals(0.8, view.throttle, 1e-6)
        assertEquals(0.1, view.brake, 1e-6)
        assertEquals(Math.toRadians(-450.0), wheelTurn(view.wheelMode, view.headingDegrees, view.steer), 1e-6)
        assertEquals(GaugeScale.tachometer(9000.0), view.tachometer)
        assertEquals(380.0, view.speedometer.max, 0.0)
        assertEquals(kyiv, view.position)
    }

    @Test
    fun `the game drives the gauges, not the GPS car`() {
        val driving = driving()
        assertGame(driving.sent())
        assertFalse(driving.drive.moving)
        assertEquals(kyiv, driving.drive.snapshot().position)
    }

    // The owner's case: ETS2 without coordinates, the GPS off.
    @Test
    fun `the GPS off, the game drives the gauges`() {
        val driving = driving(enabled = false)
        assertGame(driving.sent())
        assertEquals(kyiv, driving.drive.snapshot().position)
    }

    // While the game sends, its record wins over the gamepad: the car stays where it is.
    @Test
    fun `the gamepad drives neither the gauges nor the car while the game sends`() {
        val driving = driving()
        throttle = 1f
        repeat(60) { driving.sent() }
        assertGame(driving.gauges()!!)
        assertFalse(driving.drive.moving)
        assertEquals(kyiv, driving.drive.snapshot().position)
    }

    // A game quiet for half a second gives the gauges back to the car, which stands.
    @Test
    fun `a quiet game gives the gauges back to the car`() {
        val driving = driving()
        driving.sent()
        now += 1_000_000_000L
        driving.pass()
        assertEquals(0.0, driving.gauges()!!.speedKmh, 0.0)
    }
}
