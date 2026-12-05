package io.github.numberonebot.chairplay.media

import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.config.fittedTo
import io.github.numberonebot.chairplay.config.isVisibleOn
import io.github.numberonebot.chairplay.config.openingSize
import io.github.numberonebot.chairplay.input.Size
import io.github.numberonebot.chairplay.platform.CloseWatch
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GLCapabilities
import org.lwjgl.opengl.GL33C.*

/**
 * [owner]'s GL-thread side: the GLFW window, its picture and its fades. It takes the requests other threads leave
 * in [owner] on each pass ([step]) and applies them; nothing here is touched off the main thread.
 */
internal class WindowLoop(private val owner: VideoWindow) {
    // GL-thread state of an open window.
    private var handle = 0L
    private var capabilities: GLCapabilities? = null
    private var tracker: PlacementTracker? = null
    // The picture's programs and textures, made once the window's context is current.
    private var gl: PictureGl? = null
    // The child (the settings over CarPlay) and the HUD (over the AltScreen's picture) each come and go through black.
    private var childFade: Fade<Boolean>? = null
    private var viewFade: Fade<VideoWindow.View>? = null
    private var picture: Size? = null
    private val w = IntArray(1)
    private val h = IntArray(1)
    private var overlayOpen = false
    private var topLayerOpen = false
    private var closeWatch: CloseWatch? = null

