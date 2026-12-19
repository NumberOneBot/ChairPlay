package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.phone.TouchPoint
import java.nio.ByteBuffer

/** A game's touch (telemetry flag bit 13): [x] and [y] in 0..1 of CarPlay's picture from its top-left, [down] while on it. */
data class GameTouch(val x: Double, val y: Double, val down: Boolean) {
    companion object {
        private const val TOUCH_X = 144
        private const val TOUCH_Y = 148
        private const val TOUCH_DOWN = 152
        /** The record's size from which the touch is given. */
        private const val SIZE_WITH_TOUCH = 156

        /** On the picture (x and y finite, in 0..1) and in a record of [SIZE_WITH_TOUCH] bytes or more; else none. */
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
 * A game's finger on CarPlay's picture, held as its buttons are (owner, 2026-11-24): [send] takes each change, a press,
 * a move while down (a drag) and the release, as the window's clicks go, in fractions of the picture. Called on the
 * window loop only.
 */
class BridgeTouch {
    @Volatile var send: (TouchPoint) -> Unit = {}

    // The finger while down, where it last was.
    private var held: TouchPoint? = null

    /** The game's touch in its latest fresh record; null (none given, a game quiet or gone, the switch off) lifts it. */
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
        /** The game's contact: the window's clicks are contact 0. */
        const val ID = 1
    }
}
