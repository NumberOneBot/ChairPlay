package io.github.numberonebot.chairplay

private const val DRIVE_MODE = "drive mode"
private const val GLOBAL_CONTROLLERS = "global controllers"

/**
 * The modes on, drive mode and global controllers, in one window's title: the AltScreen's while it is on, else the main
 * window's. The window loop's [pass] gives the state each time; a title is set only when it changes, as each one set
 * wakes the loop again.
 */
internal class ModeTitle(
    private val main: (String?) -> Unit,
    private val alt: (String?) -> Unit,
    private val drive: String = DRIVE_MODE,
    private val controllers: String = GLOBAL_CONTROLLERS,
) {
    private var shown: Pair<String?, String?>? = null

    fun pass(drive: Boolean, controllers: Boolean, altscreenOn: Boolean) {
        val text = listOfNotNull(this.drive.takeIf { drive }, this.controllers.takeIf { controllers }).joinToString(" · ").ifEmpty { null }
        val next = text.takeIf { !altscreenOn } to text.takeIf { altscreenOn }
        if (next == shown) return
        shown = next
        main(next.first)
        alt(next.second)
    }
}
