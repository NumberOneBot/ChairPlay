package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.CarDisplay
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The display's height in millimetres at 254 (owner 2026-12-16): a game's screen texels need not be square, and the
 * iPhone draws for the millimetres' shape; 0, as every writer before it left those bytes, follows the pixels.
 */
class TelemetryDisplayShapeTest {
    private fun buffer(): ByteBuffer = ByteBuffer.allocate(BridgeLayout.SIZE).order(ByteOrder.LITTLE_ENDIAN)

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
    fun `a record shorter than 256 bytes gives no height in millimetres, whatever lies at 254`() {
        val b = buffer().also { TelemetryRecord.write(record(CarDisplay(1024, 396, 196, heightMmGiven = 85)), it) }
        b.putShort(6, 253)
        assertEquals(0, TelemetryRecord.parse(b)!!.display!!.heightMmGiven)
    }
}
