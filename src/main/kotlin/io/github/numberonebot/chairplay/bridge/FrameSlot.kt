package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.media.DecodedFrame
import java.nio.ByteBuffer

/** One converted picture of [FrameOutput]: written by the decoder's thread, then read by the worker, never both at once. */
internal class FrameSlot {
    var buffer: ByteBuffer? = null
    var width = 0
    var height = 0

    fun fill(frame: DecodedFrame, converter: PictureConverter): FrameSlot {
        val size = frame.width * frame.height * 4
        val out = buffer?.takeIf { it.capacity() == size } ?: ByteBuffer.allocateDirect(size).also { buffer = it }
        converter.convert(frame, out)
        width = frame.width
        height = frame.height
        return this
    }
}
