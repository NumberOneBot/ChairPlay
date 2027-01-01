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
import kotlin.math.abs

/**
 * Reads a game's telemetry file while bridge.telemetry is on, whatever the GPS does.
 *
 * The status tick looks for a game ([lookForGame]); the window loop reads it ([pass]) and closes it ([close]).
 * The lock keeps the two threads apart. Each pass hands the game's controls, look and car to their users.
 */
internal class GameTelemetry(private val open: () -> TelemetryInput, private val wake: () -> Unit) {
    val controls = BridgeControls()
    val pause = BridgePause()
    val touch = BridgeTouch()

    /**
     * Hears the game's car display once per change, on the window loop; the app applies it and reconnects.
     *
     * Null once when the game is gone, and the app releases it.
     */
    @Volatile var display: (CarDisplay?) -> Unit = {}
    /** Hears the game's dark or light look once per change, on the window loop; null when the game releases it. */
    @Volatile var theme: (Boolean?) -> Unit = {}
    /** The player's head from a fresh record, for the music's head stage on its own thread; else null. */
    @Volatile var head: HeadScene? = null
        private set
    /** The car's speed from a fresh record, in m/s whichever way it drives; else null. */
    @Volatile var speed: Double? = null
        private set
    /**
     * Hears the game's input profile and the one over it (its cockpit cursor's), once per change, on the window loop.
     *
     * Null when the game releases them or goes quiet.
     */
    @Volatile var profile: (String?, String?) -> Unit = { _, _ -> }
    private var lastProfile: Pair<String?, String?> = null to null
    /** Hears each fresh record's brightness, and whether a game sends at all (GameBrightness.given). */
    @Volatile var brightness: (GameBrightnessSet?, Boolean) -> Unit = { _, _ -> }
    /** Hears each pass whether the cab screen is off because the car is (flag bit 19); false with no game. */
    @Volatile var screenOff: (Boolean) -> Unit = {}
    /** Hears from each fresh record whether the app has a screen of its own (flag bit 21); a quiet game changes nothing. */
    @Volatile var appScreen: (Boolean) -> Unit = {}
    // The car display and look the game sent last. Window loop thread only.
    private var lastDisplay: CarDisplay? = null
    private var lastDark: Boolean? = null
    private val lock = Any()
    private var reader: TelemetryInput? = null
    @Volatile private var there = false

    /**
     * Looks for a game; the status tick calls it four times a second while none is there.
     *
     * A game found wakes the window loop, which reads it from then on until it is gone.
     */
    fun lookForGame() {
        synchronized(lock) {
            if (there || poll() == External.Absent) return
            there = true
        }
        wake()
    }

    /** Reads what the game says now and hands out its controls; Absent while none is there. */
    fun pass(): External {
        if (!there) return External.Absent
        val said = poll()
        if (said == External.Absent) there = false
        give(synchronized(lock) { reader?.fresh })
        return said
    }

    /**
     * Hands [fresh] to each part the game works.
     *
     * Null (game quiet for half a second, or file closed) releases everything: knob, finger, look, profile and display.
     * Both cases share this path so a part added later is released on close too.
     */
    private fun give(fresh: TelemetryRecord?) {
        // First, so a record that offers the app's screen can press its button too.
        fresh?.let { appScreen(it.appScreen) }
        controls.update(fresh?.controls)
        pause.update(fresh?.paused, fresh?.play)
        touch.update(fresh?.touch)
        head = fresh?.head?.let { pose -> fresh.speakers?.let { HeadScene(pose, it, fresh.cab) } }
        speed = fresh?.takeIf { it.position || it.gauges }?.speed?.let(::abs)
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

    /** True when the game's latest record gives the car's position (flag bit 8). */
    val positioned: Boolean get() = synchronized(lock) { reader?.latest?.position == true }

    /**
     * Seconds until the window loop reads the game again.
     *  - every frame while it sends controls (paused too, for its menus) or a head the music follows;
     *  - else 20 times a second, to notice it leave;
     *  - null with no game.
     */
    fun due(): Double? = when {
        !there -> null
        synchronized(lock) { reader?.fresh?.let { it.controls != null || it.head != null } } == true -> DriveControl.FRAME_SECONDS
        else -> DriveControl.GAMEPAD_POLL_SECONDS
    }

    /** Closes the file when bridge.telemetry turns off, and releases all the game held. */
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
