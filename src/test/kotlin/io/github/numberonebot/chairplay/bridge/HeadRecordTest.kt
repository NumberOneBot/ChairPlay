package io.github.numberonebot.chairplay.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class HeadRecordTest {
    private val pose = HeadPose(-0.1, 0.05, 0.02, 0.5, -0.25, 0.125)
    private val windows = CabWindows(-0.48, 1.9, -0.47, 0.26, -0.74, 0.21, CabinEq(-4.0, -8.0, -23.0, 500.0, 6500.0))

    private fun record(head: HeadPose? = pose, cab: CabWindows? = windows): ByteBuffer {
        val b = ByteBuffer.allocate(BridgeLayout.SIZE).order(ByteOrder.LITTLE_ENDIAN)
        TelemetryRecord.write(TelemetryRecord(1, false, null, 0.0, 0.0, 0.0, 0.0, null, "ETS2", position = false, head = head, windows = cab), b)
        return b
    }

    @Test
    fun `the head and the cab's windows come with their flags`() {
        val t = TelemetryRecord.parse(record())!!
        assertEquals(pose.x, t.head!!.x, 1e-6)
        assertEquals(pose.heading, t.head!!.heading, 1e-6)
        assertEquals(pose.roll, t.head!!.roll, 1e-6)
        assertEquals(windows.left, t.windows!!.left, 1e-6)
        assertEquals(windows.back, t.windows!!.back, 1e-6)
        assertEquals(windows.eq, t.windows!!.eq)
        val none = TelemetryRecord.parse(record(null, null))!!
        assertNull(none.head)
        assertNull(none.windows)
    }

    @Test
    fun `an older writer's short record gives neither`() {
        val b = record()
        b.putShort(6, 156)
        assertNull(TelemetryRecord.parse(b)!!.head)
        assertNull(TelemetryRecord.parse(b)!!.windows)
        b.putShort(6, 180)
        assertEquals(pose.y, TelemetryRecord.parse(b)!!.head!!.y, 1e-6)
        assertNull(TelemetryRecord.parse(b)!!.windows)
        b.putShort(6, 220)
        assertNull(TelemetryRecord.parse(b)!!.windows)
    }

    @Test
    fun `the cab's equalizer follows the game's bands, and one out of the game's ranges gives no windows`() {
        val eq = windows.eq
        assertEquals(-4.0, eq.decibels(50.0), 0.1)
        assertEquals(-8.0, eq.decibels(1800.0), 0.5)
        assertEquals(-23.0, eq.decibels(20000.0), 0.5)
        assertNull(TelemetryRecord.parse(record(cab = windows.copy(eq = eq.copy(highDb = -90.0))))!!.windows)
        assertNull(TelemetryRecord.parse(record(cab = windows.copy(eq = eq.copy(lowHz = 7000.0))))!!.windows)
        assertNull(TelemetryRecord.parse(record().also { it.putFloat(220, Float.NaN) })!!.windows)
    }

    @Test
    fun `a head not finite or far off, and windows that do not enclose it, are not given`() {
        assertNull(TelemetryRecord.parse(record().also { it.putFloat(156, Float.NaN) })!!.head)
        assertNull(TelemetryRecord.parse(record().also { it.putFloat(168, Float.POSITIVE_INFINITY) })!!.head)
        assertNull(TelemetryRecord.parse(record().also { it.putFloat(160, 5f) })!!.head)
        assertNull(TelemetryRecord.parse(record(cab = windows.copy(left = 0.2)))!!.windows)
        assertNull(TelemetryRecord.parse(record(cab = windows.copy(top = -0.5)))!!.windows)
        assertNull(TelemetryRecord.parse(record(cab = windows.copy(front = 0.5)))!!.windows)
        assertNull(TelemetryRecord.parse(record().also { it.putFloat(184, Float.NaN) })!!.windows)
    }
}
