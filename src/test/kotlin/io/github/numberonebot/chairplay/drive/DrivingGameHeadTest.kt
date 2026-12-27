package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.bridge.CabBox
import io.github.numberonebot.chairplay.bridge.CabinEq
import io.github.numberonebot.chairplay.bridge.CarSpeakers
import io.github.numberonebot.chairplay.bridge.HeadPose
import io.github.numberonebot.chairplay.bridge.HeadScene
import io.github.numberonebot.chairplay.bridge.TelemetryInput
import io.github.numberonebot.chairplay.bridge.TelemetryRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The player's head a game sends, which the music follows while the record is fresh. */
class DrivingGameHeadTest {
    private var now = 0L
    private val source = FakeTelemetrySource()
    // Values a float holds exactly, as the record carries them.
    private val pose = HeadPose(-0.125, 0.0, 0.0625, HeadPose.Axis(-0.5, 0.0, -1.0), HeadPose.Axis(0.0, 1.0, 0.0))
    private val windows = CabBox(-0.5, 1.875, -1.2, 0.8, -1.5, 1.0, CabinEq(-4.0, -8.0, -23.0, 640.0, 5120.0))
    private val speakers = CarSpeakers(HeadPose.Axis(-0.5, -0.35, -0.65), HeadPose.Axis(1.875, -0.35, -0.65))

    private fun record(counter: Int, head: HeadPose? = pose, sound: CarSpeakers? = speakers) = TelemetryRecord(
        counter, false, null, 10.0, 0.0, 0.0, 0.0, null, "Bridge test", position = false, gauges = false,
        head = head, cab = windows, speakers = sound,
    )

    private val driving = Driving(
        GpsSettings(false, start = GeoPoint(50.45, 30.52), external = true),
        nanoTime = { now },
        lookup = { it.run() },
        telemetry = { TelemetryInput(source, {}, { now }) },
    )

    private fun step(): Double? {
        driving.lookForGame()
        return driving.pass()
    }

    private fun found() {
        source.record = record(0)
        step()
        source.record = record(1)
        step()
    }

    @Test
    fun `a fresh record's head reaches the music with the speakers and the cab's box, and is read every frame`() {
        found()
        assertEquals(HeadScene(pose, speakers, windows), driving.game.head)
        assertEquals(DriveControl.FRAME_SECONDS, step()!!, 0.0)
    }

    @Test
    fun `a record without a head or speakers, a game gone quiet, or the switch off gives the music none`() {
        found()
        source.record = record(2, head = null)
        step()
        assertNull(driving.game.head)
        source.record = record(3, sound = null)
        step()
        assertNull(driving.game.head)
        source.record = record(4)
        step()
        now = 600_000_000L
        step()
        assertNull(driving.game.head)
        source.record = record(5)
        step()
        driving.saved(driving.settings.copy(external = false), setOf("bridge.telemetry"))
        step()
        assertNull(driving.game.head)
    }
}
