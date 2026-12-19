package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.platform.OneCopyClaim
import io.github.numberonebot.chairplay.platform.Platforms
import java.io.Closeable
import kotlin.system.exitProcess

/**
 * One ChairPlay on this PC, whatever its folder.
 *
 * [InstanceLock] only locks a copy's own folder, so an installed and a portable copy could fight over Bluetooth
 * and port 7000. A running copy holds a name in the user's session; a copy that finds it taken knows another runs.
 */
internal object OneCopy {
    const val NAME = "ChairPlay"

    /** How long a copy that is ending may still hold the name after letting go of its folder. */
    const val GOING_WAIT_MILLIS = 5_000L
}

/** The copy held for the whole run; never closed, so it goes with the process. */
private var held: Closeable? = null

/**
 * Holds the claim for this run. If a copy from another folder runs, says so ([show]) and ends before a session starts.
 */
internal fun claimOneCopy(
    waitMillis: Long,
    show: (String) -> Unit = { Platforms.current.shell.showError(it) },
    exit: (Int) -> Unit = { exitProcess(it) },
    claim: OneCopyClaim = Platforms.current.oneCopy,
) {
    held = claim.claim(OneCopy.NAME, waitMillis) ?: run {
        log("another ChairPlay is running from another folder; this one ends")
        runCatching { show("ChairPlay is already running from another folder. Close it, then start this one again.") }
        exit(1)
        return
    }
}
