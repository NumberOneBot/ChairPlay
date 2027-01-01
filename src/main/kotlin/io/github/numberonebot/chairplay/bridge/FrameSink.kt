package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.AreaRect
import java.nio.ByteBuffer

/** Where [FrameOutput] publishes: each call gives null on success, else the error's text. */
internal interface FrameSink {
    /**
     * Creates the status file in state 0 if missing, kept for the whole run, so a launcher can find ChairPlay.
     * Writes the local API's port and the app version (empty for a development build) into it.
     */
    fun announce(uiPort: Int, version: String): String?

    /** Creates the shared side, and the status file when needed, in state 1 (waiting for the iPhone). */
    fun open(): String?

    /** One packed BGRA picture, stride `width * 4`, with its safe rect in its pixels; leaves state 2 (picture flowing). */
    fun publish(bgra: ByteBuffer, width: Int, height: Int, safe: AreaRect): String?

    /** 1 waiting for the iPhone, 3 picture frozen; publishing sets 2 again. */
    fun state(state: Int)

    /** Leaves state 0 and an empty texture name in the status file, which stays, and lets the textures go. */
    fun close()

    /** Writes what a game's screen shows to the status: 0 CarPlay, 1 the car's own; nothing when closed. */
    fun screen(screen: Int)

    /**
     * Sets how every picture looks from now on: darkened to [brightness] percent, with [pill] over it (GameOsd).
     * The last picture is published again with the new look, which survives a close and an open.
     * Safe from any thread, as the native side locks every frame call. Returns the error, or null.
     */
    fun look(brightness: Int, pill: GamePill?): String? = null

    /** Writes ChairPlay's brightness, percent, to the status file for an app to keep; safe from any thread. */
    fun brightness(percent: Int) {}

    /** Writes the phone's signal, 0 to 4 [bars], null while not known, to the status file; safe from any thread. */
    fun signal(bars: Int?) {}

    /** Adds the brightness keys' [steps] in the status file, for an app's own screen; safe from any thread. */
    fun appBrightness(steps: Int) {}
}
