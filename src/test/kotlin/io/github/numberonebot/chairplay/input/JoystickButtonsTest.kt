package io.github.numberonebot.chairplay.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which of a device's buttons are real, by its HID descriptor, and the device a GLFW GUID names. */
class JoystickButtonsTest {
    private val button = 0x09
    private val vendor = 0xFF00

    // The owner's Logitech PRO Racing Wheel: its 28 buttons, 16 vendor bits, then 64 more that flicker or stay held.
    @Test
    fun `only the first block of buttons counts when more follow it`() {
        assertEquals(28, realButtons(listOf(HidButtons(button, 1, 28), HidButtons(vendor, 0, 15), HidButtons(button, 29, 92))))
    }

    @Test
    fun `a device with one block of buttons keeps them all`() {
        assertEquals(40, realButtons(listOf(HidButtons(button, 1, 40))))
    }

    @Test
    fun `a descriptor without buttons from 1 leaves the device as GLFW sees it`() {
        assertNull(realButtons(emptyList()))
        assertNull(realButtons(listOf(HidButtons(vendor, 1, 8))))
    }

    @Test
    fun `a GLFW GUID gives the USB vendor and product`() {
        assertEquals(0x046D to 0xC272, usbIds("030000006d04000072c2000000000000"))
    }

    @Test
    fun `a GUID without them gives none`() {
        assertNull(usbIds("78696e70757401000000000000000000"))
        assertNull(usbIds("short"))
    }
}
