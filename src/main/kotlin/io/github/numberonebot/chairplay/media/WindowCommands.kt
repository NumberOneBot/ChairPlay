package io.github.numberonebot.chairplay.media

import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.platform.TitleBarLook
import io.github.numberonebot.chairplay.platform.WindowHooks
import org.lwjgl.glfw.GLFW.*
import java.util.concurrent.atomic.AtomicReference

/** Safe-from-any-thread window commands, run on the GL thread at the window loop's next pass. */
class WindowCommands internal constructor(private val wake: () -> Unit, private val hooks: WindowHooks) {
    private val fullscreen = WindowFullscreen()
    private val topmost = AtomicReference<Boolean?>()
    private val flashing = AtomicReference<Boolean?>()
    private val tray = AtomicReference<Boolean?>()
    private val titleBar = AtomicReference<TitleBarLook?>()

    /** Runs on the GL thread as the window is minimized (true) or comes back from minimized (false). */
    @Volatile
    var onMinimized: (Boolean) -> Unit = {}

    fun setAlwaysOnTop(enabled: Boolean) { topmost.set(enabled); wake() }
    internal fun toggleFullscreen() { fullscreen.toggle(); wake() }

    /**
     * Flashes the window's taskbar button until the window comes to the front ([on]), as Windows asks for attention,
     * or stops it.
     */
    fun flash(on: Boolean) { flashing.set(on); wake() }

    /** Hides the window, minimized and off the taskbar, for the system tray ([on]), or brings it back. */
    fun tray(on: Boolean) { tray.set(on); wake() }

    /** Gives the title bar [look], from the window's opening if asked before it. */
    fun titleBar(look: TitleBarLook) { titleBar.set(look); wake() }

    /** Items for the window's own menu (its title bar icon's), set before it opens; none adds nothing. */
    internal var menu: List<MenuItem> = emptyList()

    /** Apply a saved preference before the newly created window is shown. */
    internal fun open(window: Long) {
        glfwSetWindowIconifyCallback(window) { _, minimized -> onMinimized(minimized) }
        applyTopmost(window)
        applyTitleBar(window)
        if (menu.isNotEmpty()) runCatching { hooks.menu(window, menu) }
    }

    /** [uiShown]: the settings page is to cover the window, which then leaves full screen (WindowFullscreen). */
    internal fun apply(window: Long, tracker: PlacementTracker, uiShown: Boolean = false) {
        fullscreen.apply(window, tracker, uiShown)
        applyTopmost(window)
        flashing.getAndSet(null)?.let { on -> runCatching { hooks.flash(window, on) } }
        tray.getAndSet(null)?.let { on -> applyTray(window, on) }
        applyTitleBar(window)
    }

    private fun applyTitleBar(window: Long) {
        titleBar.getAndSet(null)?.let { look -> runCatching { hooks.titleBarLook(window, look) } }
    }

    private fun applyTopmost(window: Long) {
        topmost.getAndSet(null)?.let { enabled ->
            glfwSetWindowAttrib(window, GLFW_FLOATING, if (enabled) GLFW_TRUE else GLFW_FALSE)
        }
    }

    private fun applyTray(window: Long, on: Boolean) {
        if (on) {
            if (glfwGetWindowAttrib(window, GLFW_ICONIFIED) == GLFW_FALSE) glfwIconifyWindow(window)
            glfwHideWindow(window)
        } else {
            glfwShowWindow(window)
            glfwRestoreWindow(window)
            glfwFocusWindow(window)
        }
    }
}
