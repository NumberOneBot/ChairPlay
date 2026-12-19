package io.github.numberonebot.chairplay.hud

import kotlin.math.pow

/**
 * How present one part of the HUD is, from 0 (gone) to 1 (fully there).
 *
 * It moves linearly toward its aim: [inMillis] to rise, [outMillis] to fade; [HudMotion] eases it into curves.
 * Time counts only from the frame that set a new aim.
 * The window draws nothing while nothing moves, so the gap before that frame must not count as rising.
 */
class Presence(private val inMillis: Long, private val outMillis: Long) {
    private var linear = 0f
    private var shown = false
    private var last = 0L

    /** Whether it is still on its way to its aim. */
    val moving: Boolean
        get() = linear != if (shown) 1f else 0f

    /** Aims at [shown] and steps to [nowNanos]; returns how far along it is, linear. */
    fun update(shown: Boolean, nowNanos: Long): Float {
        if (shown != this.shown) {
            this.shown = shown
            last = nowNanos
        }
        val millis = (nowNanos - last).coerceAtLeast(0) / 1_000_000f
        last = nowNanos
        linear = if (shown) {
            (linear + millis / inMillis).coerceAtMost(1f)
        } else {
            (linear - millis / outMillis).coerceAtLeast(0f)
        }
        return linear
    }
}

/**
 * The HUD's animation state for one frame.
 *
 * Each part's presence runs from 0 (gone) to 1 (fully there).
 * [mediaPlace] runs from the middle (0) to the song's column (1).
 * [routePlace] runs from the whole width (0) to the left half (1).
 * While anything still moves, the next frame is needed.
 */
data class HudMotionFrame(
    val waiting: Float,
    val media: Float,
    val route: Float,
    val call: Float,
    val mediaPlace: Float,
    val routePlace: Float,
    val moving: Boolean,
)

/**
 * The HUD's animations: each part rises from the dark and fades back into it.
 *
 * The parts are the waiting line, the song, the route and a call.
 * Before a session only the waiting line shows. A call covers the song and the route, which come back after it.
 *
 * Guidance and the song make room for each other in turns, so neither is drawn over the other:
 *  - coming guidance first moves the song from the middle into its smaller column ([mediaBox]), then rises;
 *  - going guidance first dissolves, then the song comes back;
 *  - a song joining the route first narrows the route to its half ([routeBox]).
 * Coming and going run on the route's one presence, so going is coming played backwards.
 */
class HudMotion {
    private val waiting = Presence(inMillis = 600, outMillis = 300)
    private val media = Presence(inMillis = MEDIA_MILLIS, outMillis = MEDIA_MILLIS)
    private val route = Presence(inMillis = ROUTE_MILLIS, outMillis = ROUTE_MILLIS)
    private val call = Presence(inMillis = 300, outMillis = 300)

    fun update(connected: Boolean, media: Boolean, route: Boolean, call: Boolean, nowNanos: Long): HudMotionFrame {
        val waiting = this.waiting.update(!connected, nowNanos)
        val m = this.media.update(connected && media && !call, nowNanos)
        val r = this.route.update(connected && route && !call, nowNanos)
        val c = this.call.update(connected && call, nowNanos)
        return HudMotionFrame(
            waiting = ease(waiting),
            // A part waits for the other to make room only as far as that other part is present.
            media = lerp(ease(m), afterMove(m), ease(r)),
            route = lerp(ease(r), afterMove(r), ease(m)),
            call = ease(c),
            mediaPlace = move(r),
            routePlace = move(m),
            moving = this.waiting.moving || this.media.moving || this.route.moving || this.call.moving,
        )
    }

    companion object {
        const val MEDIA_MILLIS = 800L
        const val ROUTE_MILLIS = 1_000L

        /** The share of a part's time spent waiting for the other to move aside; the rest is its rise. */
        private const val MOVE = 0.5f
        private const val RISE_FROM = 0.4f

        private fun move(t: Float) = ease((t / MOVE).coerceAtMost(1f))
        private fun afterMove(t: Float) = ease(((t - RISE_FROM) / (1 - RISE_FROM)).coerceIn(0f, 1f))
    }
}

/** Starts and stops softly: cubic in and out. */
internal fun ease(t: Float): Float = if (t < 0.5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

/** A horizontal span of the HUD and, for the song, its cover's size. */
data class HudBox(val left: Float, val right: Float, val cover: Float = 0f)

/**
 * The song's span and cover alone in the middle of a [width] x [height] HUD.
 *
 * Beside the route, this layout is scaled down into its column ([songPlacement]).
 */
fun mediaBox(width: Float, height: Float): HudBox {
    val pad = HUD_SIDE * width
    return HudBox(left = pad, right = width - pad, cover = MEDIA_COVER_ALONE * height)
}

/**
 * The route's span in a [width] x [height] HUD: the whole width alone, the left half beside the song.
 *
 * The route lays out in the whole width; beside the song that layout is scaled down into the half ([routePlacement]).
 */
fun routeBox(width: Float, height: Float, media: Float): HudBox {
    val pad = HUD_SIDE * width
    return HudBox(left = pad, right = lerp(width - pad, width / 2 - pad / 2, media))
}

internal fun lerp(from: Float, to: Float, t: Float) = from + (to - from) * t

/** The margin above and below the HUD, in its height. */
internal const val HUD_PAD = 0.06f

/** The margin at each side and between the route and the song, as a share of the HUD's width. */
internal const val HUD_SIDE = 0.06f
// 260 px on the 540 px AltScreen.
private const val MEDIA_COVER_ALONE = 0.48f

/** The song's scale beside the route: its cover 0.38 of the HUD's height. */
internal const val MEDIA_BESIDE = 0.38f / MEDIA_COVER_ALONE
