package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.ptr.IntByReference
import io.github.numberonebot.chairplay.bridge.BridgeLayout
import io.github.numberonebot.chairplay.bridge.BridgeStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.ClassRule
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

// The look ChairPlay gives the game screens' picture: darkened to a brightness, with a pill over it.
// A look change publishes the picture again, as the iPhone sends nothing while its screen is still.
class BridgeLookTest {
    private val lib get() = BridgeNative.lib

    @Before fun open() {
        assumeTrue(BridgeNative.loadError ?: "", BridgeNative.loadError == null)
        assumeTrue(lib.cpb_last_error(), lib.cpb_frame_open(0) == 0 || lib.cpb_frame_open(1) == 0)
    }

    @After fun close() {
        if (BridgeNative.loadError == null) {
            lib.cpb_frame_look(100, null, 0, 0, 0, 0)
            lib.cpb_frame_close()
        }
    }

    @Test fun `a brightness darkens the picture, published again at once`() {
        assertEquals(lib.cpb_last_error(), 0, publish(8, 8))
        val frames = status().frameCounter
        assertEquals(lib.cpb_last_error(), 0, lib.cpb_frame_look(50, null, 0, 0, 0, 0))
        assertTrue(status().frameCounter > frames)
        assertPixelSoon(0xFF102060.toInt(), ::firstPixel)  // C0 40 20 halved, its alpha kept
        assertEquals(lib.cpb_last_error(), 0, publish(8, 8))  // a new picture under the same look
        assertPixelSoon(0xFF102060.toInt(), ::firstPixel)
    }

    @Test fun `a pill is blended over the picture where it sits`() {
        assertEquals(lib.cpb_last_error(), 0, publish(8, 8))
        val pill = ByteBuffer.allocateDirect(2 * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(4) { pill.putInt(0xFF000000.toInt()) }  // opaque black, premultiplied
        pill.flip()
        assertEquals(lib.cpb_last_error(), 0, lib.cpb_frame_look(100, pill, 2, 2, 0, 0))
        assertPixelSoon(0xFF000000.toInt(), ::firstPixel)
        assertEquals(lib.cpb_last_error(), 0, lib.cpb_frame_look(100, null, 0, 0, 0, 0))
        assertPixelSoon(PIXEL, ::firstPixel)
    }

    @Test fun `the brightness ChairPlay holds is in the status file`() {
        lib.cpb_status_brightness(75)
        val out = ByteBuffer.allocateDirect(BridgeLayout.SIZE).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, lib.cpb_test_read_status(out))
        assertEquals(75, out.getInt(160))
    }

    @Test fun `the phone's signal is in the status file as its bars plus one, 0 while unknown`() {
        val out = ByteBuffer.allocateDirect(BridgeLayout.SIZE).order(ByteOrder.LITTLE_ENDIAN)
        for ((bars, written) in listOf(0 to 1, 4 to 5, -1 to 0)) {
            lib.cpb_status_signal(bars)
            assertEquals(1, lib.cpb_test_read_status(out))
            assertEquals(written, out.getInt(164))
        }
    }

    @Test fun `the brightness steps for an app's own screen add up in the status file`() {
        val out = ByteBuffer.allocateDirect(BridgeLayout.SIZE).order(ByteOrder.LITTLE_ENDIAN)
        fun sum(): Int {
            assertEquals(1, lib.cpb_test_read_status(out))
            return out.getInt(168)
        }
        val before = sum()
        for (steps in listOf(1, 1, -3)) lib.cpb_status_app_brightness(steps)
        assertEquals(before - 1, sum())
    }

    private fun publish(width: Int, height: Int): Int {
        val bgra = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(width * height) { bgra.putInt(PIXEL) }
        bgra.flip()
        return lib.cpb_frame_publish(bgra, width, height, width * 4, 0, 0, width, height)
    }

    private fun status(): BridgeStatus {
        val out = ByteBuffer.allocateDirect(BridgeLayout.SIZE)
        assertEquals(1, lib.cpb_test_read_status(out))
        return BridgeStatus.parse(out) ?: throw AssertionError("no status")
    }

    private fun firstPixel(): Int {
        val w = IntByReference()
        val h = IntByReference()
        val pixel = IntByReference()
        assertEquals(lib.cpb_last_error(), 0, lib.cpb_test_open_texture(status().textureName, w, h, pixel))
        return pixel.value
    }

    private companion object {
        @ClassRule @JvmField val turn = BridgeTurn()

        /** B, G, R, A bytes C0 40 20 FF. */
        const val PIXEL = 0xFF2040C0.toInt()
    }
}
