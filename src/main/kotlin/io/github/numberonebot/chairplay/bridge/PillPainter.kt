package io.github.numberonebot.chairplay.bridge

import java.awt.Color
import java.awt.Image
import java.awt.RenderingHints
import java.awt.Shape
import java.awt.geom.Area
import java.awt.geom.Ellipse2D
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO

/**
 * The volume or brightness bar as the owner's mock draws it (desktop-docs/mockups/osd-pills, 2026-12-12), at 480 lines:
 * a pill 220 x 46, 16 px from the top, or a MacBook's notch, 220 x 40 on the top edge, its bottom corners 12 and its
 * fillets 12 into the edge each side; centred, black. In both the icon is 23 px, 16 px in, and a 9 px bar 13 px after it
 * runs to 20 px from the end, white over white at 28 %. Scaled by the picture's height. The icons are Lucide's
 * (volume-2, volume-x, sun; ISC), white at 96 px, shrunk by area averaging.
 */
object PillPainter {
    enum class Icon(val file: String) { VOLUME("volume.png"), MUTED("muted.png"), SUN("sun.png") }

    /** bridge.osd's pill or notch. */
    enum class Style { PILL, NOTCH }

    private val icons = Icon.entries.associateWith { icon ->
        PillPainter::class.java.getResourceAsStream("/osd/${icon.file}")!!.use(ImageIO::read)
    }

    /** The [style]'s bar for [fraction] (0..1) of [icon]'s value over a [frameWidth] x [frameHeight] picture. */
    fun paint(icon: Icon, fraction: Double, frameWidth: Int, frameHeight: Int, style: Style = Style.PILL): GamePill {
        val s = frameHeight / 480.0
        fun px(v: Double) = Math.round(v * s).toInt().coerceAtLeast(1)
        val body = px(220.0)
        val fillet = if (style == Style.NOTCH) px(12.0) else 0
        val w = body + 2 * fillet
        val h = px(if (style == Style.NOTCH) 40.0 else 46.0)
        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE)
        val g = image.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.color = Color.BLACK
            g.fill(if (style == Style.NOTCH) notch(body.toDouble(), h.toDouble(), fillet.toDouble(), 12.0 * s) else pill(w, h))
            val size = px(23.0)
            val left = fillet + px(16.0)
            g.drawImage(icons.getValue(icon).getScaledInstance(size, size, Image.SCALE_AREA_AVERAGING), left, (h - size) / 2, null)
            val start = left + size + px(13.0)
            val track = (fillet + body - px(20.0) - start).toDouble()
            val bar = 9.0 * s
            val top = (h - bar) / 2
            g.color = Color(255, 255, 255, 71)
            g.fill(RoundRectangle2D.Double(start.toDouble(), top, track, bar, bar, bar))
            g.color = Color.WHITE
            g.fill(RoundRectangle2D.Double(start.toDouble(), top, track * fraction.coerceIn(0.0, 1.0), bar, bar, bar))
        } finally {
            g.dispose()
        }
        // TYPE_INT_ARGB_PRE's 0xAARRGGBB, little-endian, is the BGRA the bridge takes.
        val pixels = (image.raster.dataBuffer as DataBufferInt).data
        val bgra = ByteBuffer.allocateDirect(pixels.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        bgra.asIntBuffer().put(pixels)
        return GamePill(bgra, w, h, (frameWidth - w) / 2, if (style == Style.NOTCH) 0 else px(16.0))
    }

    private fun pill(w: Int, h: Int): Shape = RoundRectangle2D.Double(0.0, 0.0, w.toDouble(), h.toDouble(), h.toDouble(), h.toDouble())

    /** The body [body] x [h] between the fillets ([fillet] each side), its bottom corners [corner]; its top runs above the image. */
    private fun notch(body: Double, h: Double, fillet: Double, corner: Double): Shape {
        val shape = Area(RoundRectangle2D.Double(fillet, -corner * 2, body, h + corner * 2, corner * 2, corner * 2))
        val shoulders = Area(Rectangle2D.Double(0.0, 0.0, body + 2 * fillet, fillet))
        shoulders.subtract(Area(Ellipse2D.Double(-fillet, 0.0, 2 * fillet, 2 * fillet)))
        shoulders.subtract(Area(Ellipse2D.Double(body + fillet, 0.0, 2 * fillet, 2 * fillet)))
        shape.add(shoulders)
        return shape
    }
}
