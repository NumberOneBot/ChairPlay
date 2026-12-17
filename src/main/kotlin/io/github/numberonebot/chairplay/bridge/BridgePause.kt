package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.phone.MediaKey

/**
 * A game's pause (telemetry flag bit 2: its menus, car choice, replays) as a car switched off (owner, 2026-11-24): the
 * iPhone's music pauses as the game pauses, and plays again as the game goes on if it played then. Pause and play are
 * commands, not the toggle, so the pause goes whatever the iPhone says is playing: a track or station still starting
 * when the menu opened no longer starts there (owner, 2026-12-17). Calls and prompts are not touched. Called on the
 * window loop only.
 */
class BridgePause {
    @Volatile var send: (Control) -> Unit = {}
    @Volatile var playing: () -> Boolean = { false }

    private var paused = false
    // Whether the music played as the game paused, so going on plays it again.
    private var played = false
    private var lastPlay: Boolean? = null
    private var wantPlay = false

    /** The game's pause and play in its latest fresh record; null with none (a game quiet or gone), which changes nothing. */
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
        // The app's play (flag bit 16, as a car's ignition: owner, 2026-12-13) turning on plays the music, once the
        // pause lets it; the first record's is no turn.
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
