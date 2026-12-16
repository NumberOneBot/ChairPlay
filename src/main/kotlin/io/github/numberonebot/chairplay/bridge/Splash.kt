package io.github.numberonebot.chairplay.bridge

import java.nio.ByteBuffer
import java.util.Arrays

/**
 * ChairPlay's picture on a game's car screen while CarPlay connects again (owner, 2026-12-08) or ChairPlay closes
 * (2026-12-12): a ready [Sprite], the chair and its text in Segoe UI Variable (desktop-docs/mockups/splash), in the
 * middle of black, sized by the picture's height.
 */
internal object Splash {
    /** The splash of sprite [name] as [width]x[height] BGRA, opaque, for FrameSink.publish; [aspect] as Sprite.forLines. */
    fun picture(width: Int, height: Int, name: String = CONNECTING, aspect: Double = 1.0): ByteBuffer {
        val sprite = checkNotNull(sprites()["/splash/$name.bgra"]) { "no splash $name" }.forLines(height, aspect)
        val frame = IntArray(width * height)
        Arrays.fill(frame, BLACK)
        sprite.over(frame, width, height, (width - sprite.width) / 2, (height - sprite.height) / 2)
        return Sprite.bgra(frame)
    }

    private const val BLACK = 0xFF000000.toInt()

    /** The sprites, by their files in src/main/resources/splash. */
    const val CONNECTING = "connecting"

    /** While ChairPlay closes (owner, 2026-12-12). */
    const val SHUTTING_DOWN = "shutting-down"

    // Read in the background from the start (FrameOutput names this object then), not as ChairPlay closes.
    private val sprites = Sprite.readAhead(listOf(CONNECTING, SHUTTING_DOWN).map { "/splash/$it.bgra" })
}
