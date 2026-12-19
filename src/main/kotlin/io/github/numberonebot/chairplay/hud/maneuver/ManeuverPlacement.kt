package io.github.numberonebot.chairplay.hud.maneuver

import kotlin.math.roundToInt

/**
 * Where the renderer's texture goes so that the part of its frame the HUD shows fills a box.
 *
 * It holds the texture's size in pixels, at the box's scale up to [MAX_TEXTURE_WIDTH].
 * It also holds the rectangle the whole frame covers, which reaches past the box.
 *
 * The part shown is the renderer's maneuver crop, widened in two ways:
 *  - by [SIDE] frame pixels left and right, where the HUD fades the roads out instead of cutting them;
 *  - up to the frame's top, where the arrival flag stands above the crop.
 */
data class ManeuverPlacement(
    val textureWidth: Int,
    val textureHeight: Int,
    val frameX: Float,
    val frameY: Float,
    val frameWidth: Float,
    val frameHeight: Float,
) {
    companion object {
        const val SIDE = 22
        const val SHOWN_X = ManeuverNative.CROP_X - SIDE
        const val SHOWN_Y = 0
        const val SHOWN_WIDTH = ManeuverNative.CROP_WIDTH + 2 * SIDE
        const val SHOWN_HEIGHT = ManeuverNative.CROP_Y + ManeuverNative.CROP_HEIGHT

        /** The frame pixels at the top that fade into black. */
        const val TOP_FADE = 12

        /** The share of the shown part's height that fades into black at the bottom, where the roads leave it. */
        const val BOTTOM_FADE = 0.08f

        /** How long the renderer's lane row takes to fade in or out (lane_panel.cpp, FadeSeconds). */
        const val LANE_FADE_MILLIS = 250L

        /** The shown part's width to its height, which the box should keep. */
        const val ASPECT = SHOWN_WIDTH.toFloat() / SHOWN_HEIGHT

        /**
         * The widest texture; a maximised window's maneuver is drawn at this size and scaled up.
         *
         * The renderer's road masks grow with the texture: two of them, each 3.5 times its size.
         */
        const val MAX_TEXTURE_WIDTH = 800
    }
}

/**
 * The placement for the shown part at [x], [y], [width] x [height], with a texture sized for [sharpHeight].
 *
 * A box that grows or shrinks during an animation keeps its texture, and NanoVG scales the picture.
 * A new texture size would make the renderer build its road masks again.
 */
fun maneuverPlacement(x: Float, y: Float, width: Float, height: Float, sharpHeight: Float = height): ManeuverPlacement {
    val scaleX = width / ManeuverPlacement.SHOWN_WIDTH
    val scaleY = height / ManeuverPlacement.SHOWN_HEIGHT
    val frameWidth = ManeuverNative.FRAME_WIDTH * scaleX
    val frameHeight = ManeuverNative.FRAME_HEIGHT * scaleY
    val sharp = sharpHeight / height
    val textureWidth = (frameWidth * sharp).roundToInt().coerceIn(MIN_WIDTH, ManeuverPlacement.MAX_TEXTURE_WIDTH)
    val textureHeight = if (textureWidth == ManeuverPlacement.MAX_TEXTURE_WIDTH) {
        (textureWidth * frameHeight / frameWidth).roundToInt()
    } else {
        (frameHeight * sharp).roundToInt()
    }
    return ManeuverPlacement(
        textureWidth = textureWidth,
        textureHeight = textureHeight.coerceAtLeast(MIN_HEIGHT),
        frameX = x - ManeuverPlacement.SHOWN_X * scaleX,
        frameY = y - ManeuverPlacement.SHOWN_Y * scaleY,
        frameWidth = frameWidth,
        frameHeight = frameHeight,
    )
}

/**
 * The share of the shown part's height that fades into black at the bottom.
 *
 * [sinceChangeMillis] counts from when the renderer's lane row began to show ([lanes]) or to go.
 * The row sits on the bottom edge, and the renderer ends the roads above it itself.
 * The fade would only dim the lane arrows, so it gives way as the row fades in and returns as it fades out.
 */
fun bottomFade(lanes: Boolean, sinceChangeMillis: Long): Float {
    val done = (sinceChangeMillis.toFloat() / ManeuverPlacement.LANE_FADE_MILLIS).coerceIn(0f, 1f)
    return ManeuverPlacement.BOTTOM_FADE * if (lanes) 1f - done else done
}

private const val MIN_WIDTH = 64
private const val MIN_HEIGHT = 36
