package io.github.numberonebot.chairplay.input

private const val BUTTON_PAGE = 0x09

/** One block of buttons in a HID descriptor: their usage page and the usages it covers, in the descriptor's order. */
data class HidButtons(val page: Int, val first: Int, val last: Int)

/**
 * How many of a device's buttons are real: the first block of Button-page usages from 1, which GLFW's buttons 0.. follow.
 * A Logitech PRO Racing Wheel declares its 28 buttons, then vendor bits, then 64 more buttons of its own that flicker
 * or stay held without a touch (owner, 2026-11-30); a block after the first is never a button the user has. Null, every
 * button counting, when the descriptor has no such block.
 */
fun realButtons(blocks: List<HidButtons>): Int? = blocks.firstOrNull { it.page == BUTTON_PAGE }?.takeIf { it.first == 1 }?.last

/**
 * The USB (or Bluetooth) vendor and product a GLFW GUID names: bus type, vendor and product little-endian in bytes 0, 4
 * and 8, the rest of those words zero. Null for a GUID of another form, such as an XInput device's.
 */
fun usbIds(guid: String): Pair<Int, Int>? {
    if (guid.length != 32 || !guid.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    fun word(byte: Int) = guid.substring(byte * 2, byte * 2 + 4).let { it.substring(2, 4) + it.substring(0, 2) }.toInt(16)
    if (word(0) !in setOf(0x03, 0x05) || word(2) != 0 || word(6) != 0 || word(10) != 0) return null
    return word(4) to word(8)
}
