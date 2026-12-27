package io.github.numberonebot.chairplay.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The head (flag bit 17, floats at 200), the cab's box (bit 18, mm at 236) and the speakers (bit 20, mm at 362). */
class HeadRecordTest {
    private val pose = HeadPose.turned(-0.1, 0.05, 0.02, 0.5, -0.25, 0.125)
    // Crossovers on twelfth-octave steps (10 Hz * 2^(72/12), * 2^(108/12)), so they come back exact.
    private val cab = CabBox(-0.48, 1.9, -1.2, 0.8, -1.5, 1.0, CabinEq(-4.0, -8.0, -23.0, 640.0, 5120.0))
    private val speakers = CarSpeakers(HeadPose.Axis(-0.48, -0.35, -0.65), HeadPose.Axis(1.9, -0.35, -0.65))

    private fun record(head: HeadPose? = pose, box: CabBox? = cab, sound: CarSpeakers? = speakers): ByteBuffer {
        val b = ByteBuffer.allocate(BridgeLayout.TELEMETRY_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        TelemetryRecord.write(TelemetryRecord(1, false, null, 0.0, 0.0, 0.0, 0.0, null, "Bridge test", position = false, head = head, cab = box, speakers = sound), b)
        return b
    }

    // The head looks by vectors; ETS2's angles turn into them, and at rest they are the cab's own axes.
    @Test
    fun `angles turn into where the head looks and its top, and none into rest`() {
        val rest = HeadPose.turned(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        assertEquals(-1.0, rest.forward.z, 1e-12)
        assertEquals(1.0, rest.up.y, 1e-12)
        val left = HeadPose.turned(0.0, 0.0, 0.0, Math.PI / 2, 0.0, 0.0)
        assertEquals(-1.0, left.forward.x, 1e-9) // looking left
        val up = HeadPose.turned(0.0, 0.0, 0.0, 0.0, Math.PI / 6, 0.0)
        assertEquals(0.5, up.forward.y, 1e-9) // 30 degrees up
        val rolled = HeadPose.turned(0.0, 0.0, 0.0, 0.0, 0.0, Math.PI / 2)
        assertEquals(-1.0, rolled.up.x, 1e-9) // its top to the left, counterclockwise from behind
    }

    @Test
    fun `a head looking nowhere is no head`() {
        val b = record(head = HeadPose.REST.copy(forward = HeadPose.Axis(0.0, 0.0, 0.0)))
        assertNull(TelemetryRecord.parse(b)!!.head)
    }

    @Test
    fun `the head and the cab's box come with their flags`() {
        val t = TelemetryRecord.parse(record())!!
        assertEquals(pose.x, t.head!!.x, 1e-6)
        assertEquals(pose.forward.x, t.head!!.forward.x, 1e-6)
        assertEquals(pose.forward.z, t.head!!.forward.z, 1e-6)
        assertEquals(pose.up.x, t.head!!.up.x, 1e-6)
        assertEquals(cab.left, t.cab!!.left, 1e-9)
        assertEquals(cab.back, t.cab!!.back, 1e-9)
        assertEquals(cab.eq.lowHz, t.cab!!.eq.lowHz, 1e-9)
        assertEquals(cab.eq.highHz, t.cab!!.eq.highHz, 1e-9)
        assertEquals(cab.eq.highDb, t.cab!!.eq.highDb, 0.0)
        val none = TelemetryRecord.parse(record(null, null))!!
        assertNull(none.head)
        assertNull(none.cab)
    }

    @Test
    fun `the speakers come with their flag, in a record long enough, away from the head's default place`() {
        assertEquals(speakers, TelemetryRecord.parse(record())!!.speakers)
        assertNull(TelemetryRecord.parse(record(sound = null))!!.speakers)
        assertNull(TelemetryRecord.parse(record().also { it.putShort(6, 362) })!!.speakers)
        assertNull(TelemetryRecord.parse(record(sound = speakers.copy(right = HeadPose.Axis(0.0, 0.0, 0.0))))!!.speakers)
    }

    // The box goes in whole millimetres, its crossovers to the nearest twelfth of an octave.
    @Test
    fun `the box keeps millimetres and its crossovers the nearest twelfth of an octave`() {
        val t = TelemetryRecord.parse(record(box = cab.copy(left = -0.4567, eq = cab.eq.copy(lowHz = 500.0))))!!
        assertEquals(-0.457, t.cab!!.left, 1e-9)
        assertEquals(507.97, t.cab!!.eq.lowHz, 0.01)
    }

    @Test
    fun `a shorter record gives neither`() {
        val b = record()
        b.putShort(6, 200)
        assertNull(TelemetryRecord.parse(b)!!.head)
        assertNull(TelemetryRecord.parse(b)!!.cab)
        b.putShort(6, 236)
        assertEquals(pose.y, TelemetryRecord.parse(b)!!.head!!.y, 1e-6)
        assertNull(TelemetryRecord.parse(b)!!.cab)
    }

    @Test
    fun `the cab's equalizer follows the game's bands, and one out of the game's ranges gives no box`() {
        val eq = cab.eq
        assertEquals(-4.0, eq.decibels(50.0), 0.1)
        assertEquals(-8.0, eq.decibels(1800.0), 0.5)
        assertEquals(-23.0, eq.decibels(20000.0), 0.5)
        assertNull(TelemetryRecord.parse(record(box = cab.copy(eq = eq.copy(highDb = -90.0))))!!.cab)
        assertNull(TelemetryRecord.parse(record(box = cab.copy(eq = eq.copy(lowHz = 7000.0))))!!.cab)
    }

    // A game's camera is the head too, behind the car or 90 m off for a cinematic view.
    @Test
    fun `a head up to 1000 m off is given, further is not`() {
        assertEquals(90.0, TelemetryRecord.parse(record().also { it.putFloat(208, 90f) })!!.head!!.z, 1e-6)
        assertNull(TelemetryRecord.parse(record().also { it.putFloat(208, 1001f) })!!.head)
    }

    @Test
    fun `a head not finite or far off, and a box that does not hold it, are not given`() {
        assertNull(TelemetryRecord.parse(record().also { it.putFloat(200, Float.NaN) })!!.head)
        assertNull(TelemetryRecord.parse(record().also { it.putFloat(212, Float.POSITIVE_INFINITY) })!!.head)
        assertNull(TelemetryRecord.parse(record().also { it.putFloat(204, 2000f) })!!.head)
        assertNull(TelemetryRecord.parse(record(box = cab.copy(left = 0.2)))!!.cab)
        assertNull(TelemetryRecord.parse(record(box = cab.copy(top = -0.5)))!!.cab)
        assertNull(TelemetryRecord.parse(record(box = cab.copy(front = 0.5)))!!.cab)
    }
}
