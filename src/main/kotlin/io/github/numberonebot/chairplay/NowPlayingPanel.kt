package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.data.Artwork
import io.github.numberonebot.chairplay.data.PhoneDataSnapshot

/** A track as the system's media panel shows it; [cover] the iPhone's artwork, when it sent one. */
data class PanelTrack(val title: String, val artist: String, val album: String, val playing: Boolean, val cover: Artwork?)

/**
 * The CarPlay session's track in the system's media panel (owner, 2026-12-06): its title, artist, album, cover, and
 * whether it plays, [show]n as it changes; null takes it out, as a session ends or plays nothing with a title.
 */
class NowPlayingPanel(private val show: (PanelTrack?) -> Unit) {
    private var last: PanelTrack? = null
    private var told = false

    /** The iPhone's data as it is now. */
    @Synchronized
    fun changed(snapshot: PhoneDataSnapshot) {
        val playing = snapshot.nowPlaying
        val track = playing?.title?.takeIf(String::isNotBlank)?.let { title ->
            PanelTrack(title, playing.artist.orEmpty(), playing.album.orEmpty(), playing.playing, snapshot.artwork)
        }
        if (told && track == last) return
        if (!told && track == null) return
        told = true
        last = track
        show(track)
    }
}
