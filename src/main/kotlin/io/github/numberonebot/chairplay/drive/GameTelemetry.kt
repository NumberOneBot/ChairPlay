package io.github.numberonebot.chairplay.drive

import io.github.numberonebot.chairplay.bridge.BridgeControls
import io.github.numberonebot.chairplay.bridge.BridgePause
import io.github.numberonebot.chairplay.bridge.BridgeTouch
import io.github.numberonebot.chairplay.bridge.GameBrightnessSet
import io.github.numberonebot.chairplay.bridge.External
import io.github.numberonebot.chairplay.bridge.HeadScene
import io.github.numberonebot.chairplay.bridge.TelemetryInput
import io.github.numberonebot.chairplay.bridge.TelemetryRecord
import io.github.numberonebot.chairplay.config.CarDisplay

/**
 * A game's telemetry file while bridge.telemetry is on, whatever the GPS does (owner, 2026-11-24): looked at on the
 * status tick while no game is there ([lookForGame]), read on the window loop while one is ([pass]), and closed there
 * ([close]); the lock keeps the two apart. Each pass sends the game's controls through [controls] and its look through
 * [theme]; what it says of the car is the GPS car's to follow.
 */
internal class GameTelemetry(private val open: () -> TelemetryInput, private val wake: () -> Unit) {
    val controls = BridgeControls()
    val pause = BridgePause()
    val touch = BridgeTouch()

    /**
     * Hears the game's car display once per change, on the window loop: the app puts it in force and reconnects; null
     * once when a record gives none (the game gone), and the app holds it no more.
     */
    @Volatile var display: (CarDisplay?) -> Unit = {}
    /** Hears the game's look once per change, on the window loop: dark or light, null as the game gives it back. */
    @Volatile var theme: (Boolean?) -> Unit = {}
    /** The player's head while a fresh record gives one, for the music's head stage on its own thread; else null. */
    @Volatile var head: HeadScene? = null
        private set
    /**
     * Hears the input profile the game holds, and one it holds over it (its cockpit cursor's), once per change of either,
     * on the window loop; null as it gives them back or goes quiet.
     */
    @Volatile var profile: (String?, String?) -> Unit = { _, _ -> }
    private var lastProfile: Pair<String?, String?> = null to null
    /** Hears each fresh record's brightness to take and whether an app sends at all (GameBrightness.given). */
    @Volatile var brightness: (GameBrightnessSet?, Boolean) -> Unit = { _, _ -> }
    /** Hears on each pass whether the cab's screen is off, the car switched off (flag bit 19); false with no game. */
    @Volatile var screenOff: (Boolean) -> Unit = {}
    // The car display and the look the game sent last; the window loop's thread only.
    private var lastDisplay: CarDisplay? = null
    private var lastDark: Boolean? = null
    private val lock = Any()
    private var reader: TelemetryInput? = null
    @Volatile private var there = false

    /**
     * The status tick's look for a game, four times a second while none is there: one sending or paused wakes the window
     * loop, which reads it from its next pass until it is gone.
     */
    fun lookForGame() {
        synchronized(lock) {
            if (there || poll() == External.Absent) return
            there = true
        }
        wake()
    }

    /** A pass of the window loop: what the game says now, its controls sent; Absent while none is there. */
    fun pass(): External {
        if (!there) return External.Absent
        val said = poll()
        if (said == External.Absent) there = false
        give(synchronized(lock) { reader?.fresh })
        return said
    }

    /**
     * What the game says in [fresh] to each part it works; null, a game quiet for half a second or the file closed, lets
     * go of all it held: the knob, the finger, the look, the input profile and the display. One way for both, so a part
     * added later is let go on close too (owner, 2026-12-11: the profile was not).
     */
    private fun give(fresh: TelemetryRecord?) {
        controls.update(fresh?.controls)
        pause.update(fresh?.paused, fresh?.play)
        touch.update(fresh?.touch)
        head = fresh?.head?.let { HeadScene(it, fresh.cab) }
        brightness(fresh?.brightness, fresh != null)
        dark(fresh?.dark)
        screenOff(fresh?.screenOff == true)
        val named = fresh?.profile to fresh?.profileOver
        if (named != lastProfile) {
            lastProfile = named
            profile(named.first, named.second)
        }
        val given = fresh?.display
        if (given != lastDisplay) {
            lastDisplay = given
            display(given)
        }
    }

    /** Whether the game's latest record gives the car's place (flag bit 8). */
    val positioned: Boolean get() = synchronized(lock) { reader?.latest?.position == true }

    /**
     * When the window loop reads the game next: every frame while it sends controls, a paused one too, as its menus are
     * where they are wanted most, or a head, which the music follows; else 20 times a second while it is there, to see it
     * go; null with none.
     */
    fun due(): Double? = when {
        !there -> null
        synchronized(lock) { reader?.fresh?.let { it.controls != null || it.head != null } } == true -> DriveControl.FRAME_SECONDS
        else -> DriveControl.GAMEPAD_POLL_SECONDS
    }

    /** bridge.telemetry off: the file closes, and all the game held is let go ([give]). */
    fun close() {
        synchronized(lock) {
            reader?.close()
            reader = null
            there = false
        }
        give(null)
    }

    private fun dark(dark: Boolean?) {
        if (dark == lastDark) return
        lastDark = dark
        theme(dark)
    }

    private fun poll(): External = synchronized(lock) { (reader ?: open().also { reader = it }).poll() }
}
