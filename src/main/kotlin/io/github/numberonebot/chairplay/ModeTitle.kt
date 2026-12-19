package io.github.numberonebot.chairplay

import io.github.numberonebot.chairplay.input.InputProfiles

private const val DRIVE_MODE = "Drive mode"
private const val GLOBAL_CONTROLLERS = "Global controllers"
private const val LOCK = "🔒"  // U+1F512, a title bar's text has no icons

/**
 * Shows the active modes in the window titles.
 *
 *  - Drive mode: in the AltScreen's title while it shows, else the main window's, so it is in sight.
 *  - The input profile, unless Default; on Default, global controllers. Main window only.
 * The window loop's [pass] gives the state; a title is set only on change, since each set wakes the loop again.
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
        // A lock after the name while the profile is limited to fewer keys, as on the Input page.
        val named = "Bindings: $profile${if (locked) " $LOCK" else ""}".takeUnless { InputProfiles.isDefault(profile) && !locked }
        // A profile's name says enough; global controllers show only on Default.
        val main = listOfNotNull(mainDrive, named ?: this.controllers.takeIf { controllers }).joinToString(" · ").ifEmpty { null }
        val next = main to this.drive.takeIf { drive && altscreenShown }
        if (next == shown) return
        shown = next
        main(next.first)
        alt(next.second)
    }
}
