package io.github.numberonebot.chairplay.hud

import io.github.numberonebot.chairplay.data.Artwork

/**
 * The cover the HUD draws for a song: the artwork the iPhone named for it, once it arrives.
 *
 * As playback starts, the iPhone names a new cover for the song on screen and sends it about 100 ms later.
 * Meanwhile the song keeps its old cover rather than blinking to the empty one.
 * Another song never shows the last one's cover.
 */
internal class SongCover {
    private var song: Any? = null
    private var cover: Artwork? = null

    /** The cover for [song], which names [artworkId], with [artwork] the last the iPhone sent; null for the empty one. */
    fun pick(song: Any, artworkId: Int?, artwork: Artwork?): Artwork? {
        if (song != this.song) {
            this.song = song
            cover = null
        }
        artwork?.takeIf { it.transferId == artworkId && it.size > 0 }?.let { cover = it }
        return cover
    }
}
