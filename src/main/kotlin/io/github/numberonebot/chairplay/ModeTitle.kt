package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.input.InputProfiles

private const val DRIVE_MODE = "Drive mode"
private const val GLOBAL_CONTROLLERS = "Global controllers"
private const val LOCK = "🔒"  // U+1F512, a title bar's text has no icons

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

    fun pass(drive: Boolean, controllers: Boolean, altscreenShown: Boolean, profile: String = InputProfiles.DEFAULT, locked: Boolean = false) {
        val mainDrive = this.drive.takeIf { drive && !altscreenShown }
        // A lock after the name while the profile is kept to fewer keys, as on the Input page (owner, 2026-12-17).
        val named = "Bindings: $profile${if (locked) " $LOCK" else ""}".takeUnless { InputProfiles.isDefault(profile) && !locked }
        // On a profile its bindings say enough; global controllers only on Default (owner, 2026-12-12).
        val main = listOfNotNull(mainDrive, named ?: this.controllers.takeIf { controllers }).joinToString(" · ").ifEmpty { null }
        val next = main to this.drive.takeIf { drive && altscreenShown }
        if (next == shown) return
        shown = next
        main(next.first)
        alt(next.second)
    }
}
