package io.github.numberonebot.chairplay.bridge

import java.nio.ByteBuffer
import java.util.Arrays

/**
 * ChairPlay's picture on a game's car screen while CarPlay reconnects or ChairPlay closes.
 *
 * A ready [Sprite] (the chair and its text in Segoe UI Variable) centred on black, sized by [Sprite.linesFor].
 */
internal object Splash {
    /** The splash of sprite [name] as opaque [width]x[height] BGRA for FrameSink.publish; [aspect] as Sprite.forLines. */
    fun picture(width: Int, height: Int, name: String = CONNECTING, aspect: Double = 1.0): ByteBuffer {
        val sprite = checkNotNull(sprites()["/splash/$name.bgra"]) { "no splash $name" }
            .forLines(Sprite.linesFor(width, height, aspect), aspect)
        val frame = IntArray(width * height)
        Arrays.fill(frame, BLACK)
        sprite.over(frame, width, height, (width - sprite.width) / 2, (height - sprite.height) / 2)
        return Sprite.bgra(frame)
    }

    private const val BLACK = 0xFF000000.toInt()

    /** The sprites, named by their files in src/main/resources/splash. */
    const val CONNECTING = "connecting"

    const val SHUTTING_DOWN = "shutting-down"

    // Read in the background from the start (FrameOutput references this object then), not as ChairPlay closes.
    private val sprites = Sprite.readAhead(listOf(CONNECTING, SHUTTING_DOWN).map { "/splash/$it.bgra" })
}
