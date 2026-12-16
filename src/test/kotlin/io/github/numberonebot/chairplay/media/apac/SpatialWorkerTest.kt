package io.github.numberonebot.chairplay.media.apac

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

class SpatialWorkerTest {
    @Test fun `seek anchor supersedes the paused device position before the next packet arrives`() {
        val worker = SpatialWorker({ TestSpatialDevice() }, { SpatialDecoder(null, it) }, { 1f }, { 1f }, {}, emptyMap())
        ApapStreamSource(ByteArray(32), worker).use { source ->
            source.retainFrom(1024)
            source.begin()
            source.pause()
            source.retainFrom(8192)
            assertEquals(8192L, source.position)
        }
    }
    @Test fun `pause replay keeps decoded tail and decoder state while flush cancels old output`() {
        val devices = CopyOnWriteArrayList<TestSpatialDevice>()
        var decodes = 0
        val worker = SpatialWorker({ TestSpatialDevice().also(devices::add) },
            { object : SpatialPacketDecoder {
                override fun decode(unit: ApapAccessUnit): SpatialDecoded {
                    decodes++
                    return SpatialDecoded(SpatialCodec.APAC, 6, ShortArray(1024 * 2) { unit.sequence.toShort() })
                }
                override fun discontinuity() {}
                override fun close() {}
            } }, { 1f }, { 1f }, {}, emptyMap(), startDelayNs = 0)
        val first = unit(1, 0)
        val second = unit(2, 1024)
        try {
            worker.begin(null)
            worker.push(first)
            worker.push(second)
            await { devices.firstOrNull()?.samples?.size == 2 }
            assertEquals(2, decodes)
            devices[0].position.set(512)
            await { worker.position == 512L }
            worker.pause()
            assertTrue(devices[0].closed)
            worker.begin(512)
            worker.push(first)
            worker.push(second)
            await { devices.size == 2 && devices[1].samples.size == 2 }
            assertEquals(2, decodes)
            assertEquals(512 * 2, devices[1].samples[0].size)
            assertEquals(1024 * 2, devices[1].samples[1].size)
            worker.pause()
            worker.begin(2048)
            worker.push(unit(3, 2048))
            worker.push(unit(4, 3072))
            await { devices.size == 3 && devices[2].samples.size == 2 }
            // As DiPlay's applyFadeIn, a device's first 10 ms rise from silence; what follows plays whole.
            assertEquals(0.toShort(), devices[2].samples[0][0])
            assertTrue(devices[2].samples[0].drop(480 * 2 - 2).all { it == 3.toShort() })
            assertTrue(devices[2].samples[1].all { it == 4.toShort() })
        } finally { worker.close() }
        assertTrue(devices.all { it.closed })
        assertTrue(worker.cleanupComplete)
    }

    // A seek lands inside a unit, so the first block can be a few frames: the rise still spans the first 10 ms of
    // sound, into the next block, instead of ending at a fifth and the next block starting whole (heard 2026-12-16).
    @Test fun `the rise from silence spans the first 10 ms across a short first block`() {
        val device = TestSpatialDevice()
        val worker = SpatialWorker({ device },
            { object : SpatialPacketDecoder {
                override fun decode(unit: ApapAccessUnit) = SpatialDecoded(SpatialCodec.AAC, 2, ShortArray(1024 * 2) { 10_000 })
                override fun discontinuity() {}
                override fun close() {}
            } }, { 1f }, { 1f }, {}, emptyMap(), startDelayNs = 0)
        try {
            worker.begin(1024 - 96)
            worker.push(unit(1, 0))
            worker.push(unit(2, 1024))
            await { device.samples.size == 2 }
            assertEquals(96 * 2, device.samples[0].size)
            val next = device.samples[1]
            assertTrue(next[0] < 10_000 / 4)
            assertTrue(next.take((480 - 96) * 2).zipWithNext().all { (a, b) -> b >= a })
            assertTrue(next.drop((480 - 96) * 2).all { it == 10_000.toShort() })
        } finally { worker.close() }
    }

    private fun unit(seq: Int, time: Long) = ApapAccessUnit(ApapMediaTime(time, 48000), seq,
        ApapMetadata(cookie = aacCookie()), byteArrayOf(1))
    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 3_000_000_000
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue("Worker did not reach expected state", condition())
    }
}

internal class TestSpatialDevice(override val channels: Int = 2) : SpatialDevice {
    val samples = CopyOnWriteArrayList<ShortArray>()
    val position = AtomicLong()
    @Volatile var closed = false
    override fun write(samples: ShortArray) { check(!closed); this.samples.add(samples.copyOf()) }
    override fun playedFrames() = position.get()
    override fun cancel() {}
    override fun close() { closed = true }
}
