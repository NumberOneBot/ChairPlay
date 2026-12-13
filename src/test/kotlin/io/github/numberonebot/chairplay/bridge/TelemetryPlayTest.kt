package io.github.numberonebot.chairplay.bridge

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The app's play (flag bit 16, owner 2026-12-13): a car's ignition on, for its music (BridgePause). */
class TelemetryPlayTest {
    private fun buffer(): ByteBuffer = ByteBuffer.allocate(BridgeLayout.SIZE).order(ByteOrder.LITTLE_ENDIAN)

    private fun record(play: Boolean) = TelemetryRecord(1, false, null, 0.0, 0.0, 0.0, 0.0, null, "Bridge test", position = false, play = play)

    @Test
    fun `telemetry carries the app's play in flag bit 16`() {
        for (play in listOf(true, false)) {
            val b = buffer().also { TelemetryRecord.write(record(play), it) }
            assertEquals(if (play) 1 shl 16 else 0, b.getInt(16) and (1 shl 16))
            assertEquals(play, TelemetryRecord.parse(b)!!.play)
        }
    }
}
