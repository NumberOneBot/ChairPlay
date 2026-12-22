package io.github.numberonebot.chairplay.bridge

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** What the telemetry record tests share: a buffer as big as the record, text in it, a record with given flags, and the flags. */
abstract class TelemetryRecordFixture {
    protected fun buffer(): ByteBuffer = ByteBuffer.allocate(BridgeLayout.TELEMETRY_SIZE).order(ByteOrder.LITTLE_ENDIAN)

    protected fun text(b: ByteBuffer, at: Int, s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        for (i in bytes.indices) b.put(at + i, bytes[i])
    }

    /** A record with a position (flag bit 8) unless [position] is false, and the other [flags]. */
    protected fun telemetry(flags: Int, magic: Int = BridgeLayout.TELEMETRY_MAGIC, position: Boolean = true): ByteBuffer {
        val b = buffer()
        b.putInt(0, magic)
        b.putShort(4, 1)
        b.putShort(6, 96)
        b.putInt(12, 5)
        b.putInt(16, if (position) flags or POSITION else flags)
        b.putInt(20, 3)
        b.putDouble(24, 13.9)
        b.putDouble(32, 270.0)
        b.putDouble(40, 50.45)
        b.putDouble(48, 30.52)
        b.putFloat(56, 2500f)
        b.putFloat(60, 7500f)
        text(b, 64, "SimHub")
        return b
    }

    protected companion object {
        const val POSITION = 256
        const val CONTROLS = 512
        const val DISPLAY = 1024
        const val THEME = 2048
        const val DARK = 4096
        const val TOUCH = 8192
        const val GAUGES = 16384
        const val PROFILE = 32768
    }
}
