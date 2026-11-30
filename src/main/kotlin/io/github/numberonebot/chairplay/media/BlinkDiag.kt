package io.github.numberonebot.chairplay.media

// DIAG blink: remove after. The whole file: the way back from the settings to CarPlay, for the picture that blinks
// twice. Lines start with "DIAG blink"; the log's own time is in ms, "+N ms" counts from the watch's start. A watch
// opens on a screen request or change, a change of the main window's fade, a picture cleared, or the web view shown or
// hidden, and lasts WATCH_MS after the last of them; outside a watch nothing is logged.

import io.github.numberonebot.chairplay.appLog

internal object BlinkDiag {
    private const val WATCH_MS = 1_000L

    @Volatile
    private var until = 0L

    @Volatile
    private var startedAt = 0L

    // The main window's GL thread only.
    private var watching = false
    private var lastPass = 0L
    private var lastTarget: Boolean? = null
    private var lastShown: Boolean? = null
    private var lastBrightness = 1f
    private var refresh = false
    private var fresh = -1
    private var web: Boolean? = null

    private fun log(message: String) = appLog.info("DIAG blink $message")

    private fun active() = System.nanoTime() < until

    private fun at() = (System.nanoTime() - startedAt) / 1_000_000

    private fun open(reason: String) {
        val now = System.nanoTime()
        if (now >= until) startedAt = now
        until = now + WATCH_MS * 1_000_000
        log("watch +${at()} ms: $reason")
    }

    private fun name(covers: Boolean?) = when (covers) { true -> "ui"; false -> "carplay"; null -> "-" }

    // The thread and the app's frames that called, nearest first: a key, the page's request, the car button, a session.
    private fun source(): String = Thread.currentThread().name + ": " + Throwable().stackTrace.asSequence()
        .filter { it.className.startsWith("io.github.numberonebot") && !it.className.contains("BlinkDiag") && !it.className.endsWith("UiModel") }
        .take(5).joinToString(" < ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }

    /** UiModel.show: [screen] asked for while [current] shows, whether it changes anything or not. */
    fun request(screen: Any, current: Any) = open("request show $screen (now $current) from ${source()}")

    /** UiModel.update: the screen changed. */
    fun screen(from: Any, to: Any) = open("model screen $from -> $to from ${source()}")

    /** UiServer.events: the page was told the state, with its screen; its own fade (shell.css) starts on this. */
    fun told(screen: Any?) {
        if (active()) log("page told screen=$screen +${at()} ms")
    }

    /** EmbeddedUi.layout, the main window's page: the web view shown or hidden. */
    fun web(shown: Boolean, width: Int, height: Int) {
        web = shown
        open("web view ${if (shown) "SHOWN" else "HIDDEN"} at ${width}x$height")
    }

    /** The refresh callback of the main window ([main]) runs a pass now ([runs]: no pass was under way). */
    fun refresh(main: Boolean, runs: Boolean) {
        if (main && runs) refresh = true
    }

    /** VideoWindow: the main window clears its picture (a session's end or Disconnect). */
    fun cleared(main: Boolean) {
        if (main) open("picture cleared: black until the next one")
    }

    /** VideoWindow: a picture came to the main window; its brightness is logged while a watch lasts. */
    fun picture(main: Boolean, frame: DecodedFrame) {
        if (main && active()) fresh = meanLuma(frame)
    }

    /**
     * VideoWindow, each pass of the main window after the dimming: [covers] the page wants to cover (the fade's target),
     * [cover] the child's fade (clock System.nanoTime read on each pass, Fade.FADE_MILLIS each half), [content] the view
     * fade's brightness, [picture] whether there is a picture to draw.
     */
    fun frame(main: Boolean, covers: Boolean?, cover: Fade<Boolean>?, content: Float, picture: Boolean) {
        if (!main) return
        val now = System.nanoTime()
        val gap = if (lastPass == 0L) 0 else (now - lastPass) / 1_000_000
        lastPass = now
        val shown = cover?.shown
        val brightness = cover?.brightness ?: 1f
        if (lastTarget != null && covers != lastTarget) {
            val restart = lastShown != lastTarget || lastBrightness < 1f
            open("fade ${if (restart) "RESTART" else "start"} to ${name(covers)} at brightness ${"%.2f".format(lastBrightness)} " +
                "(showing ${name(lastShown)}), $gap ms since the last pass (Fade clock: nanoTime per pass, ${Fade.FADE_MILLIS} ms each half)")
        }
        if (lastShown != null && shown != lastShown) log("fade at black +${at()} ms: shows ${name(shown)} now")
        if (lastBrightness < 1f && brightness >= 1f && shown == covers) log("fade end +${at()} ms: ${name(shown)} at full brightness")
        if (active()) {
            watching = true
            val dim = 1f - minOf(brightness, content)
            log("frame +${at()} ms gap $gap ms ${if (refresh) "refresh" else "loop"} target=${name(covers)} shown=${name(shown)} " +
                "bright=${"%.2f".format(brightness)} view=${"%.2f".format(content)} dim=${"%.2f".format(dim)} web=${when (web) { true -> "shown"; false -> "hidden"; null -> "-" }} " +
                "picture=${if (picture) "yes" else "none"} fresh=${if (fresh >= 0) "luma $fresh" else "-"}")
        } else if (watching) {
            watching = false
            log("watch end")
        }
        lastTarget = covers
        lastShown = shown
        lastBrightness = brightness
        refresh = false
        fresh = -1
    }
}
