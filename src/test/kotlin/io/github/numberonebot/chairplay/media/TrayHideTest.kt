package io.github.numberonebot.chairplay.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Owner 2026-12-19: a window going to the tray hides once Windows has played its minimize, not at once.
class TrayHideTest {
    private var now = 1_000L
    private val hide = TrayHide { now }

    @Test
    fun `a window still minimized hides once the minimize has played, and only once`() {
        hide.arm()
        now += TrayHide.MS - 1
        assertFalse(hide.due(minimized = true))
        now += 1
        assertTrue(hide.due(minimized = true))
        assertFalse(hide.due(minimized = true))
    }

    @Test
    fun `a window brought back meanwhile stays, and a cancel stops the hide`() {
        hide.arm()
        now += TrayHide.MS
        assertFalse(hide.due(minimized = false))
        hide.arm()
        hide.cancel()
        now += TrayHide.MS
        assertFalse(hide.due(minimized = true))
    }
}
