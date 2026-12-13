package io.github.numberonebot.chairplay

/** Brief volume feedback in the controls title and the main title alike. */
internal class VolumeTitle(
    private val controls: (String?) -> Unit,
    private val main: (String?) -> Unit,
    private val clock: () -> Long = System::nanoTime,
) {
    private var until: Long? = null

    /** Every press renews the feedback, including a step at 0 or 100 percent. Safe from the page's thread too. */
    @Synchronized
    fun show(level: Int, muted: Boolean) {
        until = clock() + 2_000_000_000L
        display(if (muted) "🔇 Muted" else "${when { level == 0 -> "🔇"; level <= 33 -> "🔈"; level <= 66 -> "🔉"; else -> "🔊" }} $level%")
    }

    /** Seconds until another window-loop pass is needed; null when there is no feedback left. */
    @Synchronized
    fun pass(): Double? {
        val remaining = (until ?: return null) - clock()
        if (remaining > 0) return remaining / 1_000_000_000.0
        until = null
        display(null)
        return null
    }

    private fun display(notice: String?) {
        controls(notice)
        main(notice)
    }
}
