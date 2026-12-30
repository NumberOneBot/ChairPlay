package io.github.numberonebot.chairplay.media

import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.gps.usb.eventually
import io.github.numberonebot.chairplay.input.Size
import org.junit.Assert.assertEquals
import org.junit.Test
import java.awt.image.BufferedImage

/** VideoWindow's stream: the picture it shows, as the page and the title compare the window's size with it. */
class VideoWindowStreamTest {
    // A connection with another display size asks for it from its own thread. Until the window has taken the new
    // shape on its next pass, the old size stays the one it shows. Otherwise the page and the title would see the old
    // window beside the new picture, and offer Actual size or a scale for a moment.
    @Test
    fun `a new stream waits for the window to take it`() {
        val window = VideoWindow(800, 480, stream = WindowSize(800, 480))

        window.setStream(WindowSize(1280, 720))

        assertEquals(WindowSize(800, 480), window.stream)
    }

    // The shape touches are mapped to and the picture is drawn in; a screenshot keeps the picture as it came.
    @Test
    fun `a picture for pixels lower than wide shows lower`() {
        assumeOpenGl()
        val window = VideoWindow(400, 200, stream = WindowSize(400, 200))
        val pool = FramePool()
        var shot: BufferedImage? = null
        window.setStream(WindowSize(64, 32), pixelAspect = 0.75)
        window.show(pool.acquire(64, 32))
        window.screenshot { shot = it }
        var passes = 0
        runWindows(window, pass = { if (++passes == 5) window.close(); 0.01 })

        assertEquals(WindowSize(64, 32), window.stream)
        assertEquals(WindowSize(64, 24), window.shownStream)
        assertEquals(Size(64, 24), window.pictureSize)
        eventually { shot != null }
        assertEquals(64 to 32, shot?.let { it.width to it.height })
    }
}
