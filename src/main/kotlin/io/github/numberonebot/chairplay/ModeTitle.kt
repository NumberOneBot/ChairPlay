package io.github.numberonebot.chairplay

private const val DRIVE_MODE = "drive mode"
private const val GLOBAL_CONTROLLERS = "global controllers"

/**
 * The modes on in the windows' titles: drive mode in the AltScreen's while its window shows, else the main window's, so
 * the title that says it is one in sight; global controllers in the main window's only, never the AltScreen's (owner,
 * 2026-11-30). The window loop's [pass] gives the state each time; a title is set only when it changes, as each one set
 * wakes the loop again.
 */
internal class ModeTitle(
    private val main: (String?) -> Unit,
    private val alt: (String?) -> Unit,
    private val drive: String = DRIVE_MODE,
    private val controllers: String = GLOBAL_CONTROLLERS,
) {
    private var shown: Pair<String?, String?>? = null

    fun pass(drive: Boolean, controllers: Boolean, altscreenShown: Boolean) {
        val mainDrive = this.drive.takeIf { drive && !altscreenShown }
        val main = listOfNotNull(mainDrive, this.controllers.takeIf { controllers }).joinToString(" · ").ifEmpty { null }
        val next = main to this.drive.takeIf { drive && altscreenShown }
        if (next == shown) return
        shown = next
        main(next.first)
        alt(next.second)
    }
}
