package io.github.numberonebot.chairplay.hud

import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.lwjgl.nanovg.NanoVG.nvgBeginFrame
import org.lwjgl.nanovg.NanoVG.nvgEndFrame
import org.lwjgl.nanovg.NanoVGGL3.nvgluBindFramebuffer
import org.lwjgl.nanovg.NanoVGGL3.nvgluCreateFramebuffer
import org.lwjgl.nanovg.NanoVGGL3.nvgluDeleteFramebuffer
import org.lwjgl.opengl.GL11.*

class HudScriptsTest {
    // A letter no font has is drawn as the same empty box whatever it is, so two such letters draw alike.
    @Test
    fun `letters the app's fonts lack are drawn by every face of the HUD`() {
        val fonts = Path.of(System.getenv("SystemRoot") ?: "C:/Windows", "Fonts")
        assumeTrue("no such fonts on this system", listOf("msyh.ttc", "malgun.ttf", "segoeui.ttf").all { Files.exists(fonts.resolve(it)) })
        withHudPainter { painter ->
            for (face in listOf(REGULAR, BOLD, WIDE, STATUS)) {
                for ((one, other) in listOf("音" to "路", "あ" to "ぬ", "가" to "힣", "\u05D0" to "\u05E9", "\u0628" to "\u0645")) {
                    assertFalse("$face draws $one and $other alike", drawn(painter, one, face).contentEquals(drawn(painter, other, face)))
                }
            }
        }
    }

    private fun drawn(painter: HudPainter, text: String, face: String): ByteArray {
        val target = nvgluCreateFramebuffer(painter.vg, SIDE, SIDE, 0)!!
        nvgluBindFramebuffer(painter.vg, target)
        glViewport(0, 0, SIDE, SIDE)
        glClearColor(0f, 0f, 0f, 1f)
        glClear(GL_COLOR_BUFFER_BIT or GL_STENCIL_BUFFER_BIT)
        nvgBeginFrame(painter.vg, SIDE.toFloat(), SIDE.toFloat(), 1f)
        painter.centred(text, SIDE / 2f, SIDE / 2f, SIDE * 0.6f, WHITE, face)
        nvgEndFrame(painter.vg)
        val pixels = ByteBuffer.allocateDirect(SIDE * SIDE * 4)
        glReadPixels(0, 0, SIDE, SIDE, GL_RGBA, GL_UNSIGNED_BYTE, pixels)
        nvgluBindFramebuffer(painter.vg, null)
        nvgluDeleteFramebuffer(painter.vg, target)
        return ByteArray(pixels.capacity()).also(pixels::get)
    }

    private companion object {
        const val SIDE = 64
    }
}
