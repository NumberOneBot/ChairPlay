package io.github.numberonebot.chairplay.input

private const val BUTTON_PAGE = 0x09

/** One block of buttons in a HID descriptor: their usage page and the usages it covers, in the descriptor's order. */
data class HidButtons(val page: Int, val first: Int, val last: Int)

/**
 * How many of a device's buttons are real: the first block of Button-page usages from 1.
 *
 * GLFW's buttons 0.. follow that block. A later block is never a button the user has.
 * A Logitech PRO Racing Wheel declares 28 buttons, then vendor bits, then 64 more that flicker or stay held untouched.
 * Null, so every button counts, when the descriptor has no such block.
 */
fun realButtons(blocks: List<HidButtons>): Int? = blocks.firstOrNull { it.page == BUTTON_PAGE }?.takeIf { it.first == 1 }?.last

/**
 * The USB or Bluetooth vendor and product a GLFW GUID names; null for another form, such as an XInput device's.
 *
 * Bus type, vendor and product are little-endian words at bytes 0, 4 and 8, each followed by a zero word.
 */
fun usbIds(guid: String): Pair<Int, Int>? {
    if (guid.length != 32 || !guid.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
    fun word(byte: Int) = guid.substring(byte * 2, byte * 2 + 4).let { it.substring(2, 4) + it.substring(0, 2) }.toInt(16)
    if (word(0) !in setOf(0x03, 0x05) || word(2) != 0 || word(6) != 0 || word(10) != 0) return null
    return word(4) to word(8)
}
