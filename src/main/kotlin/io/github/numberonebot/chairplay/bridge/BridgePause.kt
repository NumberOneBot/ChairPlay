package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.phone.MediaKey

/**
 * A game's pause (telemetry flag bit 2: its menus, car choice, replays) as a car switched off (owner, 2026-11-24): the
 * iPhone's music, if [playing], pauses as the game pauses, and plays again as the game goes on, if this paused it. Music
 * the player started meanwhile is left as it is; calls and prompts are not touched. [send] takes the play/pause key, as
 * the keys' does. Called on the window loop only.
 */
class BridgePause {
    @Volatile var send: (Control) -> Unit = {}
    @Volatile var playing: () -> Boolean = { false }

    private var paused = false
    // Whether the music stands paused by this.
    private var ours = false
    private var lastPlay: Boolean? = null
    private var wantPlay = false

    /** The game's pause and play in its latest fresh record; null with none (a game quiet or gone), which changes nothing. */
    fun update(paused: Boolean?, play: Boolean? = null) {
        val resumed = pause(paused)
        // The app's play (flag bit 16, as a car's ignition: owner, 2026-12-13) turning on plays the music not playing,
        // once the pause lets it; the first record's is no turn. Music the pause played again is left as it is.
        if (play == false) wantPlay = false
        if (play == true && lastPlay == false) wantPlay = true
        if (play != null) lastPlay = play
        if (wantPlay && !this.paused) {
            wantPlay = false
            if (!resumed && !playing()) send(TOGGLE)
        }
    }

    /** The game's pause; true when this played the music again now. */
    private fun pause(paused: Boolean?): Boolean {
        if (paused == null || paused == this.paused) return false
        this.paused = paused
        if (paused) {
            if (playing()) {
                send(TOGGLE)
                ours = true
            }
        } else if (ours) {
            ours = false
            if (!playing()) {
                send(TOGGLE)
                return true
            }
        }
        return false
    }

    private companion object {
        val TOGGLE = Control.Media(MediaKey.PLAY_PAUSE)
    }
}
