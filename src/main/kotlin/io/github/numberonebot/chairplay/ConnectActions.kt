package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.config.DesktopConfig
import io.github.numberonebot.chairplay.input.Control
import io.github.numberonebot.chairplay.ui.ChairPlayUi
import io.github.numberonebot.chairplay.ui.UiActions
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicReference

private const val PREVIOUS_RUN_WAIT_MILLIS = 15_000L

/** Held for the life of the process; the system lets go of it when the process ends. */
private val instanceLock = AtomicReference<InstanceLock?>()

/**
 * The start screen's Connect, Reconnect, and Disconnect.
 *
 * Connect waits for [lockReady], so it never starts while a previous run still holds the iPhone.
 */
internal fun uiActions(
    lockReady: CountDownLatch,
    title: MainTitle,
    audio: AppAudio,
    controls: AppControls,
    start: () -> Unit,
    stop: () -> Unit,
): UiActions = object : UiActions {
    override fun connect() = Thread({
        lockReady.await()
        title.connecting()
        start()
    }, "connect").apply { isDaemon = true }.start()

    override fun reconnect() = controls.send(Control.Reconnect)

    override fun disconnect() {
        log("disconnecting at the user's request")
        title.reconnecting.set(false)
        audio.fadeOut()
        Thread(stop, "disconnect").apply { isDaemon = true }.start()
    }
}

/**
 * Takes the app folder's lock and the one-copy claim, then opens [lockReady] and connects if the UI says so.
 * Only then do other apps get this copy's port and picture ([game]).
 *
 * A previous run that is still ending its session holds the iPhone's Bluetooth channel, so this waits for it first.
 * It runs on its own thread, so the windows open meanwhile.
 */
internal fun connectAfterPreviousRun(
    dir: Path,
    config: DesktopConfig,
    title: MainTitle,
    ui: ChairPlayUi,
    game: GameScreens,
    lockReady: CountDownLatch,
    start: () -> Unit,
) = Thread({
    instanceLock.set(InstanceLock.acquire(dir, PREVIOUS_RUN_WAIT_MILLIS) {
        warn("the previous run is still closing; waiting for it")
        title.closingPrevious()
    })
    // Then only one copy runs, installed or portable, whatever its folder.
    claimOneCopy(OneCopy.GOING_WAIT_MILLIS)
    ui.announce()
    game.share()
    lockReady.countDown()
    if (ui.connectsAtStart) {
        title.connecting()
        start()
    } else {
        log(if (config.wifi == null) "no Wi-Fi network set; enter it on the start screen" else "waiting for Connect on the start screen")
        title.notConnected()
    }
}, "instance-lock").apply { isDaemon = true }.start()
