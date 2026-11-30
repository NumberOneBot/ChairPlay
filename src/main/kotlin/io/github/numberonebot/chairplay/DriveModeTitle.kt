package io.github.numberonebot.chairplay

private const val DRIVE_MODE = "drive mode"

/**
 * Drive mode in one window's title: the AltScreen's while it is on, else the main window's. The window loop's [pass]
 * gives the state each time; a title is set only when it changes, as each one set wakes the loop again.
 */
internal class DriveModeTitle(
    private val main: (String?) -> Unit,
    private val alt: (String?) -> Unit,
    private val text: String = DRIVE_MODE,
) {
    private var shown: Pair<Boolean, Boolean>? = null

    fun pass(drive: Boolean, altscreenOn: Boolean) {
        val next = (drive && !altscreenOn) to (drive && altscreenOn)
        if (next == shown) return
        shown = next
        main(text.takeIf { next.first })
        alt(text.takeIf { next.second })
    }
}
