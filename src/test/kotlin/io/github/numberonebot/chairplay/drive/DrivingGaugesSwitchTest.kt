package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.bridge.TelemetryInput
import io.github.numberonebot.chairplay.bridge.TelemetryRecord
import io.github.numberonebot.chairplay.platform.LocationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    // With the GPS off, a game leaving or the app closing saves nothing and keeps the user's start.
    // Without a start, turning the GPS on still locates the PC.
    @Test
    fun `a game with the GPS off saves no place and keeps the start`() {
        val start = GeoPoint(50.45, 30.52)
        val saved = mutableListOf<Map<String, String>>()
        val located = GeoPoint(10.0, 20.0)
        val driving = Driving(
            GpsSettings(false, start = start, gaugesShown = true, external = true), nanoTime = { now }, lookup = { it.run() },
            locate = { LocationResult.Found(located) }, telemetry = { TelemetryInput(source, {}, { now }) },
        )
        driving.savePlace = { saved += it }
        fun record(counter: Int) = TelemetryRecord(
            counter = counter, paused = false, gear = 3, speed = 20.0, headingDegrees = 135.0,
            latitude = 48.85, longitude = 2.29, rpm = 4200.0, source = "AC",
        )
        for (n in 0..1) {
            now += 16_666_667L
            source.record = record(n)
            driving.lookForGame()
            driving.pass()
        }
        driving.saved(driving.settings.copy(external = false), setOf("bridge.telemetry"))
        driving.pass()
        driving.close()
        // close() saves the car's own place: the start itself, never the game's.
        assertTrue(saved.all { it["gps.start"] == "50.45000, 30.52000" })
        assertEquals(start, driving.drive.snapshot().position)

        val none = Driving(
            GpsSettings(false, external = true), nanoTime = { now }, lookup = { it.run() },
            locate = { LocationResult.Found(located) }, telemetry = { TelemetryInput(source, {}, { now }) },
        )
        for (n in 2..3) {
            now += 16_666_667L
            source.record = record(n)
            none.lookForGame()
            none.pass()
        }
        none.saved(none.settings.copy(enabled = true), setOf("gps.enabled"))
        assertEquals(located, none.drive.snapshot().position)
    }

    // The GPS on but not live, no start, a game driving: the PC's location found meanwhile is the start, never 0, 0.
    @Test
    fun `a start found while a game drives with the GPS not live is what the car goes back to`() {
        val located = GeoPoint(10.0, 20.0)
        val saved = mutableListOf<Map<String, String>>()
        var lookup: Runnable? = null
        val driving = Driving(
            GpsSettings(true, external = true), nanoTime = { now }, lookup = { lookup = it },
            locate = { LocationResult.Found(located) }, telemetry = { TelemetryInput(source, {}, { now }) },
        )
        driving.live = { false }
        driving.savePlace = { saved += it }
        fun step(n: Int) {
            now += 16_666_667L
            source.record = TelemetryRecord(
                counter = n, paused = false, gear = 3, speed = 20.0, headingDegrees = 135.0,
                latitude = 48.85, longitude = 2.29, rpm = 4200.0, source = "AC",
            )
            driving.lookForGame()
            driving.pass()
        }
        driving.saveTo { saved += it }
        step(0)
        step(1)
        lookup!!.run()
        driving.saved(driving.settings.copy(external = false), setOf("bridge.telemetry"))
        driving.pass()
        driving.close()
        assertEquals(located, driving.drive.snapshot().position)
        assertTrue(saved.none { it["gps.start"]!!.startsWith("0.00000") })
    }
}
