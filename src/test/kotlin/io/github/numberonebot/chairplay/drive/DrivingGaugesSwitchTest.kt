package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.bridge.TelemetryInput
import io.github.numberonebot.chairplay.bridge.TelemetryRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The gauges by gps.gauges.show alone, and a game's telemetry reaching them with the GPS off. */
class DrivingGaugesSwitchTest {
    private var now = 0L
    private val source = FakeTelemetrySource()

    private fun driving(settings: GpsSettings) = Driving(
        settings, nanoTime = { now }, lookup = { it.run() }, telemetry = { TelemetryInput(source, {}, { now }) },
    )

    @Test
    fun `the gauges show by their switch alone`() {
        val off = driving(GpsSettings(false, gaugesShown = true))
        assertNotNull(off.gauges())
        assertEquals(false, off.control.keyboard)
        val on = driving(GpsSettings(true, gaugesShown = false))
        on.toggleKeyboard()
        assertNull(on.gauges())
    }

    @Test
    fun `a game's speed, rpm and gear reach the gauges with the GPS off`() {
        val driving = driving(GpsSettings(false, gaugesShown = true, external = true))
        fun record(counter: Int) = TelemetryRecord(
            counter = counter, paused = false, gear = 3, speed = 20.0, headingDegrees = 135.0,
            latitude = 48.85, longitude = 2.29, rpm = 4200.0, source = "AC",
        )
        source.record = record(0)
        driving.lookForGame()
        driving.pass()
        now += 16_666_667L
        source.record = record(1)
        driving.lookForGame()
        driving.pass()
        val view = driving.gauges()!!
        assertEquals(72.0, view.speedKmh, 1e-6)
        assertEquals(4200.0, view.rpm, 1.0)
        assertEquals("D3", view.gear)
        assertEquals(false, driving.control.keyboard)
    }
}