    /** Creates the window, hidden until it is in place, with its own GL context. GLFW is initialised. */
    fun open(): Unit = with(owner) {
        defaultWindowHints(startupShow = !hideOnClose) // the main window: the AltScreen and controls hide on close
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3)
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3)
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE)
        // Hidden until it is in place, so it does not flash at the default position first.
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)
        glfwWindowHint(GLFW_RESIZABLE, if (resizable) GLFW_TRUE else GLFW_FALSE)
        // GLFW scales a page's size by the monitor's scale as it creates the window, and again on WM_DPICHANGED.
        if (pageSized) glfwWindowHint(GLFW_SCALE_TO_MONITOR, GLFW_TRUE)
        val restore = placement?.takeIf { it.isVisibleOn(workAreas()) }
        val remembered = openingSize(WindowSize(width, height), restore, pageSized)
        val size = aspect?.let { remembered.fittedTo(it) } ?: remembered
        val window = glfwCreateWindow(size.width, size.height, title, 0, 0)
        check(window != 0L) { "cannot create the window" }
        handle = window.also { commands.open(it, pageShown = child?.covers == true) }
        // Windows applies it to edge drags only, so a maximized window still fills the screen.
        aspect?.let { glfwSetWindowAspectRatio(window, it.width, it.height) }
        if (restore != null) glfwSetWindowPos(window, restore.x, restore.y)
        hooks.paintTitleBar(window, dialog = !resizable)
        // A remembered or configured size below it grows to it here. It scales with the monitor, as the web view's
        // pages do, and follows the window to a monitor of another scale.
        // A window that keeps the picture's shape stops at the smallest size of that shape covering the minimum, so
        // the picture fills it there too.
        if (minSize != null) {
            limitSize(window)
            glfwSetWindowContentScaleCallback(window) { handle, _, _ -> limitSize(handle) }
        }
        if (hideOnClose) {
            closeWatch = hooks.watchClose(window)
            glfwSetWindowCloseCallback(window) { handle ->
                glfwSetWindowShouldClose(handle, false)
                // The close button hides the window; a close asked from outside (taskkill) ends the app.
                if (closeWatch?.userClosed() == true) applyShown(handle, false) else onOutsideClose()
            }
        }
        if (dragAnywhere) hooks.dragByPicture(window)
        WindowIcon.apply(window)
        tracker = PlacementTracker(window, restore?.maximized ?: false)
        if (visible) {
            if (restore?.maximized == true) glfwMaximizeWindow(window) else glfwShowWindow(window)
        }
        glfwMakeContextCurrent(window)
        // Draw as soon as a frame is ready instead of waiting for vertical blank, which would add up to a frame.
        glfwSwapInterval(0)
        capabilities = GL.createCapabilities()
        installWindowInput(window, hooks, { event, size -> framebufferSize = size; inputHandler(event) },
            { key, action, mods -> keyHandler(key, action, mods) }, { scrollHandler(it) }, { characterHandler(it) }, { focusChanged(it) })
        val gl = PictureGl(commands.ground(window, child?.covers == true)).also { this@WindowLoop.gl = it }
        // The title bar's ground from the start (black but under a light page), not the system's white till the first frame.
        glfwGetFramebufferSize(window, w, h)
        gl.clear(w[0], h[0])
        glfwSwapBuffers(window)
        // While an edge is dragged Windows runs its own message loop, and runWindows' passes wait for it to end: the
        // window draws, and lays out the web view, from the repaints Windows asks for meanwhile, or the part it grows
        // by stays white until the mouse lets go.
        glfwSetWindowRefreshCallback(window) { _ -> step() }
        running.set(true)
        child?.attach(hooks.nativeHandle(window))
    }

    private fun limitSize(window: Long): Unit = with(owner) {
        val min = minSize ?: return@with
        val scale = FloatArray(1)
        glfwGetWindowContentScale(window, scale, null)
        val size = windowSizeLimit(min, aspect, stream, scale[0], minScales)
        glfwSetWindowSizeLimits(window, size.width, size.height, GLFW_DONT_CARE, GLFW_DONT_CARE)
        minimumSize = Size(size.width, size.height)
    }

    /** [VideoWindow.setStream] on the GL thread: the new picture's shape and smallest size, and the window's size for it. */
    private fun applyStream(window: Long, size: WindowSize): Unit = with(owner) {
        val old = stream
        stream = size
        if (size == old) return@with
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
        if (glfwGetWindowMonitor(window) != 0L || glfwGetWindowAttrib(window, GLFW_MAXIMIZED) == GLFW_TRUE) return@with
        when {
            wasActual -> glfwSetWindowSize(window, size.width, size.height)
            aspect != null -> WindowSize(w[0], h[0]).fittedTo(size).let { glfwSetWindowSize(window, it.width, it.height) }
        }
    }

    private fun applyShown(window: Long, shown: Boolean): Unit = with(owner) {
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

    // Set while a pass runs, so a repaint Windows asks for in the middle of one does not start another.
    private var stepping = false

    /** One pass of the event loop for this window; false once it should close. */
    fun step(): Boolean {
        if (stepping) return true
        stepping = true
        try {
            return pass()
        } finally {
            stepping = false
        }
    }

    private fun pass(): Boolean = with(owner) {
        val window = handle
        if (glfwWindowShouldClose(window) || closing.get()) return@with false
        glfwMakeContextCurrent(window)
        GL.setCapabilities(capabilities)
        val gl = checkNotNull(this@WindowLoop.gl)
        tracker?.let { gl.ground = commands.apply(window, it, uiShown = child?.covers == true, pageShown = childFade?.shown ?: (child?.covers == true)) }
        shownRequest.getAndSet(null)?.let { applyShown(window, it) }
        streamRequest.getAndSet(null)?.let { size ->
            minRequest.getAndSet(null)?.let { minSize = it }
            applyStream(window, size)
        }
        resizeRequest.getAndSet(null)?.let { size ->
            if (glfwGetWindowMonitor(window) != 0L) return@let
            // A maximized window keeps filling the screen whatever size it is given.
            if (glfwGetWindowAttrib(window, GLFW_MAXIMIZED) == GLFW_TRUE) glfwRestoreWindow(window)
            glfwSetWindowSize(window, size.width, size.height)
        }
        if (clearRequest.getAndSet(false)) {
            latest.getAndSet(null)?.release()
            picture = null
            pictureSize = Size(0, 0)
        }
        val fresh = latest.getAndSet(null)
        if (fresh != null) {
            // glTexImage2D and glTexSubImage2D have read client memory by the time they return.
            gl.upload(fresh)
            reveal.picture(meanLuma(fresh))
            fresh.release()
            val size = Size(fresh.width, fresh.height)
            picture = size
            pictureSize = size
        }
        // A resize repaints the last picture even when no new one has arrived, or black before the first.
        glfwGetFramebufferSize(window, w, h)
        val resized = Size(w[0], h[0]).takeIf { it != framebufferSize && it.width > 0 && it.height > 0 }
        framebufferSize = Size(w[0], h[0])
        titles.next(framebufferSize, pictureSize)?.let { glfwSetWindowTitle(window, it) }
        resized?.let(onResize)
        // What the window shows changes through black: the settings over CarPlay, the AltScreen's HUD and its views.
        val cover = child?.let { visible -> (childFade ?: Fade(visible.covers).also { childFade = it }).apply { update(visible.covers) } }
        child?.layout(w[0], h[0], cover?.shown ?: true)
        val wanted = view
        val content = (viewFade ?: Fade(wanted).also { viewFade = it }).apply { update(wanted, reveal.open()) }
        if (content.shown == wanted) {
            onBlack.getAndSet(null)?.let { ask ->
                // Black on another of the iPhone's views: it waits for the view's pictures. The HUD needs none, and a
                // change taken back before black never left the view on screen.
                val wait = if (content.brightness == 0f && !wanted.hud) reveal.hold() else null
                Thread({
                    val drawn = ask()
                    wait?.let { reveal.sent(it, drawn) }
                }, "view-ask").apply { isDaemon = true }.start()
            }
        }
        val showsHud = content.shown.hud
        val shown = picture
        val layer = overlay
        when {
            showsHud -> {
                gl.clear(w[0], h[0])
                if (layer != null) {
                    if (!overlayOpen) {
                        layer.open()
                        overlayOpen = true
                    }
                    layer.paint(w[0], h[0])
                    // The overlay changes GL state; the picture's own is set again for the next pass.
                    gl.restore()
                }
            }
            shown == null -> gl.clear(w[0], h[0])
            else -> gl.draw(shown, w[0], h[0])
        }
        gl.dim(1f - minOf(cover?.brightness ?: 1f, content.brightness), w[0], h[0])
        topLayer?.let { top ->
            if (!topLayerOpen) {
                top.open()
                topLayerOpen = true
            }
            // Over the whole window, not the picture's letterbox, and after the dimming: a change of view fades under it.
            glViewport(0, 0, w[0], h[0])
            top.paint(w[0], h[0])
            gl.restore()
        }
        drawFrame(gl, w[0], h[0])
        val shot = screenshotRequest.getAndSet(null)
        if (shot != null && showsHud) {
            // The HUD is ours, not the iPhone's picture: save what the window shows.
            val pixels = gl.readFramebuffer(w[0], h[0])
            val (fw, fh) = w[0] to h[0]
            Thread({ shot(screenshotImage(fw, fh, pixels)) }, "screenshot").apply { isDaemon = true }.start()
        }
        glfwSwapBuffers(window)
        if (fresh != null) onFrameShown()
        if (shot != null && !showsHud && shown != null) {
            val pixels = gl.readPicture(shown)
            Thread({ shot(screenshotImage(shown.width, shown.height, pixels)) }, "screenshot").apply { isDaemon = true }.start()
        }
        true
    }

    /** Hands over the place, frees the GL objects and destroys the window. */
    fun dispose(): Unit = with(owner) {
        val window = handle
        if (window == 0L) return@with
        running.set(false)
        latest.getAndSet(null)?.release()
        tracker?.let { runCatching { onPlacement(it.placement()) } }
        glfwMakeContextCurrent(window)
        GL.setCapabilities(capabilities)
        if (overlayOpen) runCatching { overlay?.close() }
        overlayOpen = false
        if (topLayerOpen) runCatching { topLayer?.close() }
        topLayerOpen = false
        child?.let { runCatching { it.detach() } }
        this@WindowLoop.gl?.delete()
        this@WindowLoop.gl = null
        glfwMakeContextCurrent(0)
        glfwDestroyWindow(window)
        handle = 0L
    }

    /** The safe-area frame [VideoWindow.showFrame] asked for, while it lasts, over the picture as the window fits it in. */
    private fun drawFrame(gl: PictureGl, fw: Int, fh: Int): Unit = with(owner) {
        val request = frame ?: return@with
        if (System.nanoTime() >= request.until) {
            frame = null
            return@with
        }
        if (fw == 0 || fh == 0) return@with
        val shape = frameShape(picture, stream, opened = Size(width, height))
        val rect = safeAreaRect(shape, fw, fh, request.top, request.bottom, request.left, request.right, request.of ?: shape)
        gl.frame(rect, fw, fh)
    }

    /** Whether a fade or the top layer's motion is under way, which needs passes of the loop at the screen's pace. */
    val animating: Boolean get() = childFade?.moving == true || viewFade?.moving == true || owner.topLayer?.animating == true
}
