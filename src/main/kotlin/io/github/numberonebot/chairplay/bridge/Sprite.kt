package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.appLog
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CompletableFuture
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A ready picture for the game screens' overlays and splash (owner, 2026-12-12): premultiplied ARGB ints, [width] x
 * [height]. The sprites are drawn ahead, in desktop-docs/mockups (osd-pills, splash), for a picture 1280 lines high,
 * the most a game's screen shows, and kept raw ([read]): ChairPlay draws nothing, reads no PNG, and starts no AWT for
 * them.
 */
internal class Sprite(val width: Int, val height: Int, val argb: IntArray) {
    /**
     * This sprite for a picture [lines] high, by area averaging (each pixel the mean of its footprint); [aspect] times
     * wider where the picture's pixels are that much taller than wide on the screen (a game's texels).
     */
    fun forLines(lines: Int, aspect: Double = 1.0): Sprite {
        val w = max(1, (width * lines * aspect / LINES).roundToInt())
        val h = max(1, (height * lines / LINES).roundToInt())
        return if (w == width && h == height) this else resized(w, h)
    }

    /**
     * Laid over [dst], [dw] x [dh] premultiplied ARGB, at [x], [y], its alpha times [alpha] / 255; only [cut] columns of
     * it, its right end closing them (a bar's level), when [cut] is less than its width.
     */
    fun over(dst: IntArray, dw: Int, dh: Int, x: Int, y: Int, alpha: Int = 255, cut: Int = width) {
        val end = height / 2
        for (row in 0 until height) for (col in 0 until min(cut, width)) {
            val ox = x + col
            val oy = y + row
            if (ox !in 0 until dw || oy !in 0 until dh) continue
            val from = if (col < cut - end) col else width - (cut - col)
            val s = argb[row * width + from]
            val keep = 255 - ((s ushr 24) * alpha / 255)
            val d = dst[oy * dw + ox]
            dst[oy * dw + ox] = (mix(s, d, 24, alpha, keep) shl 24) or (mix(s, d, 16, alpha, keep) shl 16) or
                (mix(s, d, 8, alpha, keep) shl 8) or mix(s, d, 0, alpha, keep)
        }
    }

    /** One channel of premultiplied [s] at [alpha] over [d], which keeps [keep] / 255 of itself. */
    private fun mix(s: Int, d: Int, shift: Int, alpha: Int, keep: Int) =
        min(255, ((s shr shift) and 255) * alpha / 255 + ((d shr shift) and 255) * keep / 255)

    private fun resized(w: Int, h: Int): Sprite {
        // Across, then down; the four channels at once, each pass one loop (it may run cold, as ChairPlay closes).
        val across = Spans(width, w)
        val down = Spans(height, h)
        val rows = FloatArray(w * height * 4)
        for (y in 0 until height) for (x in 0 until w) {
            var a = 0f
            var r = 0f
            var g = 0f
            var b = 0f
            across.each(x) { j, share ->
                val p = argb[y * width + j]
                a += (p ushr 24) * share
                r += ((p shr 16) and 255) * share
                g += ((p shr 8) and 255) * share
                b += (p and 255) * share
            }
            val o = (y * w + x) * 4
            rows[o] = a
            rows[o + 1] = r
            rows[o + 2] = g
            rows[o + 3] = b
        }
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var a = 0f
            var r = 0f
            var g = 0f
            var b = 0f
            down.each(y) { j, share ->
                val o = (j * w + x) * 4
                a += rows[o] * share
                r += rows[o + 1] * share
                g += rows[o + 2] * share
                b += rows[o + 3] * share
            }
            out[y * w + x] = (byte(a) shl 24) or (byte(r) shl 16) or (byte(g) shl 8) or byte(b)
        }
        return Sprite(w, h, out)
    }

    private fun byte(v: Float) = v.roundToInt().coerceIn(0, 255)

    /** For each of [m] pixels along an axis of [n], the source pixels it covers and their shares, summing to 1. */
    private class Spans(n: Int, m: Int) {
        val first = IntArray(m)
        val last = IntArray(m)
        val start = IntArray(m)
        val shares: FloatArray

        init {
            val f = n.toDouble() / m
            val all = ArrayList<Float>()
            for (i in 0 until m) {
                val a = i * f
                val b = (i + 1) * f
                first[i] = floor(a).toInt()
                last[i] = min(n, ceil(b).toInt())
                start[i] = all.size
                for (j in first[i] until last[i]) all += ((min(b, j + 1.0) - max(a, j.toDouble())) / f).toFloat()
            }
            shares = all.toFloatArray()
        }

        inline fun each(i: Int, take: (Int, Float) -> Unit) {
            for (j in first[i] until last[i]) take(j, shares[start[i] + j - first[i]])
        }
    }

    companion object {
        /** The lines of the picture the sprites are drawn for. */
        const val LINES = 1280.0

        /**
         * The sprite in resource [path]: width and height as little-endian u32, then premultiplied B, G, R, A
         * (desktop-docs/mockups/splash/to_bgra.py); ImageIO's first PNG took most of half a second.
         */
        fun read(path: String): Sprite {
            val bytes = Sprite::class.java.getResourceAsStream(path).use { checkNotNull(it) { "$path is missing" }.readAllBytes() }
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val w = data.int
            val h = data.int
            return Sprite(w, h, IntArray(w * h).also { data.asIntBuffer().get(it) })
        }

        /**
         * The sprites in resources [paths], read on a pool thread from now (owner, 2026-12-12: not on the start's own
         * thread); the map waits for the read if it is still under way.
         */
        fun readAhead(paths: List<String>): () -> Map<String, Sprite> {
            val read = CompletableFuture.supplyAsync {
                val start = System.nanoTime()
                paths.associateWith(::read).also { appLog.info("sprites: ${it.size} read in ${(System.nanoTime() - start) / 1_000_000} ms") }
            }
            return read::join
        }

        /** [argb] as BGRA bytes (ARGB ints, little-endian), for FrameSink. */
        fun bgra(argb: IntArray): ByteBuffer =
            ByteBuffer.allocateDirect(argb.size * 4).order(ByteOrder.LITTLE_ENDIAN).also { it.asIntBuffer().put(argb) }
    }
}
