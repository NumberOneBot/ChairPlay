package io.github.numberonebot.chairplay.media.head

import io.github.numberonebot.chairplay.bridge.HeadScene

/**
 * One music stream's [HeadRenderer], made at the first head a game sends (owner, 2026-12-09: music only; Siri, calls,
 * and prompts never pass here). [head] is read for every block.
 */
internal class HeadStage(private val sampleRate: Int, private val channels: Int, private val head: () -> HeadScene?) {
    private var renderer: HeadRenderer? = null

    /** The block of [length] bytes in [pcm] as the head hears it now, in place. */
    fun apply(pcm: ByteArray, length: Int) {
        val scene = head()
        val r = renderer ?: if (scene != null && channels == 2) HeadRenderer(sampleRate).also { renderer = it } else return
        r.process(pcm, length, channels, scene)
    }
}
