package io.github.numberonebot.chairplay.platform.windows

import com.sun.jna.Platform
import io.github.numberonebot.chairplay.input.GlobalKeyboardCallbacks
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_4
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_5
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class WindowsRawKeyboardTest {
    @Test fun `real Windows registration starts stops and can start again without a hook`() {
        assumeTrue(Platform.isWindows())
        assertNull(WindowsRawApi.keyboardTarget())
        assertNull(WindowsRawApi.mouseTarget())
        repeat(2) {
            val started = CountDownLatch(1)
            val failure = AtomicReference<String?>()
            val source = WindowsRawKeyboard(GlobalKeyboardCallbacks({ _, _, _, _ -> }, {}, { started.countDown() }, {
                failure.set(it); started.countDown()
            }))
            try {
                source.start()
                assertTrue(started.await(5, TimeUnit.SECONDS))
                assertNull(failure.get(), failure.get())
                assertNotNull(WindowsRawApi.keyboardTarget())
                // The mouse's side buttons too, for bindings such as the ETS2 profile's (owner, 2026-12-12).
                assertNotNull(WindowsRawApi.mouseTarget())
            } finally { source.close() }
            assertNull(WindowsRawApi.keyboardTarget())
            assertNull(WindowsRawApi.mouseTarget())
        }
    }

    // Raw input's usButtonFlags: RI_MOUSE_BUTTON_4_DOWN 0x40, _UP 0x80, RI_MOUSE_BUTTON_5_DOWN 0x100, _UP 0x200.
    @Test fun `the mouse's side buttons come from its raw button flags, the others not`() {
        assertEquals(listOf(GLFW_MOUSE_BUTTON_4 to true), WindowsRawKeyboard.sideButtons(0x40))
        assertEquals(listOf(GLFW_MOUSE_BUTTON_4 to false), WindowsRawKeyboard.sideButtons(0x80))
        assertEquals(listOf(GLFW_MOUSE_BUTTON_5 to true), WindowsRawKeyboard.sideButtons(0x100))
        assertEquals(listOf(GLFW_MOUSE_BUTTON_5 to false), WindowsRawKeyboard.sideButtons(0x200))
        assertEquals(listOf(GLFW_MOUSE_BUTTON_4 to true), WindowsRawKeyboard.sideButtons(0x40 or 0x01)) // with the left's
        assertEquals(emptyList<Pair<Int, Boolean>>(), WindowsRawKeyboard.sideButtons(0)) // a move
        assertEquals(emptyList<Pair<Int, Boolean>>(), WindowsRawKeyboard.sideButtons(0x0400)) // the wheel
    }
}
