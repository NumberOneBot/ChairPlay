package io.github.numberonebot.chairplay.media

/**
 * The PCM a stream last wrote to its line, as much as the line can still hold unplayed ([keepFrames]).
 *
 * Where the music stops, the frames the device has not played then end in a fall to silence instead of mid-wave,
 * as WASAPI's output does (BufferedMusicOutput). Used by the stream's writer alone.
 */
internal class SentPcm(private val frameBytes: Int, private val keepFrames: Int) {
    private val blocks = ArrayDeque<ByteArray>()
    private var kept = 0
    // Frames written since the line opened, as the line counts the frames it played
    private var frames = 0L

    fun add(pcm: ByteArray) {
        blocks.addLast(pcm)
        kept += pcm.size
        frames += pcm.size / frameBytes
        while (kept - blocks.first().size >= keepFrames * frameBytes) kept -= blocks.removeFirst().size
    }

    /** The [count] frames after the line's [played] ones, falling from full to silence; null when none is left. */
    fun fadeOut(played: Long, count: Int): ByteArray? {
        val all = ByteArray(kept)
        var at = 0
        for (block in blocks) {
            block.copyInto(all, at)
            at += block.size
        }
        val first = frames - kept / frameBytes
        val from = (played - first).coerceIn(0, (kept / frameBytes).toLong()).toInt() * frameBytes
        if (from >= all.size) return null
        val tail = all.copyOfRange(from, minOf(all.size, from + count * frameBytes))
        rampSamples(tail, tail.size, frameBytes / 2, 1f, 0f)
        return tail
    }
}
