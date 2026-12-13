package io.github.numberonebot.chairplay

/**
 * The shutdown hook's [steps], in order, each logged as it starts and with how long it took (2026-12-12: a close that
 * stopped left no line saying where). A step that fails is logged and the next one runs.
 */
internal fun closeInSteps(vararg steps: Pair<String, () -> Unit>) {
    log("closing: the shutdown hook runs")
    for ((name, step) in steps) {
        val start = System.nanoTime()
        log("closing: $name")
        runCatching(step).onFailure { log("closing: $name failed: $it") }
        log("closing: $name done in ${(System.nanoTime() - start) / 1_000_000} ms")
    }
}
