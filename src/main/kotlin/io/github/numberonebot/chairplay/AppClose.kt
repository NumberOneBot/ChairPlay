package io.github.numberonebot.chairplay

/**
 * Runs the shutdown hook's [steps] in order, logging each start and duration, so a stuck close shows where.
 * A step that fails is logged and the next one runs.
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
