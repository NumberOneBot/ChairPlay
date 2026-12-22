package io.github.numberonebot.chairplay.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteOrder

class TelemetryRecordTest : TelemetryRecordFixture() {
    @Test
    fun `telemetry parses required and optional values`() {
        val t = TelemetryRecord.parse(telemetry(0b011))!!
        assertEquals(5, t.counter)
        assertEquals(false, t.paused)
        assertEquals(3, t.gear)
        assertEquals(13.9, t.speed, 0.0)
        assertEquals(270.0, t.headingDegrees, 0.0)
        assertEquals(50.45, t.latitude, 0.0)
        assertEquals(30.52, t.longitude, 0.0)
        assertEquals(2500.0, t.rpm!!, 0.0)
        assertEquals("SimHub", t.source)
        assertEquals(true, TelemetryRecord.parse(telemetry(0b100))!!.paused)
    }

    @Test
    fun `telemetry without optional flags has no rpm or gear`() {
        val t = TelemetryRecord.parse(telemetry(0))!!
        assertNull(t.rpm)
        assertNull(t.gear)
        assertNull(t.redline)
    }

    @Test
    fun `telemetry gives the redline at 60 with flag bit 3`() {
        assertEquals(7500.0, TelemetryRecord.parse(telemetry(0b1000))!!.redline!!, 0.0)
        assertNull(TelemetryRecord.parse(telemetry(0b0011))!!.redline)
    }

    // A redline no engine has is not given: the record still drives, only the gauges keep the GPS car's.
    @Test
    fun `telemetry ignores a redline no engine has`() {
        for (bad in listOf(Float.NaN, Float.POSITIVE_INFINITY, -7000f, 0f, 500f, 1000f, 20001f)) {
            val t = TelemetryRecord.parse(telemetry(0b1000).also { it.putFloat(60, bad) })
            assertNotNull("$bad", t)
            assertNull("$bad", t!!.redline)
        }
        assertEquals(1001.0, TelemetryRecord.parse(telemetry(0b1000).also { it.putFloat(60, 1001f) })!!.redline!!, 0.0)
        assertEquals(20000.0, TelemetryRecord.parse(telemetry(0b1000).also { it.putFloat(60, 20000f) })!!.redline!!, 0.0)
    }

    // The pedals and the wheel, appended at 96, 100 and 104, each with its own flag (bits 4, 5 and 6); the wheel as the
    // steering wheel's angle in degrees, as far round as the game turns it.
    @Test
    fun `telemetry gives the pedals and the wheel with their flags`() {
        fun inputs(flags: Int, throttle: Float, brake: Float, steer: Float) =
            telemetry(flags).also { it.putFloat(96, throttle); it.putFloat(100, brake); it.putFloat(104, steer) }
        val t = TelemetryRecord.parse(inputs(0b111_0000, 0.75f, 0.25f, -450f))!!
        assertEquals(0.75, t.throttle!!, 0.0)
        assertEquals(0.25, t.brake!!, 0.0)
        assertEquals(-450.0, t.steerDegrees!!, 0.0)
        val none = TelemetryRecord.parse(inputs(0, 0.75f, 0.25f, -450f))!!
        assertNull(none.throttle)
        assertNull(none.brake)
        assertNull(none.steerDegrees)
        // Pedals past their range stop at its ends, the wheel goes round past a turn; not a number, none is given, and
        // the record still drives.
        val wild = TelemetryRecord.parse(inputs(0b111_0000, 1.5f, -0.2f, 1080f))!!
        assertEquals(listOf(1.0, 0.0, 1080.0), listOf(wild.throttle, wild.brake, wild.steerDegrees))
        val nan = TelemetryRecord.parse(inputs(0b111_0000, Float.NaN, Float.POSITIVE_INFINITY, Float.NaN))
        assertNotNull(nan)
        assertEquals(listOf(null, null, null), listOf(nan!!.throttle, nan.brake, nan.steerDegrees))
    }

