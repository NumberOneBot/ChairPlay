package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.AreaRect
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.phone.ScreenKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The splash a game's car screen shows while CarPlay connects again at ChairPlay's own reconnect (owner, 2026-12-08):
 * published as a still picture in place of waiting, while CarPlay showed there; given up after 30 s.
 */
class FrameOutputSplashTest {
    private var now = 0L
    private val splashes = mutableListOf<Pair<Int, Int>>()
    private val texts = mutableListOf<String>()

    private fun output(sink: FrameSink) = FrameOutput(
        sink, { WindowSize(64, 64) }, { AreaRect(0, 0, 64, 64) }, {}, { now }, worker = { Thread {} },
        splash = { width, height, text -> splashes += width to height; texts += text; ByteBuffer.allocateDirect(width * height * 4) },
    )

    /** Sharing on, a picture of CarPlay published. */
    private fun showing(sink: FakeFrameSink) = output(sink).apply {
        enabled = true
        active(ScreenKind.MAIN, true)
        frame(ScreenKind.MAIN, testFrame())
        pass(0)
    }

    @Test fun `a reconnect over CarPlay's picture publishes the splash, still, in place of waiting`() {
        val sink = FakeFrameSink()
        val output = showing(sink)

        output.reconnecting()
        output.active(ScreenKind.MAIN, false)
        output.pass(0)

        assertEquals(listOf(64 to 64), splashes)
        assertEquals(2, sink.count("publish"))
        assertEquals(3, sink.state)
    }

    // A reconnect starts and stops the stream more than once (the hook's log, 2026-12-08: the map showed 8 s in): the
    // splash stays through each stop till CarPlay's picture.
    @Test fun `the splash stays through another stop of the stream`() {
        val sink = FakeFrameSink()
        val output = showing(sink)
        output.reconnecting()
        output.active(ScreenKind.MAIN, false)
        output.pass(0)

        now += 8_000_000_000L
        output.active(ScreenKind.MAIN, true)
        output.active(ScreenKind.MAIN, false)
        output.pass(0)

        assertEquals(3, sink.state)
        assertEquals(1, splashes.size)
    }

    // The old session sends pictures for seconds after the reconnect cleared it (ChairPlay's log, 2026-12-08: 8 s): they
    // do not replace the splash; the next stream's do.
    @Test fun `the old session's late pictures leave the splash, the next stream's replace it`() {
        val sink = FakeFrameSink()
        val output = showing(sink)
        output.reconnecting()
        output.active(ScreenKind.MAIN, false)
        output.pass(0)

        output.frame(ScreenKind.MAIN, testFrame())
        output.pass(0)
        assertEquals(3, sink.state)
        assertEquals(2, sink.count("publish"))

        output.active(ScreenKind.MAIN, true)
        output.frame(ScreenKind.MAIN, testFrame())
        output.pass(0)
        assertEquals(2, sink.state)
    }

    @Test fun `a stream that ends without a reconnect of ChairPlay's waits, as before`() {
        val sink = FakeFrameSink()
        val output = showing(sink)

        output.active(ScreenKind.MAIN, false)
        output.pass(0)

        assertEquals(emptyList<Pair<Int, Int>>(), splashes)
        assertEquals(1, sink.state)
    }

    @Test fun `no splash while the car shows its own screen`() {
        val sink = FakeFrameSink()
        val output = showing(sink)
        output.screen(BridgeScreen.CAR)
        output.pass(0)

        output.reconnecting()
        output.active(ScreenKind.MAIN, false)
        output.pass(0)

        assertEquals(1, sink.state)
    }

    @Test fun `the splash waits after 30 s without CarPlay, and CarPlay's next picture replaces it`() {
        val sink = FakeFrameSink()
        val output = showing(sink)
        output.reconnecting()
        output.active(ScreenKind.MAIN, false)
        output.pass(0)

        now += 29_000_000_000L
        output.pass(0)
        assertEquals(3, sink.state)
        now += 2_000_000_000L
        output.pass(0)
        assertEquals(1, sink.state)

        output.active(ScreenKind.MAIN, true)
        output.frame(ScreenKind.MAIN, testFrame())
        output.pass(0)
        assertEquals(2, sink.state)
    }

    // Owner 2026-12-12: ChairPlay closing says so on the car's screen till its process ends, the hook then dropping it.
    @Test fun `closing over CarPlay's picture shows Shutting down, still, and keeps it`() {
        val sink = FakeFrameSink()
        val output = showing(sink)

        output.closing()
        output.frame(ScreenKind.MAIN, testFrame())  // the session's last pictures, as it ends
        output.pass(0)
        output.active(ScreenKind.MAIN, false)
        output.pass(0)

        assertEquals(listOf(Splash.SHUTTING_DOWN), texts)
        assertEquals(3, sink.state)
        assertEquals(0, sink.count("close"))
    }

    @Test fun `closing while the car shows its own screen closes the picture at once`() {
        val sink = FakeFrameSink()
        val output = showing(sink)
        output.screen(BridgeScreen.CAR)
        output.pass(0)

        output.closing()

        assertEquals(emptyList<String>(), texts)
        assertEquals(1, sink.count("close"))
    }

    @Test fun `a reconnect's splash says Connecting`() {
        val output = showing(FakeFrameSink())
        output.reconnecting()
        output.active(ScreenKind.MAIN, false)
        output.pass(0)
        assertEquals(listOf(Splash.CONNECTING), texts)
    }

    @Test fun `the splash is the screen's size in opaque BGRA, black at its edges, something drawn in its middle`() {
        val picture = Splash.picture(800, 480).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(800 * 480 * 4, picture.capacity())
        val black = 0xFF000000.toInt()  // B, G, R 0 and A 255, read little-endian
        assertEquals(black, picture.getInt(0))
        assertEquals(black, picture.getInt(picture.capacity() - 4))
        val drawn = (0 until 800 * 480).count { picture.getInt(it * 4) != black }
        assertNotEquals(0, drawn)
    }
}
