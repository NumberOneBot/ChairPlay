package io.github.numberonebot.chairplay.media

import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.config.fittedTo
import io.github.numberonebot.chairplay.input.Size
import org.lwjgl.glfw.GLFW.*

// A VideoWindow's shape and visibility on the GL thread (WindowLoop): its smallest size, its picture's shape, and shown or not.

internal fun VideoWindow.limitSize(window: Long) {
    val min = minSize ?: return
    val scale = FloatArray(1)
    glfwGetWindowContentScale(window, scale, null)
    val size = windowSizeLimit(min, aspect, stream, scale[0], minScales)
    glfwSetWindowSizeLimits(window, size.width, size.height, GLFW_DONT_CARE, GLFW_DONT_CARE)
    minimumSize = Size(size.width, size.height)
}

/** [VideoWindow.setStream] on the GL thread: the new picture's shape and smallest size, and the window's size for it. */
internal fun VideoWindow.applyStream(window: Long, size: WindowSize) {
    val old = stream
    stream = size
    if (size == old) return
    val w = IntArray(1)
    val h = IntArray(1)
    glfwGetWindowSize(window, w, h)
    val wasActual = old != null && w[0] == old.width && h[0] == old.height
    if (aspect != null) {
        aspect = size
        glfwSetWindowAspectRatio(window, size.width, size.height)
    }
    limitSize(window)
    // A maximized window keeps filling the screen.
    if (glfwGetWindowMonitor(window) != 0L || glfwGetWindowAttrib(window, GLFW_MAXIMIZED) == GLFW_TRUE) return
    when {
        wasActual -> glfwSetWindowSize(window, size.width, size.height)
        aspect != null -> WindowSize(w[0], h[0]).fittedTo(size).let { glfwSetWindowSize(window, it.width, it.height) }
    }
}

internal fun VideoWindow.applyShown(window: Long, shown: Boolean) {
    if (shown) {
        // A minimized window comes back too, not only a hidden one.
        if (glfwGetWindowAttrib(window, GLFW_ICONIFIED) == GLFW_TRUE) glfwRestoreWindow(window)
        glfwShowWindow(window)
        glfwFocusWindow(window)
    } else {
        glfwHideWindow(window)
    }
    if (shown != visible) {
        visible = shown
        onVisibility(shown)
    }
}
