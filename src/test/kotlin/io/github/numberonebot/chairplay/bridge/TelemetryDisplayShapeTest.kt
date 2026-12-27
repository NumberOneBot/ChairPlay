package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.phone.Dock
import io.github.numberonebot.chairplay.phone.TouchMode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The display's touchscreen in the options at 140, its frame rate at 360, and its height in millimetres at 254: a game's screen texels need not be square.
 * The iPhone draws for the millimetres' shape; 0, as older writers leave those bytes, follows the pixels.
 */
class TelemetryDisplayShapeTest {
    private fun buffer(): ByteBuffer = ByteBuffer.allocate(BridgeLayout.TELEMETRY_SIZE).order(ByteOrder.LITTLE_ENDIAN)

    private fun record(display: CarDisplay) =
        TelemetryRecord(1, false, null, 0.0, 0.0, 0.0, 0.0, null, "Bridge test", position = false, display = display)

    @Test
    fun `the display's height in millimetres goes through the record, and 0 follows the pixels`() {
        val daf = CarDisplay(1024, 396, 196, heightMmGiven = 85)
        val b = buffer().also { TelemetryRecord.write(record(daf), it) }
        assertEquals(85, b.getShort(254).toInt())
        assertEquals(85, TelemetryRecord.parse(b)!!.display!!.heightMm)
        b.putShort(254, 0)
        assertEquals(76, TelemetryRecord.parse(b)!!.display!!.heightMm)  // 196 x 396 / 1024
    }

    @Test
    fun `the frame rate goes through the record, and one ChairPlay cannot ask for is none`() {
        val b = buffer().also { TelemetryRecord.write(record(CarDisplay(1024, 396, 196, fps = 30)), it) }
        assertEquals(30, b.getShort(360).toInt())
        assertEquals(30, TelemetryRecord.parse(b)!!.display!!.fps)
        for (none in listOf(0, 29, 61)) {
            b.putShort(360, none.toShort())
            assertEquals(null, TelemetryRecord.parse(b)!!.display!!.fps)
        }
        b.putShort(360, 30)
        b.putShort(6, 361)
        assertEquals(null, TelemetryRecord.parse(b)!!.display!!.fps)
    }

    // Bits 5-6 of the options: 0 says nothing, as in the records from before them; then swipe, tap, no touch.
    @Test
    fun `the touchscreen goes through the record, and without its bits the record says nothing of it`() {
        for ((bits, touch) in listOf(0 to null, 32 to TouchMode.SWIPE, 64 to TouchMode.TAP, 96 to TouchMode.NONE)) {
            val b = buffer().also { TelemetryRecord.write(record(CarDisplay(1024, 396, 196, dock = Dock.DRIVER, touch = touch)), it) }
            assertEquals(2 or bits, b.getInt(140))
            assertEquals(touch, TelemetryRecord.parse(b)!!.display!!.touch)
        }
    }

    @Test
    fun `a record shorter than 256 bytes gives no height in millimetres, whatever lies at 254`() {
        val b = buffer().also { TelemetryRecord.write(record(CarDisplay(1024, 396, 196, heightMmGiven = 85)), it) }
        b.putShort(6, 253)
        assertEquals(0, TelemetryRecord.parse(b)!!.display!!.heightMmGiven)
    }
}
