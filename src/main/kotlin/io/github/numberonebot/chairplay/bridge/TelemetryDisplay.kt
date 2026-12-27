package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.config.DISPLAY_FPS
import io.github.numberonebot.chairplay.phone.Dock
import io.github.numberonebot.chairplay.phone.Insets
import io.github.numberonebot.chairplay.phone.SafeArea
import io.github.numberonebot.chairplay.phone.TouchMode
import java.nio.ByteBuffer

/** The car's display in the telemetry record (flag bit 10), for CarPlay's picture. */
internal object TelemetryDisplay {
    private const val DISPLAY_WIDTH = 128
    private const val DISPLAY_HEIGHT = 132
    private const val DISPLAY_WIDTH_MM = 136
    private const val DISPLAY_OPTIONS = 140
    private const val DISPLAY_HEIGHT_MM = 254
    /** The record's size from which [DISPLAY_OPTIONS] is given. */
    private const val SIZE_WITH_OPTIONS = 144
    private const val OPTION_RIGHT_HAND_DRIVE = 1
    /** Bits 1-2 of the options: the dock, by its place here; 3 is none. */
    private const val DOCK_SHIFT = 1
    private const val DOCK_MASK = 3
    /** Bit 3 of the options: the car's CarPlay has rounded corners; without it the record says nothing of them. */
    private const val OPTION_ROUNDED = 8
    /** Bit 4 of the options: black outside the safe area; without it CarPlay's wallpaper and map. */
    private const val OPTION_SAFE_BLACK = 16
    /** Bits 5-6 of the options: the touchscreen, by its place here; 0 says nothing of it. */
    private const val TOUCH_SHIFT = 5
    private const val TOUCH_MASK = 3
    private val TOUCHES = listOf(null, TouchMode.SWIPE, TouchMode.TAP, TouchMode.NONE)
    private val DOCKS = listOf(Dock.AUTO, Dock.DRIVER, Dock.BOTTOM)
    private const val SIZE_WITH_HEIGHT_MM = 256  // the record's size from which DISPLAY_HEIGHT_MM is given
    /** CarPlay's safe area, px at the left, top, right and bottom edges, each a u16. */
    private const val DISPLAY_SAFE = 256
    /** How many safe areas the display's layouts have, a u16, then each as [DISPLAY_SAFE]. */
    private const val DISPLAY_SAFES_COUNT = 288
    private const val DISPLAY_SAFES = 290
    private const val DISPLAY_SAFES_MAX = 4
    private const val INSETS_BYTES = 8
    /** The dock in each of those, a byte as the options' bits 1-2. */
    private const val DISPLAY_DOCKS = 356
    private const val SIZE_WITH_SAFES = DISPLAY_DOCKS + DISPLAY_SAFES_MAX  // the record's size from which the safe areas are given

    /** The frames a second it takes, a u16; 0, or a rate ChairPlay cannot ask for: none. */
    private const val DISPLAY_FPS_AT = 360
    private const val SIZE_WITH_FPS = 362

    /**
     * The display if valid for display.width and display.height: even pixels above 0, mm above 0, a known dock.
     * A record shorter than [SIZE_WITH_OPTIONS] (an older writer) leaves the driving side and dock to the settings.
     * One shorter than [SIZE_WITH_HEIGHT_MM] derives the height in mm from the pixels.
     */
    fun read(b: ByteBuffer, size: Int): CarDisplay? {
        val heightMm = if (size >= SIZE_WITH_HEIGHT_MM) b.getShort(DISPLAY_HEIGHT_MM).toInt() and 0xFFFF else 0
        val hasSafes = size >= SIZE_WITH_SAFES
        val safes = List(if (hasSafes) b.u16(DISPLAY_SAFES_COUNT).coerceAtMost(DISPLAY_SAFES_MAX) else 0) {
            SafeArea(b.insets(DISPLAY_SAFES + it * INSETS_BYTES), dockOf(b.get(DISPLAY_DOCKS + it).toInt()) ?: Dock.AUTO)
        }
        val shape = CarDisplay(b.getInt(DISPLAY_WIDTH), b.getInt(DISPLAY_HEIGHT), b.getInt(DISPLAY_WIDTH_MM), heightMmGiven = heightMm,
            safe = if (hasSafes) b.insets(DISPLAY_SAFE) else Insets(), safes = safes,
            fps = if (size >= SIZE_WITH_FPS) b.u16(DISPLAY_FPS_AT).takeIf { it in DISPLAY_FPS } else null)
        if (shape.width <= 0 || shape.width % 2 != 0 || shape.height <= 0 || shape.height % 2 != 0 || shape.widthMm <= 0) return null
        if ((safes.map { it.insets } + shape.safe).any { it.left + it.right >= shape.width || it.top + it.bottom >= shape.height }) return null
        if (size < SIZE_WITH_OPTIONS) return shape
        val options = b.getInt(DISPLAY_OPTIONS)
        val dock = dockOf(options) ?: return null
        return shape.copy(
            rightHandDrive = options and OPTION_RIGHT_HAND_DRIVE != 0,
            dock = dock,
            roundedCorners = (options and OPTION_ROUNDED != 0).takeIf { it },
            drawOutsideSafe = options and OPTION_SAFE_BLACK == 0,
            touch = TOUCHES[(options shr TOUCH_SHIFT) and TOUCH_MASK],
        )
    }

    fun write(d: CarDisplay, b: ByteBuffer) {
        b.putInt(DISPLAY_WIDTH, d.width)
        b.putInt(DISPLAY_HEIGHT, d.height)
        b.putInt(DISPLAY_WIDTH_MM, d.widthMm)
        b.putShort(DISPLAY_HEIGHT_MM, d.heightMmGiven.toShort())
        b.putShort(DISPLAY_FPS_AT, (d.fps ?: 0).toShort())
        b.putInsets(DISPLAY_SAFE, d.safe)
        val safes = d.safes.take(DISPLAY_SAFES_MAX)
        b.putShort(DISPLAY_SAFES_COUNT, safes.size.toShort())
        safes.forEachIndexed { i, area ->
            b.putInsets(DISPLAY_SAFES + i * INSETS_BYTES, area.insets)
            b.put(DISPLAY_DOCKS + i, dockBits(area.dock).toByte())
        }
        val side = if (d.rightHandDrive == true) OPTION_RIGHT_HAND_DRIVE else 0
        val rounded = if (d.roundedCorners == true) OPTION_ROUNDED else 0
        val black = if (d.drawOutsideSafe) 0 else OPTION_SAFE_BLACK
        b.putInt(DISPLAY_OPTIONS, side or rounded or black or dockBits(d.dock ?: Dock.AUTO) or (TOUCHES.indexOf(d.touch) shl TOUCH_SHIFT))
    }

    private fun dockOf(bits: Int): Dock? = DOCKS.getOrNull((bits shr DOCK_SHIFT) and DOCK_MASK)

    private fun dockBits(dock: Dock): Int = DOCKS.indexOf(dock) shl DOCK_SHIFT

    private fun ByteBuffer.u16(at: Int) = getShort(at).toInt() and 0xFFFF

    private fun ByteBuffer.insets(at: Int) = Insets(left = u16(at), top = u16(at + 2), right = u16(at + 4), bottom = u16(at + 6))

    private fun ByteBuffer.putInsets(at: Int, insets: Insets) {
        putShort(at, insets.left.toShort())
        putShort(at + 2, insets.top.toShort())
        putShort(at + 4, insets.right.toShort())
        putShort(at + 6, insets.bottom.toShort())
    }
}
