package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.AreaRect
import io.github.numberonebot.chairplay.config.WindowSize

/** Scales [rect] from the [display]'s pixels to a [width]x[height] picture's, edge by edge (FrameOutput's safe area). */
internal fun scaledSafe(rect: AreaRect, display: WindowSize, width: Int, height: Int): AreaRect {
    if (display.width == width && display.height == height) return rect
    fun along(value: Int, picture: Int, of: Int) = Math.round(value.toDouble() * picture / of).toInt()
    val left = along(rect.x, width, display.width)
    val top = along(rect.y, height, display.height)
    val right = along(rect.x + rect.width, width, display.width)
    val bottom = along(rect.y + rect.height, height, display.height)
    return AreaRect(left, top, right - left, bottom - top)
}
