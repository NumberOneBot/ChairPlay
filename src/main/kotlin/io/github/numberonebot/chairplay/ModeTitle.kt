package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.input.InputProfiles

private const val DRIVE_MODE = "Drive mode"
private const val GLOBAL_CONTROLLERS = "Global controllers"

/**
 * The modes on in the windows' titles: drive mode in the AltScreen's while its window shows, else the main window's, so
 * the title that says it is one in sight; the input profile in force but Default (owner, 2026-12-12), or on
 * Default global controllers, in the main window's only, never the AltScreen's (owner, 2026-11-30). The window loop's [pass] gives the
 * state each time; a title is set only when it changes, as each one set wakes the loop again.
 */
internal class ModeTitle(
    private val main: (String?) -> Unit,
    private val alt: (String?) -> Unit,
    private val drive: String = DRIVE_MODE,
    private val controllers: String = GLOBAL_CONTROLLERS,
) {
    private var shown: Pair<String?, String?>? = null

    fun pass(drive: Boolean, controllers: Boolean, altscreenShown: Boolean, profile: String = InputProfiles.DEFAULT) {
        val mainDrive = this.drive.takeIf { drive && !altscreenShown }
        val named = "Bindings: $profile".takeUnless { InputProfiles.isDefault(profile) }
        // On a profile its bindings say enough; global controllers only on Default (owner, 2026-12-12).
        val main = listOfNotNull(mainDrive, named ?: this.controllers.takeIf { controllers }).joinToString(" · ").ifEmpty { null }
        val next = main to this.drive.takeIf { drive && altscreenShown }
        if (next == shown) return
        shown = next
        main(next.first)
        alt(next.second)
    }
}
