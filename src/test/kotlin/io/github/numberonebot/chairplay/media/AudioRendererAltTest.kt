package io.github.numberonebot.chairplay.media

import com.shilapi.xcertplay.airplay.AudioCodecKind
import com.shilapi.xcertplay.airplay.AudioFormat
import com.shilapi.xcertplay.airplay.AudioStreamId
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

/** AudioRenderer: the alternate stream's own volume (audio.alt.volume), which lowers stream 101 only. */
class AudioRendererAltTest : AudioRendererFixture() {
    @Test
    fun `the alternate volume lowers stream 101 and leaves the music`() {
        val lines = ConcurrentHashMap<Int, RecordingLine>()
        // Media in stereo and the alternate stream in mono, so each line is known by its channels.
        val renderer = AudioRenderer(
            {}, { _, channels, _ -> RecordingLine().also { lines[channels] = it } }, System::nanoTime, 5, altVolume = { 0.5f },
        )
        val media = AudioStreamId(102, "media")
        val alt = AudioStreamId(101, "default")
        renderer.start(media, AudioFormat(AudioCodecKind.LPCM, 48_000, 2, 96, "media"))
        renderer.start(alt, AudioFormat(AudioCodecKind.LPCM, 48_000, 1, 96, "default"))

        repeat(6) { renderer.push(media, header(sample = it * 480) + constantTenMs(2), it * 480) }
        repeat(4) { renderer.push(alt, header(sample = it * 480) + constantTenMs(1), it * 480) }
        awaitTrue("playback") { lines[2]?.size() == 6 * 480 * 4 && lines[1]?.size() == 4 * 480 * 2 }

        assertTrue(samples(synchronized(lines[2]!!) { lines[2]!!.written.toByteArray() }).all { it == 0x1000 })
        assertTrue(samples(synchronized(lines[1]!!) { lines[1]!!.written.toByteArray() }).all { it == 0x0800 })
        renderer.close()
    }
}
