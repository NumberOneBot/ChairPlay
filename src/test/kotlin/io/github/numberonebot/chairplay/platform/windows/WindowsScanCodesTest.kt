package io.github.numberonebot.chairplay.platform.windows

import org.junit.Assert.*
import org.junit.Test
import org.lwjgl.glfw.GLFW.*

class WindowsScanCodesTest {
    @Test fun `physical letters ignore the active keyboard layout`() {
        assertEquals(GLFW_KEY_S, WindowsScanCodes.key(0x1f, 0, 0x53))
        assertEquals(GLFW_KEY_S, WindowsScanCodes.key(0x1f, 0, 0))
    }
    @Test fun `extended flag distinguishes keypad from navigation and enter`() {
        assertEquals(GLFW_KEY_KP_8, WindowsScanCodes.key(0x48, 0, 0x26))
        assertEquals(GLFW_KEY_UP, WindowsScanCodes.key(0x48, 2, 0x26))
        assertEquals(GLFW_KEY_ENTER, WindowsScanCodes.key(0x1c, 0, 13))
        assertEquals(GLFW_KEY_KP_ENTER, WindowsScanCodes.key(0x1c, 2, 13))
    }
    @Test fun `with Num Lock off the number pad's digits and point are the other app's arrows, its other keys stay`() {
        for (key in listOf(GLFW_KEY_KP_0, GLFW_KEY_KP_5, GLFW_KEY_KP_9, GLFW_KEY_KP_DECIMAL)) {
            assertTrue(WindowsScanCodes.navigates(key, numLock = false))
            assertFalse(WindowsScanCodes.navigates(key, numLock = true))
        }
        for (key in listOf(GLFW_KEY_KP_ENTER, GLFW_KEY_KP_ADD, GLFW_KEY_KP_DIVIDE, GLFW_KEY_UP, GLFW_KEY_0)) {
            assertFalse(WindowsScanCodes.navigates(key, numLock = false))
        }
    }
    @Test fun `fake prefixes are ignored and pause and print screen remain distinct`() {
        assertNull(WindowsScanCodes.key(0x2a, 2, 255))
        assertEquals(GLFW_KEY_PAUSE, WindowsScanCodes.key(0x45, 4, 0x13))
        assertEquals(GLFW_KEY_PRINT_SCREEN, WindowsScanCodes.key(0x37, 2, 0x2c))
    }
}
