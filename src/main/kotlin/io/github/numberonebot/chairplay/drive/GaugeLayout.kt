package io.github.numberonebot.chairplay.drive

import kotlin.math.min

/**
 * Places the two gauge wells in a window; the HUD keeps its song and route between them.
 *
 * Large wells are centred vertically. Small ones are the large scaled to [small] about a point near a lower corner
 * ([corner], mirrored on the right), so they sit as far from the bottom as from the sides.
 * Smallness runs from 0 (large) to 1 (small), so a switch can animate the scale.
 */
object GaugeLayout {
    /** A large well's radius: as tall as the window allows, at most about a sixth of its width. */
    fun radius(width: Float, height: Float): Float = min(height * 0.46f, width * 0.17f)

    /** The space between a large well and the window's edges. */
    fun margin(height: Float): Float = height * 0.04f

    /** The wells' scale at [smallness] (0 large, 1 small). */
    fun scale(smallness: Float, small: Float): Float = 1f + (small - 1f) * smallness

    /** The point the left well scales about: one margin from the side, and low enough that a small well sits a margin up. */
    fun corner(width: Float, height: Float, small: Float): Pair<Float, Float> {
        val margin = margin(height)
        // Wells that keep their size move about no point, and the division below has no answer for them.
        if (small == 1f) return margin to height - margin
        // The scaled well's bottom, py + small * (height / 2 + radius - py), at height - margin.
        val y = (height - margin - small * (height / 2 + radius(width, height))) / (1 - small)
        return margin to y
    }

    /** The free span between the wells at [smallness], as x from and to. */
    fun between(width: Float, height: Float, smallness: Float, small: Float): Pair<Float, Float> {
        val edge = margin(height) + 2 * radius(width, height) * scale(smallness, small)
        return edge to width - edge
    }
}
