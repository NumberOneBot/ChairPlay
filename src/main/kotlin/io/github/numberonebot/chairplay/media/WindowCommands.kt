package io.github.numberonebot.chairplay.media

import io.github.numberonebot.chairplay.platform.MenuItem
import io.github.numberonebot.chairplay.platform.TitleBarLook
import io.github.numberonebot.chairplay.platform.WindowHooks
import org.lwjgl.glfw.GLFW.*
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Whether the title bar turns dark while the window shows CarPlay's picture, a light theme's look kept for the settings
 * page; false keeps the theme's look over CarPlay too.
 */
internal const val TITLE_BAR_DARK_OVER_CARPLAY = true

/** Safe-from-any-thread window commands, run on the GL thread at the window loop's next pass. */
class WindowCommands internal constructor(
    private val wake: () -> Unit,
    private val hooks: WindowHooks,
    private val darkOverCarPlay: Boolean = TITLE_BAR_DARK_OVER_CARPLAY,
) {
    private val fullscreen = WindowFullscreen(hooks)
    private val topmost = AtomicReference<Boolean?>()
    private val flashing = AtomicReference<Boolean?>()
    private val tray = AtomicBoolean()
    private val trayHide = TrayHide()

    /** The title bar's look over the settings page; over CarPlay it is dark while [darkOverCarPlay]. */
    @Volatile
    private var pageLook = TitleBarLook.DARK

    // The look last given to the title bar, on the GL thread; none before the first pass.
    private var titleBarShown: TitleBarLook? = null

    /** Runs on the GL thread as the window is minimized (true) or comes back from minimized (false). */
    @Volatile
    var onMinimized: (Boolean) -> Unit = {}

    /** Whether the window is minimized: on the taskbar, or waiting in the system tray (hidden there minimized). */
    @Volatile
    var minimized = false
        private set

    /** The window's minimize callback, on the GL thread: a window back from minimized hides no more for the tray. */
    internal fun minimizedChanged(minimized: Boolean) {
        this.minimized = minimized
        if (!minimized) trayHide.cancel()
        onMinimized(minimized)
    }

    fun setAlwaysOnTop(enabled: Boolean) { topmost.set(enabled); wake() }
    internal fun toggleFullscreen() { fullscreen.toggle(); wake() }
    internal fun reopenFullscreen() = fullscreen.reopen()
    internal fun keepsFullscreen(window: Long): Boolean = fullscreen.kept(window)

    /**
     * Flashes the window's taskbar button until the window comes to the front ([on]), as Windows asks for attention,
     * or stops it.
     */
    fun flash(on: Boolean) { flashing.set(on); wake() }

    /** Hides the window, minimized and off the taskbar, for the system tray; VideoWindow.setShown brings it back. */
    fun toTray() { tray.set(true); wake() }

    /** The title bar's [look] while the settings page shows ([showTitleBar]). */
    fun titleBar(look: TitleBarLook) { pageLook = look; wake() }

    /** Items for the window's own menu (its title bar icon's), set before it opens; none adds nothing. */
    internal var menu: List<MenuItem> = emptyList()

    /** The system's handle of the window (its HWND), 0 until it opens: what the media panel ties to. */
    @Volatile var nativeWindow = 0L
        private set

    /**
     * Apply a saved preference before the newly created window is shown. One opening under the page ([pageShown]) has
     * its title bar at once, as the web view takes a while to come.
     */
    internal fun open(window: Long, pageShown: Boolean = false) {
        glfwSetWindowIconifyCallback(window) { _, minimized -> minimizedChanged(minimized) }
        applyTopmost(window)
        showTitleBar(window, pageShown)
        if (menu.isNotEmpty()) runCatching { hooks.menu(window, menu) }
        nativeWindow = runCatching { hooks.nativeHandle(window) }.getOrDefault(0L)
    }

    /**
     * [uiShown]: the settings page is to cover the window, which full screen makes room for (WindowFullscreen).
     * [pageShown]: the page is on screen, so the title bar turns with it.
     */
    internal fun runPending(window: Long, tracker: PlacementTracker, uiShown: Boolean = false, pageShown: Boolean = false): Int {
        showTitleBar(window, pageShown)
        fullscreen.update(window, tracker, uiShown)
        applyTopmost(window)
        flashing.getAndSet(null)?.let { on -> runCatching { hooks.flash(window, on) } }
        if (tray.getAndSet(false)) toTray(window)
        if (trayHide.due(glfwGetWindowAttrib(window, GLFW_ICONIFIED) == GLFW_TRUE)) glfwHideWindow(window)
        return ground(window, pageShown)
    }

    /**
     * The window's ground (0xRRGGBB): under the page the title bar's, so a light page starts light before it draws;
     * CarPlay's picture keeps black around it.
     */
    internal fun ground(window: Long, pageShown: Boolean): Int =
        if (pageShown) runCatching { hooks.titleBarGround(window) }.getOrNull() ?: 0x000000 else 0x000000

    /**
     * On the GL thread, each pass: the page's look while it shows ([pageShown]), and over CarPlay too unless
     * [darkOverCarPlay]; given on a change.
     */
    internal fun showTitleBar(window: Long, pageShown: Boolean) {
        val look = if (pageShown || !darkOverCarPlay) pageLook else TitleBarLook.DARK
        if (look == titleBarShown) return
        titleBarShown = look
        runCatching { hooks.titleBarLook(window, look) }
    }

    private fun applyTopmost(window: Long) {
        topmost.getAndSet(null)?.let { enabled ->
            glfwSetWindowAttrib(window, GLFW_FLOATING, if (enabled) GLFW_TRUE else GLFW_FALSE)
        }
    }

    // Minimized first, then hidden as the minimize has played: a pass comes then (TrayHide)
    private fun toTray(window: Long) {
        if (glfwGetWindowAttrib(window, GLFW_ICONIFIED) == GLFW_FALSE) glfwIconifyWindow(window)
        trayHide.arm()
        TIMER.schedule(wake, TrayHide.MS, TimeUnit.MILLISECONDS)
    }

    private companion object {
        /** Wakes a window's loop as its tray hide comes due; one daemon thread for all the windows. */
        val TIMER = Executors.newSingleThreadScheduledExecutor { Thread(it, "tray hide").apply { isDaemon = true } }
    }
}