    // The car's top speed, m/s, appended at 108 with flag bit 7, for the speedometer's scale; not a number above 0, none.
    @Test
    fun `telemetry gives the top speed with flag bit 7`() {
        fun top(flags: Int, value: Float) = telemetry(flags).also { it.putFloat(108, value) }
        assertEquals(97.5, TelemetryRecord.parse(top(0b1000_0000, 97.5f))!!.topSpeed!!, 0.0)
        assertNull(TelemetryRecord.parse(top(0, 97.5f))!!.topSpeed)
        for (bad in listOf(Float.NaN, Float.POSITIVE_INFINITY, 0f, -10f)) {
            val t = TelemetryRecord.parse(top(0b1000_0000, bad))
            assertNotNull("$bad", t)
            assertNull("$bad", t!!.topSpeed)
        }
    }

    @Test
    fun `telemetry with another magic is not read`() {
        assertNull(TelemetryRecord.parse(telemetry(0, magic = 0)))
    }

    @Test
    fun `telemetry refuses values a GPS cannot be`() {
        val nanSpeed = telemetry(0).also { it.putDouble(24, Double.NaN) }
        val lat = telemetry(0).also { it.putDouble(40, 91.0) }
        val lon = telemetry(0).also { it.putDouble(48, -181.0) }
        val heading = telemetry(0).also { it.putDouble(32, Double.POSITIVE_INFINITY) }
        for (b in listOf(nanSpeed, lat, lon, heading)) assertNull(TelemetryRecord.parse(b))
        assertEquals(0.0, TelemetryRecord.parse(telemetry(0).also { it.putDouble(32, 360.0) })!!.headingDegrees, 0.0)
        assertEquals(270.0, TelemetryRecord.parse(telemetry(0).also { it.putDouble(32, -90.0) })!!.headingDegrees, 0.0)
    }

    // A record without bit 8 carries no position, for games without GPS coordinates.
    // Its speed, heading, latitude and longitude are not read, so whatever lies there cannot refuse it.
    @Test
    fun `telemetry without the position bit is read without a position`() {
        val t = TelemetryRecord.parse(telemetry(0, position = false).also { it.putDouble(40, Double.NaN) })!!
        assertFalse(t.position)
        assertEquals(5, t.counter)
        assertTrue(TelemetryRecord.parse(telemetry(0))!!.position)
    }

    // Bit 14 gives the speed without a place, for the gauges of games without GPS coordinates.
    @Test
    fun `telemetry gives the speed without a place with flag bit 14`() {
        fun gauges() = telemetry(GAUGES, position = false).also { it.putDouble(40, Double.NaN) }
        val t = TelemetryRecord.parse(gauges())!!
        assertTrue(t.gauges)
        assertFalse(t.position)
        assertEquals(13.9, t.speed, 0.0)
        assertEquals(listOf(0.0, 0.0, 0.0), listOf(t.headingDegrees, t.latitude, t.longitude))
        assertNull(TelemetryRecord.parse(gauges().also { it.putDouble(24, Double.NaN) }))
        assertFalse(TelemetryRecord.parse(telemetry(0))!!.gauges)
        val b = buffer()
        TelemetryRecord.write(t, b)
        assertEquals(t, TelemetryRecord.parse(b))
    }

    @Test
    fun `write then parse gives the record back`() {
        val r = TelemetryRecord(
            9, true, -1, -2.5, 90.0, -33.9, 151.2, 800.0, "Assetto Corsa", redline = 8250.0,
            throttle = 0.5, brake = 0.25, steerDegrees = -270.0, topSpeed = 83.25,
        )
        val b = buffer()
        TelemetryRecord.write(r, b)
        assertNotNull(TelemetryRecord.parse(b))
        assertEquals(r, TelemetryRecord.parse(b))
        assertEquals(8, b.order(ByteOrder.LITTLE_ENDIAN).getInt(16) and 8)
        assertEquals(8250f, b.getFloat(60), 0f)
        assertEquals(BridgeLayout.TELEMETRY_SIZE, b.getShort(6).toInt())
        val bare = r.copy(
            gear = null, rpm = null, paused = false, redline = null, throttle = null, brake = null, steerDegrees = null, topSpeed = null,
        )
        TelemetryRecord.write(bare, b)
        assertEquals(bare, TelemetryRecord.parse(b))
    }
}
