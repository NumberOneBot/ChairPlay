package io.github.numberonebot.chairplay.platform

import io.github.numberonebot.chairplay.bridge.FrameSink
import io.github.numberonebot.chairplay.bridge.TelemetrySource

/**
 * Data shared with games on this PC: the picture, and the telemetry a game writes.
 *
 * The picture goes out as a shared texture with a status file.
 *
 * The names and layout are in docs/INTEGRATIONS.md. The system's library loads when the sink or source first opens.
 */
internal interface GameBridge {
    /** Where the main screen's picture is published. */
    val frames: FrameSink

    /** Where a game's telemetry record is read from. */
    val telemetry: TelemetrySource
}
