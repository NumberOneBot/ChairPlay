package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.media.DecodedFrame
import org.bytedeco.ffmpeg.global.avutil.AV_PIX_FMT_BGRA
import org.bytedeco.ffmpeg.global.avutil.AV_PIX_FMT_YUV420P
import org.bytedeco.ffmpeg.global.swscale.*
import org.bytedeco.ffmpeg.swscale.SwsContext
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.DoublePointer
import org.bytedeco.javacpp.IntPointer
import org.bytedeco.javacpp.PointerPointer
import java.io.Closeable
import java.nio.ByteBuffer

/** Turns a decoded picture into packed BGRA, stride `width * 4`, in a direct buffer of at least that size. */
internal interface PictureConverter : Closeable {
    /** Fills [out] with the picture and returns it. */
    fun convert(frame: DecodedFrame, out: ByteBuffer): ByteBuffer
}

// sws_scale reads four plane and stride entries whatever the format.
// Shorter arrays let it read past their native memory, which crashes the process when one ends at a page's end.
internal fun swsPlanes(vararg planes: BytePointer): PointerPointer<BytePointer> =
    PointerPointer<BytePointer>(*Array(4) { planes.getOrNull(it) ?: BytePointer() })

internal fun swsStrides(vararg strides: Int) = IntPointer(*IntArray(4) { strides.getOrElse(it) { 0 } })

/**
 * Turns a decoded YUV420P picture into packed BGRA the way the window draws it: BT.709 limited range in,
 * full range out (see `PictureGl`). Not thread safe; the video decoder thread owns it.
 */
internal class BgraConverter : PictureConverter {
    private var scaler: SwsContext? = null
    private var out: ByteBuffer? = null
    private var address = 0L
    private var width = 0
    private var height = 0

    /** How often the colour space was set up: once per size, not per frame. */
    internal var setups = 0
        private set

    /** A direct buffer of `width * height * 4`, the same one while the size holds. */
    fun buffer(width: Int, height: Int): ByteBuffer {
        val size = width * height * 4
        out?.let { if (it.capacity() == size) return it }
        return ByteBuffer.allocateDirect(size).also { out = it }
    }

    /** Fills [out] (from [buffer]) with the picture and returns it; stride is `width * 4`. */
    override fun convert(frame: DecodedFrame, out: ByteBuffer): ByteBuffer {
        require(out.isDirect && out.capacity() >= frame.width * frame.height * 4) { "output buffer too small" }
        if (frame.width % 8 == 0) {
            scale(frame.width, frame.height, frame.y, frame.u, frame.v, frame.strides, out)
            return out
        }
        // swscale's fast path converts whole blocks of 8 px and leaves the last columns of other widths unwritten,
        // so the picture goes through it widened to a multiple of 8 with black.
        val w = frame.width
        val h = frame.height
        val wide = (w + 7) and 7.inv()
        val cw = (w + 1) / 2
        val ch = (h + 1) / 2
        val y = padded(0, frame.y, w, h, wide, 16)
        val u = padded(1, frame.u, cw, ch, wide / 2, 128)
        val v = padded(2, frame.v, cw, ch, wide / 2, 128)
        val bgra = pad(3, wide * h * 4)
        scale(wide, h, y, u, v, intArrayOf(wide, wide / 2, wide / 2), bgra)
        for (row in 0 until h) out.put(row * w * 4, bgra, row * wide * 4, w * 4)
        return out
    }

    // Planes widened to a multiple of 8 for pictures of other widths: Y, U, V, and the BGRA they convert to.
    private val pads = arrayOfNulls<ByteBuffer>(4)

    private fun pad(i: Int, size: Int): ByteBuffer =
        pads[i]?.takeIf { it.capacity() == size } ?: ByteBuffer.allocateDirect(size).also { pads[i] = it }

    /** [plane] ([width] x [height], packed) in pad [i], each row widened to [wide] with [fill]. */
    private fun padded(i: Int, plane: ByteBuffer, width: Int, height: Int, wide: Int, fill: Int): ByteBuffer {
        val to = pad(i, wide * height)
        for (row in 0 until height) {
            to.put(row * wide, plane, row * width, width)
            for (x in width until wide) to.put(row * wide + x, fill.toByte())
        }
        return to
    }

    /** Converts YUV420P planes of [width] x [height] into packed BGRA in [out]. */
    private fun scale(width: Int, height: Int, y: ByteBuffer, u: ByteBuffer, v: ByteBuffer, strides: IntArray, out: ByteBuffer) {
        val context = sws_getCachedContext(scaler, width, height, AV_PIX_FMT_YUV420P,
            width, height, AV_PIX_FMT_BGRA, FLAGS, null, null, null as DoublePointer?)
        // A changed size frees the previous native context inside the call, so never keep a pointer to it.
        if (context == null || context.isNull) {
            scaler = null
            error("cannot convert video to BGRA")
        }
        // JavaCPP wraps the result anew each call, so compare the native address, and the size, as addresses get reused.
        if (context.address() != address || width != this.width || height != this.height) {
            val table = sws_getCoefficients(SWS_CS_ITU709)
            scaler = context
            check(sws_setColorspaceDetails(context, table, 0, table, 1, 0, 1 shl 16, 1 shl 16) >= 0) {
                "cannot set the BT.709 colour space"
            }
            address = context.address(); this.width = width; this.height = height
            setups++
        }
        val planes = swsPlanes(BytePointer(y), BytePointer(u), BytePointer(v))
        val sourceStrides = swsStrides(*strides)
        val target = swsPlanes(BytePointer(out))
        val targetStride = swsStrides(width * 4)
        try {
            check(sws_scale(context, planes, sourceStrides, 0, height, target, targetStride) == height) {
                "incomplete BGRA frame"
            }
        } finally {
            planes.close(); sourceStrides.close(); target.close(); targetStride.close()
        }
    }

    override fun close() {
        scaler?.let { sws_freeContext(it) }
        scaler = null
    }

    private companion object {
        // Same size in and out, so only chroma is upsampled.
        // Accurate rounding and full chroma interpolation cost about 20 times as much (4-5 ms against 0.2 at 1280x720)
        // on the decoder's thread, for no colour difference the tests see.
        const val FLAGS = SWS_BILINEAR
    }
}
