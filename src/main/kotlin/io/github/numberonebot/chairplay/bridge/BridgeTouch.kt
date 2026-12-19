package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.phone.TouchPoint
import java.nio.ByteBuffer

/** A game's touch (telemetry flag bit 13): [x], [y] in 0..1 of CarPlay's picture from top-left; [down] while touching. */
data class GameTouch(val x: Double, val y: Double, val down: Boolean) {
    companion object {
        private const val TOUCH_X = 144
        private const val TOUCH_Y = 148
        private const val TOUCH_DOWN = 152
        /** The record's size from which the touch is given. */
        private const val SIZE_WITH_TOUCH = 156

        /** The touch when on the picture and the record has [SIZE_WITH_TOUCH] bytes or more; else null. */
        internal fun read(b: ByteBuffer, size: Int): GameTouch? {
            if (size < SIZE_WITH_TOUCH) return null
            val touch = GameTouch(b.getFloat(TOUCH_X).toDouble(), b.getFloat(TOUCH_Y).toDouble(), b.getInt(TOUCH_DOWN) != 0)
            return touch.takeIf { it.x in 0.0..1.0 && it.y in 0.0..1.0 }  // NaN is in no range
        }

        internal fun write(t: GameTouch, b: ByteBuffer) {
            b.putFloat(TOUCH_X, t.x.toFloat())
            b.putFloat(TOUCH_Y, t.y.toFloat())
            b.putInt(TOUCH_DOWN, if (t.down) 1 else 0)
        }
    }
}

/**
 * Sends a game's finger on CarPlay's picture as touches, held like its buttons.
 *
 * [send] gets each change in fractions of the picture, as the window's clicks do: press, drag while down, release.
 * Called on the window loop only.
 */
class BridgeTouch {
    @Volatile var send: (TouchPoint) -> Unit = {}

    // Where the finger last was while down.
    private var held: TouchPoint? = null

    /** The touch of the latest fresh record; null (none given, game quiet or gone, switch off) lifts the finger. */
    fun update(touch: GameTouch?) {
        val held = held
        if (touch == null || !touch.down) {
            if (held == null) return
            this.held = null
            send(held.copy(down = false))
            return
        }
        val point = TouchPoint(ID, touch.x, touch.y, true)
        if (point == held) return
        this.held = point
        send(point)
    }

    companion object {
        /** The game's contact ID; the window's clicks use 0. */
        const val ID = 1
    }
}
