package io.github.numberonebot.chairplay.bridge

import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO

/**
 * ChairPlay's picture on a game's car screen while CarPlay connects again (owner, 2026-12-08, the mock in
 * desktop-docs): the chair and "Connecting…" in the middle of black, sized by the picture's height.
 */
internal object Splash {
    private val icon: BufferedImage by lazy {
        Splash::class.java.getResourceAsStream("/icons/chairplay-256.png").use { ImageIO.read(checkNotNull(it) { "the app icon is missing" }) }
    }

    /** The splash as [width]x[height] BGRA, opaque, for FrameSink.publish. */
    fun picture(width: Int, height: Int): ByteBuffer {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        try {
            g.color = Color.BLACK
            g.fillRect(0, 0, width, height)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            // The mock's proportions: the chair 15 % of the height, then 4.4 % of it, then the text 5 % high.
            val iconSize = Math.round(height * 0.15f)
            val gap = Math.round(height * 0.044f)
            g.font = Font("Segoe UI Semibold", Font.PLAIN, maxOf(1, Math.round(height * 0.05f)))
            val metrics = g.fontMetrics
            val top = (height - (iconSize + gap + metrics.ascent + metrics.descent)) / 2
            g.drawImage(icon, (width - iconSize) / 2, top, iconSize, iconSize, null)
            g.color = Color(0xF2, 0xF2, 0xF2)
            g.drawString(TEXT, (width - metrics.stringWidth(TEXT)) / 2, top + iconSize + gap + metrics.ascent)
        } finally {
            g.dispose()
        }
        // ARGB ints are B, G, R, A in little-endian bytes.
        val pixels = (image.raster.dataBuffer as DataBufferInt).data
        val out = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.LITTLE_ENDIAN)
        out.asIntBuffer().put(pixels)
        return out
    }

    private const val TEXT = "Connecting…"
}
