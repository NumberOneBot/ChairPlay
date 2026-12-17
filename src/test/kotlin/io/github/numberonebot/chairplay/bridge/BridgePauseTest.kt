package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.phone.MediaKey
import org.junit.Assert.assertEquals
import org.junit.Test

/** A game's pause (telemetry flag bit 2) as a car switched off: the iPhone's music pauses and plays again (owner, 2026-11-24). */
class BridgePauseTest {
    private var playing = true
    private val sent = mutableListOf<Control>()
    private val pause = BridgePause().also {
        it.playing = { playing }
        it.send = { control -> sent += control }
    }
    private val pauseKey = Control.Media(MediaKey.PAUSE)
    private val playKey = Control.Media(MediaKey.PLAY)

    @Test
    fun `music playing pauses with the game and plays again as it goes on`() {
        pause.update(false)
        pause.update(true)
        pause.update(true)
        assertEquals(listOf(pauseKey), sent)
        pause.update(false)
        assertEquals(listOf(pauseKey, playKey), sent)
    }

    // Owner 2026-12-17: a track or station not started yet when the menu opened started there; the pause goes whatever
    // the iPhone said, and the game going on plays only music that played.
    @Test
    fun `the pause goes even with nothing playing, and going on plays nothing`() {
        playing = false
        pause.update(true)
        pause.update(false)
        assertEquals(listOf(pauseKey), sent)
    }

    // A game first found in its menu is a car switched off already.
    @Test
    fun `a game first found paused pauses the music`() {
        pause.update(true)
        assertEquals(listOf(pauseKey), sent)
    }

    // Owner 2026-12-13: an app's play (flag bit 16) turning on, as a car's ignition, plays the music.
    @Test
    fun `play turning on plays the music once per turn`() {
        pause.update(false, play = false)
        pause.update(false, play = true)
        pause.update(false, play = true)
        assertEquals(listOf(playKey), sent)
        pause.update(false, play = false)
        pause.update(false, play = true)
        assertEquals(listOf(playKey, playKey), sent)
    }

    // ChairPlay started with the car on already: no ignition turned on.
    @Test
    fun `play on in the first record plays nothing`() {
        pause.update(false, play = true)
        assertEquals(emptyList<Control>(), sent)
    }

    // While the pause holds the music (waiting for CarPlay on the car's screen), play waits too, and plays once.
    @Test
    fun `play waits for the pause to end and plays once`() {
        pause.update(false, play = false)
        pause.update(true, play = false)
        pause.update(true, play = true)
        assertEquals(listOf(pauseKey), sent)
        pause.update(false, play = true)
        assertEquals(listOf(pauseKey, playKey), sent)

        playing = false
        sent.clear()
        pause.update(true, play = false)
        pause.update(true, play = true)
        assertEquals(listOf(pauseKey), sent)
        pause.update(false, play = true)
        assertEquals(listOf(pauseKey, playKey), sent)
    }

    // A game quiet or gone says nothing of its pause: the music stays as it is.
    @Test
    fun `no record changes nothing`() {
        pause.update(true)
        pause.update(null)
        pause.update(null)
        assertEquals(listOf(pauseKey), sent)
        pause.update(false)
        assertEquals(listOf(pauseKey, playKey), sent)
    }
}
