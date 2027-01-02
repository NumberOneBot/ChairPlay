package io.github.numberonebot.chairplay.hud

import org.junit.Assert.assertEquals
import org.junit.Test
import org.lwjgl.nanovg.NanoVG.nvgBeginFrame
import org.lwjgl.nanovg.NanoVG.nvgEndFrame
import org.lwjgl.nanovg.NanoVG.nvgRestore
import org.lwjgl.nanovg.NanoVG.nvgSave
import org.lwjgl.nanovg.NanoVG.nvgScale

class HudTextMeasureTest {
    // The HUD's blocks scale as they make room for the GPS car's wells, and a line measured meanwhile must keep its width.
    // Otherwise a title fitted by it jumps in size and cut from frame to frame.
    @Test
    fun `text measures alike at every scale`() = withHudPainter { painter ->
        nvgBeginFrame(painter.vg, 640f, 480f, 1f)
        val title = "Unknown Delight and more"
        val plain = painter.measure(title, 48f, BOLD)
        val scaled = (40..100).map { percent ->
            nvgSave(painter.vg)
            nvgScale(painter.vg, percent / 100f, percent / 100f)
            painter.measure(title, 48f, BOLD).also { nvgRestore(painter.vg) }
        }
        nvgEndFrame(painter.vg)
        scaled.forEachIndexed { i, width -> assertEquals("at ${40 + i} %", plain, width, 0f) }
    }
}
