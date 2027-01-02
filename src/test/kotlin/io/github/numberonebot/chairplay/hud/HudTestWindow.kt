package io.github.numberonebot.chairplay.hud

import org.junit.Assume.assumeTrue
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.opengl.GL

/** Runs [body] with an open [HudPainter] in a hidden window's OpenGL; skips the test where there is no window. */
internal fun withHudPainter(painter: HudPainter = HudPainter({ error("not drawn") }), body: (HudPainter) -> Unit) {
    assumeTrue("no GLFW", glfwInit())
    try {
        glfwDefaultWindowHints()
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3)
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3)
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE)
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)
        val window = glfwCreateWindow(64, 64, "HUD test", 0, 0)
        assumeTrue("no window", window != 0L)
        glfwMakeContextCurrent(window)
        GL.createCapabilities()
        painter.open()
        body(painter)
        painter.close()
        glfwDestroyWindow(window)
    } finally {
        glfwTerminate()
    }
}
