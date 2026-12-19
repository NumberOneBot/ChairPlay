package io.github.numberonebot.chairplay.bridge

import io.github.numberonebot.chairplay.config.CarDisplay
import io.github.numberonebot.chairplay.phone.Dock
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
    private val DOCKS = listOf(Dock.AUTO, Dock.DRIVER, Dock.BOTTOM)
    private const val SIZE_WITH_HEIGHT_MM = 256  // the record's size from which DISPLAY_HEIGHT_MM is given

    /**
     * The display if valid for display.width and display.height: even pixels above 0, mm above 0, a known dock.
     * A record shorter than [SIZE_WITH_OPTIONS] (an older writer) leaves the driving side and dock to the settings.
     * One shorter than [SIZE_WITH_HEIGHT_MM] derives the height in mm from the pixels.
     */
    fun read(b: ByteBuffer, size: Int): CarDisplay? {
        val heightMm = if (size >= SIZE_WITH_HEIGHT_MM) b.getShort(DISPLAY_HEIGHT_MM).toInt() and 0xFFFF else 0
        val shape = CarDisplay(b.getInt(DISPLAY_WIDTH), b.getInt(DISPLAY_HEIGHT), b.getInt(DISPLAY_WIDTH_MM), heightMmGiven = heightMm)
        if (shape.width <= 0 || shape.width % 2 != 0 || shape.height <= 0 || shape.height % 2 != 0 || shape.widthMm <= 0) return null
        if (size < SIZE_WITH_OPTIONS) return shape
        val options = b.getInt(DISPLAY_OPTIONS)
        val dock = DOCKS.getOrNull((options shr DOCK_SHIFT) and DOCK_MASK) ?: return null
        return shape.copy(
            rightHandDrive = options and OPTION_RIGHT_HAND_DRIVE != 0,
            dock = dock,
            roundedCorners = (options and OPTION_ROUNDED != 0).takeIf { it },
        )
    }

    fun write(d: CarDisplay, b: ByteBuffer) {
        b.putInt(DISPLAY_WIDTH, d.width)
        b.putInt(DISPLAY_HEIGHT, d.height)
        b.putInt(DISPLAY_WIDTH_MM, d.widthMm)
        b.putShort(DISPLAY_HEIGHT_MM, d.heightMmGiven.toShort())
        val side = if (d.rightHandDrive == true) OPTION_RIGHT_HAND_DRIVE else 0
        val rounded = if (d.roundedCorners == true) OPTION_ROUNDED else 0
        b.putInt(DISPLAY_OPTIONS, side or rounded or (DOCKS.indexOf(d.dock ?: Dock.AUTO) shl DOCK_SHIFT))
    }
}
