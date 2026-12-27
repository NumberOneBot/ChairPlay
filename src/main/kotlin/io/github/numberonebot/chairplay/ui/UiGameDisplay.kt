package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.config.GameDisplays

/**
 * A game's car display as the CarPlay page shows it, in place of the display settings.
 *
 * While the page's own dock is auto, its driver side row follows the game's driving side and dock (display.dock's
 * words). Corners, Frame rate, and Touchscreen follow the game's. Null values: an older record, or no word on them.
 * [held]: the game still gives it, so the page's fields are off.
 */
fun CarDisplay.state(held: Boolean) = mapOf(
    "width" to width, "height" to height, "widthMm" to widthMm, "heightMm" to heightMm,
    "rightHandDrive" to rightHandDrive, "dock" to dock?.name?.lowercase(), "roundedCorners" to roundedCorners,
    "safe" to mapOf("top" to safe.top, "left" to safe.left, "right" to safe.right, "bottom" to safe.bottom),
    "drawOutsideSafe" to drawOutsideSafe, "fps" to fps, "touch" to touch?.name?.lowercase(), "held" to held,
)

/** The settings a game's car display stands in for. */
private val GAME_DISPLAY_KEYS = setOf(
    "display.width", "display.height", "display.fps", "display.physical.width.mm", "display.physical.height.mm", "display.ppi",
    "display.dock", "display.right.hand.drive", "display.corners", "display.touch", "display.safe.draw.outside",
    "display.safe.top", "display.safe.left", "display.safe.right", "display.safe.bottom",
)

/**
 * Drops the game's display when the page saves one of these settings after the game has gone.
 *
 * The file's display is then in force again at the next connection. While the game gives it, its fields are off,
 * and its dock gives way to the file's by DisplaySettings' own rule.
 */
internal fun GameDisplays.saved(saved: Map<String, String>) {
    if (gameDisplay() != null && !gameDisplayHeld() && saved.keys.any { it in GAME_DISPLAY_KEYS }) dropGameDisplay()
}
