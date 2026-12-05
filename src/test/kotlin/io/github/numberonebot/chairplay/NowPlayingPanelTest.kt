package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.data.Artwork
import io.github.numberonebot.chairplay.data.NowPlaying
import io.github.numberonebot.chairplay.data.PhoneDataSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** NowPlayingPanel: the session's track in Windows' media panel (owner, 2026-12-06), told only when it changes. */
class NowPlayingPanelTest {
    private val shown = mutableListOf<PanelTrack?>()
    private val panel = NowPlayingPanel(shown::add)
    private val cover = Artwork(3, byteArrayOf(1, 2))

    private fun playing(title: String?, playing: Boolean = true, artwork: Artwork? = cover) = PhoneDataSnapshot(
        nowPlaying = NowPlaying(title = title, artist = "Coastline", album = "Night", playing = playing), artwork = artwork,
    )

    @Test fun `a track shows its title, artist, album, state, and cover`() {
        panel.changed(playing("Night Drive"))
        assertEquals(PanelTrack("Night Drive", "Coastline", "Night", playing = true, cover = cover), shown.single())
    }

    @Test fun `the same track is told once, a pause again`() {
        panel.changed(playing("Night Drive"))
        panel.changed(playing("Night Drive"))
        panel.changed(playing("Night Drive", playing = false))
        assertEquals(listOf(true, false), shown.map { it?.playing })
    }

    @Test fun `no title or no session takes it out of the panel, once`() {
        panel.changed(playing("Night Drive"))
        panel.changed(playing(null))
        panel.changed(PhoneDataSnapshot())
        assertEquals(2, shown.size)
        assertNull(shown.last())
    }
}
