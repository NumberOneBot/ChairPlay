package io.github.numberonebot.chairplay

// DIAG resize: remove after. The whole file: the main window's sizes while it is resized, for the white strips that
// show as it shrinks to its smallest size. Lines start with "DIAG resize"; the log's own time is in ms.

import com.sun.jna.Pointer
import org.lwjgl.glfw.GLFW.glfwGetFramebufferSize
import org.lwjgl.glfw.GLFW.glfwGetWindowSize
import org.lwjgl.glfw.GLFW.glfwSetFramebufferSizeCallback
import org.lwjgl.glfw.GLFW.glfwSetWindowSizeCallback
import io.github.numberonebot.chairplay.platform.Platforms

internal object ResizeDiag {
    @Volatile
    private var window = 0L

    @Volatile
    private var hwnd = 0L
    private var fromRefresh = false
    private var lastDrawn = ""

    private fun log(message: String) = appLog.info("DIAG resize $message")

    private fun sizes(handle: Long): String {
        val a = IntArray(1)
        val b = IntArray(1)
        glfwGetWindowSize(handle, a, b)
        val window = "${a[0]}x${b[0]}"
        glfwGetFramebufferSize(handle, a, b)
        return "window $window framebuffer ${a[0]}x${b[0]}"
    }

    /** The refresh callback, before its pass; [main] picks the main window, [stepping] a pass already running. */
    fun refresh(handle: Long, main: Boolean, stepping: Boolean) {
        if (!main) return
        if (window == 0L) install(handle)
        fromRefresh = !stepping
        log("refresh ${sizes(handle)}${if (stepping) " SKIPPED: a pass is running" else ""}")
    }

    private fun install(handle: Long) {
        window = handle
        hwnd = runCatching { Platforms.current.windowHooks.nativeHandle(handle) }.getOrDefault(0L)
        val size = glfwSetWindowSizeCallback(handle, null)
        glfwSetWindowSizeCallback(handle) { h, w, ht ->
            log("size callback window ${w}x$ht")
            size?.invoke(h, w, ht)
        }
        val framebuffer = glfwSetFramebufferSizeCallback(handle, null)
        glfwSetFramebufferSizeCallback(handle) { h, w, ht ->
            log("framebuffer callback ${w}x$ht")
            framebuffer?.invoke(h, w, ht)
        }
        log("watching the main window: ${sizes(handle)}")
    }

    /** The size a pass clears and draws GL at; logged when it changes or the pass came from a refresh. */
    fun drawn(handle: Long, width: Int, height: Int) {
        if (handle != window || window == 0L) return
        val size = "${width}x$height"
        if (fromRefresh || size != lastDrawn) log("gl draws $size (${if (fromRefresh) "refresh" else "loop"}) ${sizes(handle)}")
        lastDrawn = size
        fromRefresh = false
    }

    /** The bounds the web view takes in EmbeddedUi.layout. */
    fun bounds(parent: Long, width: Int, height: Int) {
        if (parent == hwnd && hwnd != 0L) log("web view bounds ${width}x$height")
    }

    /** A message after the window's procedure (GLFW's) handled it: WM_SIZING, WM_GETMINMAXINFO, WM_WINDOWPOSCHANGED. */
    fun message(handle: Long, message: Int, lParam: Long) {
        if (handle != hwnd || hwnd == 0L || lParam == 0L) return
        val p = Pointer(lParam)
        when (message) {
            WM_SIZING -> log("WM_SIZING rect ${p.getInt(8) - p.getInt(0)}x${p.getInt(12) - p.getInt(4)} at ${p.getInt(0)},${p.getInt(4)}")
            WM_GETMINMAXINFO -> log("WM_GETMINMAXINFO min track ${p.getInt(24)}x${p.getInt(28)}")
            WM_WINDOWPOSCHANGED -> log("WM_WINDOWPOSCHANGED ${p.getInt(24)}x${p.getInt(28)} at ${p.getInt(16)},${p.getInt(20)} flags 0x${Integer.toHexString(p.getInt(32))}")
        }
    }

    private const val WM_GETMINMAXINFO = 0x0024
    private const val WM_WINDOWPOSCHANGED = 0x0047
    private const val WM_SIZING = 0x0214
}
