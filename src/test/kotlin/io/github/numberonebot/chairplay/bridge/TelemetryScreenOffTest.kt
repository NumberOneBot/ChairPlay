package io.github.numberonebot.chairplay.bridge

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The cab's screen off (flag bit 19, owner 2026-12-16): the car switched off, its screen dark (ScreenGate). */
class TelemetryScreenOffTest {
    private fun buffer(): ByteBuffer = ByteBuffer.allocate(BridgeLayout.SIZE).order(ByteOrder.LITTLE_ENDIAN)

    private fun record(off: Boolean) = TelemetryRecord(1, false, null, 0.0, 0.0, 0.0, 0.0, null, "Bridge test", position = false, screenOff = off)

    @Test
    fun `telemetry carries the cab's screen off in flag bit 19`() {
        for (off in listOf(true, false)) {
            val b = buffer().also { TelemetryRecord.write(record(off), it) }
            assertEquals(if (off) 1 shl 19 else 0, b.getInt(16) and (1 shl 19))
            assertEquals(off, TelemetryRecord.parse(b)!!.screenOff)
        }
    }
}
