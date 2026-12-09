package io.github.numberonebot.chairplay.ui

import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.config.GameDisplays

/**
 * A game's car display as the CarPlay page shows it in place of the display settings; its driving side and dock
 * (display.dock's words) the page holds the driver side row by while its own dock is auto, and its rounded corners the
 * page holds Corners by. Null ones: an older record, or no word on the corners.
 * [held]: the game still gives it, and the page's fields are off.
 */
fun CarDisplay.state(held: Boolean) = mapOf(
    "width" to width, "height" to height, "widthMm" to widthMm, "heightMm" to heightMm,
    "rightHandDrive" to rightHandDrive, "dock" to dock?.name?.lowercase(), "roundedCorners" to roundedCorners, "held" to held,
)

/** The settings a game's car display stands in for. */
private val GAME_DISPLAY_KEYS = setOf(
    "display.width", "display.height", "display.physical.width.mm", "display.physical.height.mm", "display.ppi",
    "display.dock", "display.right.hand.drive", "display.corners",
)

/**
 * One of them [saved] on the page once the game is gone drops the game's display (owner, 2026-12-08): the file's is in
 * force again at the next connection. While the game gives it, its fields are off, and its dock gives way to the file's
 * by DisplaySettings' own rule.
 */
internal fun GameDisplays.saved(saved: Map<String, String>) {
    if (gameDisplay() != null && !gameDisplayHeld() && saved.keys.any { it in GAME_DISPLAY_KEYS }) dropGameDisplay()
}
