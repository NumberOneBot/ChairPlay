package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.phone.MediaKey

/**
 * Treats a game's pause like a car switched off: the iPhone's music pauses, then resumes.
 *
 * The game pauses (telemetry flag bit 2) in its menus, car choice and replays. Music resumes only if it played then.
 * We send pause and play, not the toggle, so a track still starting, not yet reported as playing, pauses too.
 * Calls and prompts are not touched. Called on the window loop only.
 */
class BridgePause {
    @Volatile var send: (Control) -> Unit = {}
    @Volatile var playing: () -> Boolean = { false }

    private var paused = false
    // Whether the music played as the game paused, so resuming plays it again.
    private var played = false
    private var lastPlay: Boolean? = null
    private var wantPlay = false

    /** The pause and play flags of the latest fresh record; null (game quiet or gone) changes nothing. */
    fun update(paused: Boolean?, play: Boolean? = null) {
        var resumed = false
        if (paused != null && paused != this.paused) {
            this.paused = paused
            if (paused) {
                played = playing()
                send(PAUSE)
            } else if (played) {
                send(PLAY)
                resumed = true
            }
        }
        // The app's play flag (bit 16) is like a car's ignition: turning on plays the music once the game is not paused.
        // The first record's value is only a baseline.
        if (play == false) wantPlay = false
        if (play == true && lastPlay == false) wantPlay = true
        if (play != null) lastPlay = play
        if (wantPlay && !this.paused) {
            wantPlay = false
            if (!resumed) send(PLAY)
        }
    }

    private companion object {
        val PAUSE = Control.Media(MediaKey.PAUSE)
        val PLAY = Control.Media(MediaKey.PLAY)
    }
}
