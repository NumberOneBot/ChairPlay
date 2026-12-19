package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.HeadScene
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * One music stream's [HeadRenderer], made at the first head a game sends. [head] is read for every block.
 * Only music passes here; Siri, calls, and prompts never do.
 */
internal class HeadStage(private val sampleRate: Int, private val channels: Int, private val head: () -> HeadScene?) {
    private var renderer: HeadRenderer? = null

    /** The block of [length] bytes in [pcm] as the head hears it now, in place. */
    fun process(pcm: ByteArray, length: Int) {
        val scene = head()
        val r = renderer ?: if (scene != null && channels == 2) HeadRenderer(sampleRate).also { renderer = it } else return
        r.process(pcm, length, channels, scene)
    }

    /** The interleaved 16-bit block [pcm] as the head hears it now, in place: the buffered music's spatial path's. */
    fun process(pcm: ShortArray) {
        if (channels != 2 || (renderer == null && head() == null)) return
        val bytes = ByteArray(pcm.size * 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm)
        process(bytes, bytes.size)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm)
    }
}
