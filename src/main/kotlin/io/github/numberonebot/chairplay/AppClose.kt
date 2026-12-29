package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.carplay.CarPlayProtocol
import io.github.numberonebot.chairplay.drive.Driving
import io.github.numberonebot.chairplay.ui.ChairPlayUi
import java.util.concurrent.ExecutorService

/**
 * Closes each part in turn as the process ends; Main's game.closing already removed the window and the shared picture.
 *
 * A USB simulation stops as on an explicit stop, within its budget, and its switch stays saved.
 */
internal fun closeAtExit(
    controls: AppControls,
    gps: AppGps,
    driving: Driving,
    ui: ChairPlayUi,
    themeWatch: ExecutorService,
    carPlay: CarPlayProtocol,
    touchSender: ExecutorService,
) = Runtime.getRuntime().addShutdownHook(Thread {
    closeInSteps(
        "controls" to controls::close,
        "GPS" to gps::close,
        "driving" to driving::close,
        "settings UI" to ui::close,
        "theme watch" to { themeWatch.shutdownNow() },
        "CarPlay session" to carPlay::close,
        "touch sender" to { touchSender.shutdownNow() },
    )
})

/**
 * Runs the shutdown hook's [steps] in order, logging each start and duration, so a stuck close shows where.
 * A step that fails is logged and the next one runs. The lines are warnings, so a release's log has them.
 */
internal fun closeInSteps(vararg steps: Pair<String, () -> Unit>) {
    warn("closing: the shutdown hook runs")
    for ((name, step) in steps) {
        val start = System.nanoTime()
        warn("closing: $name")
        runCatching(step).onFailure { warn("closing: $name failed: $it") }
        warn("closing: $name done in ${(System.nanoTime() - start) / 1_000_000} ms")
    }
}
