package io.github.numberonebot.chairplay.gps.usb

/**
 * How long each helper call may take, about 5 s an RPC.
 *
 * Each is a little above the helper's own bound for the same work, so the helper's precise error usually comes first.
 * A download has no total limit, only [prepareIdleMillis] without progress.
 */
data class HelperTimeouts(
    /** Start to hello and its reply; a frozen helper unpacks nothing (onedir) but imports a lot. */
    val helloMillis: Long = 15_000,
    val rpcMillis: Long = 5_000,
    /** Kept short because the channel polls discover once a second; the helper bounds usbmux at 3 s. */
    val discoverMillis: Long = 4_000,
    /** probe and tools-status open the USB developer tunnel (the helper bounds them at 15 s). */
    val probeMillis: Long = 20_000,
    val revealMillis: Long = 20_000,
    val openMillis: Long = 35_000,
    /** A set's reply; past it the helper counts as hung. Its own bound is 5 s. */
    val setMillis: Long = 7_000,
    /** close's reply; with [exitGraceMillis] it fits the 10 s shutdown budget. */
    val closeMillis: Long = 8_000,
    val exitGraceMillis: Long = 2_000,
    /** A ping after this long without a request keeps the session helper's 30 s watchdog quiet. */
    val heartbeatMillis: Long = 5_000,
    val prepareIdleMillis: Long = 180_000,
    val cancelGraceMillis: Long = 5_000,
    /** After a failed start, the control helper is started again no sooner than this. */
    val restartBackoffMillis: Long = 5_000,
)
