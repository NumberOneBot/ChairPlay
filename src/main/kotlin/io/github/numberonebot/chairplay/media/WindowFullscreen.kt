package io.github.numberonebot.chairplay.media

import io.github.numberonebot.chairplay.config.ScreenArea
import io.github.numberonebot.chairplay.config.isVisibleOn
import io.github.numberonebot.chairplay.platform.WindowHooks
import org.lwjgl.glfw.GLFW.*
import java.util.concurrent.atomic.AtomicInteger

/**
 * A window's full screen, changed only on the window's event thread; requests may come from WebView.
 *
 * It holds the app's page as it holds CarPlay, so only F takes the window out of it (see [fit]).
 */
internal class WindowFullscreen(private val hooks: WindowHooks) {
    private val requests = AtomicInteger()
    fun toggle() { requests.incrementAndGet() }

    // The window was left in full screen and has not gone back there yet.
    private var reopening = false

    /**
     * Takes the window back to full screen, as it was left.
     *
     * A hidden or minimized window waits until it is shown: GLFW would show it as it takes full screen.
     */
    fun reopen() { reopening = true }

    /** Whether the window is to open in full screen next time: it is there now, or still waits to go back. */
    fun kept(window: Long): Boolean = reopening || glfwGetWindowMonitor(window) != 0L

    /** On each pass; [uiShown] while the app's page covers the window. */
    fun update(window: Long, tracker: PlacementTracker, uiShown: Boolean = false) {
        // GLFW leaves full screen itself when its monitor is unplugged.
        if (tracker.suspended && glfwGetWindowMonitor(window) == 0L) restore(window, tracker)
        val toggled = requests.getAndSet(0) % 2 != 0
        if (glfwGetWindowMonitor(window) != 0L) {
            if (toggled) restore(window, tracker) else fit(window, uiShown)
            return
        }
        val reopens = reopening && glfwGetWindowAttrib(window, GLFW_VISIBLE) == GLFW_TRUE &&
            glfwGetWindowAttrib(window, GLFW_ICONIFIED) == GLFW_FALSE
        if (!toggled && !reopens) return
        val monitors = glfwGetMonitors() ?: return
        val handles = (0 until monitors.limit()).map { monitors[it] }
        val areas = handles.map { monitor ->
            val x = IntArray(1)
            val y = IntArray(1)
            glfwGetMonitorPos(monitor, x, y)
            val mode = glfwGetVideoMode(monitor)
            ScreenArea(x[0], y[0], mode?.width() ?: 0, mode?.height() ?: 0)
        }
        val x = IntArray(1)
        val y = IntArray(1)
        val w = IntArray(1)
        val h = IntArray(1)
        glfwGetWindowPos(window, x, y)
        glfwGetWindowSize(window, w, h)
        val index = fullscreenMonitor(ScreenArea(x[0], y[0], w[0], h[0]), areas) ?: return
        val monitor = handles[index]
        val mode = glfwGetVideoMode(monitor) ?: return
        reopening = false
        tracker.suspended = true
        if (glfwGetWindowAttrib(window, GLFW_MAXIMIZED) == GLFW_TRUE) glfwRestoreWindow(window)
        glfwSetWindowAttrib(window, GLFW_AUTO_ICONIFY, GLFW_FALSE)
        glfwSetWindowMonitor(window, monitor, 0, 0, mode.width(), mode.height(), mode.refreshRate())
        fit(window, uiShown)
    }

    /**
     * Gives the window its monitor's size, and one pixel more in height under the page.
     *
     * The graphics driver shows a GL window in front that covers its monitor exactly past Windows, leaving out the
     * page, a child window. The extra pixel has Windows put the two together; CarPlay alone keeps the direct way.
     * Under the page other apps' windows can come above, as a link or a folder opened from it does.
     */
    private fun fit(window: Long, uiShown: Boolean) {
        if (glfwGetWindowAttrib(window, GLFW_ICONIFIED) == GLFW_TRUE) return
        val monitor = glfwGetWindowMonitor(window)
        val mode = glfwGetVideoMode(monitor) ?: return
        val height = mode.height() + if (uiShown) 1 else 0
        val a = IntArray(1)
        val b = IntArray(1)
        glfwGetWindowSize(window, a, b)
        if (b[0] == height) return
        glfwGetMonitorPos(monitor, a, b)
        val topmost = !uiShown || glfwGetWindowAttrib(window, GLFW_FLOATING) == GLFW_TRUE
        hooks.placeFullscreen(window, ScreenArea(a[0], b[0], mode.width(), height), topmost)
    }

    private fun restore(window: Long, tracker: PlacementTracker) {
        val saved = tracker.placement()
        val areas = workAreas()
        val fallback = areas.firstOrNull()
        val placement = if (saved.isVisibleOn(areas) || fallback == null) saved
            else saved.copy(x = fallback.x, y = fallback.y)
        glfwSetWindowMonitor(window, 0L, placement.x, placement.y, placement.width, placement.height, GLFW_DONT_CARE)
        if (placement.maximized) glfwMaximizeWindow(window)
        tracker.suspended = false
    }
}

/** Pick the display containing most of the window, including monitors left of the primary display. */
internal fun fullscreenMonitor(window: ScreenArea, monitors: List<ScreenArea>): Int? =
    monitors.indices.maxByOrNull { i ->
        val screen = monitors[i]
        val width = (minOf(window.x + window.width, screen.x + screen.width) - maxOf(window.x, screen.x)).coerceAtLeast(0)
        val height = (minOf(window.y + window.height, screen.y + screen.height) - maxOf(window.y, screen.y)).coerceAtLeast(0)
        width.toLong() * height
    }
