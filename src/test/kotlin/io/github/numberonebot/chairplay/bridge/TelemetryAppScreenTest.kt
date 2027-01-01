package io.github.numberonebot.chairplay.bridge

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The app's own screen offered (flag bit 21), the third that the car screen key goes round (BridgeScreen). */
class TelemetryAppScreenTest {
    @Test
    fun `telemetry carries the app's own screen in flag bit 21`() {
        for (on in listOf(true, false)) {
            val record = TelemetryRecord(1, false, null, 0.0, 0.0, 0.0, 0.0, null, "Bridge test", position = false, appScreen = on)
            val b = ByteBuffer.allocate(BridgeLayout.TELEMETRY_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            TelemetryRecord.write(record, b)
            assertEquals(if (on) 1 shl 21 else 0, b.getInt(16) and (1 shl 21))
            assertEquals(on, TelemetryRecord.parse(b)!!.appScreen)
        }
    }
}
