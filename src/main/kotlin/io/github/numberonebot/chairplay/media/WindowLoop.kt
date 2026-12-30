package io.github.numberonebot.chairplay.media

import io.github.numberonebot.chairplay.appLog
import io.github.numberonebot.chairplay.config.WindowSize
import io.github.numberonebot.chairplay.config.fittedTo
import io.github.numberonebot.chairplay.config.isVisibleOn
import io.github.numberonebot.chairplay.config.openingSize
import io.github.numberonebot.chairplay.config.withPixels
import io.github.numberonebot.chairplay.input.Size
import io.github.numberonebot.chairplay.log.LogLevel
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
    // The HUD (over the AltScreen's picture) and the AltScreen's views come and go through black.
    private var viewFade: Fade<VideoWindow.View>? = null
    private var picture: Size? = null
    private val w = IntArray(1)
    private val h = IntArray(1)
    private var overlayOpen = false
    private var topLayerOpen = false
    // A pass found the context would not take (the PC asleep, a driver reset); the next that takes builds the GL afresh.
    private var contextLost = false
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
        closeWatch = hooks.watchClose(window)
        glfwSetWindowCloseCallback(window) { handle ->
            // The close button hides the window or takes it to the tray; a close asked from outside (taskkill) ends the app.
            val user = closeWatch?.userClosed() == true
            val stays = user && (hideOnClose || staysOnClose())
            // The main window's is a warning: a release's log then tells a close to the tray from the app's end.
            appLog.log(
                if (hideOnClose) LogLevel.INFO else LogLevel.WARNING,
                "window $title: close asked ${if (user) "by its close button" else "from outside"}, " + if (stays) "hidden" else "the app closes",
            )
            if (hideOnClose || stays) glfwSetWindowShouldClose(handle, false)
            if (hideOnClose) {
                if (user) applyShown(handle, false) else onOutsideClose()
            }
        }
        if (dragAnywhere) hooks.dragByPicture(window)
        WindowIcon.apply(window)
        tracker = PlacementTracker(window, restore?.maximized ?: false)
        if (restore?.fullscreen == true) commands.reopenFullscreen()
        glfwMakeContextCurrent(window)
        // Draw as soon as a frame is ready instead of waiting for vertical blank, which would add up to a frame.
        glfwSwapInterval(0)
        capabilities = GL.createCapabilities()
        installWindowInput(window, hooks, { event, size -> framebufferSize = size; inputHandler(event) },
            { key, action, mods -> keyHandler(key, action, mods) }, { scrollHandler(it) }, { characterHandler(it) }, { focusChanged(it) })
        val gl = PictureGl(commands.ground(window, child?.covers == true)).also { this@WindowLoop.gl = it }
        // Paint the title bar's ground from the start (black, but light under a light page), not the system's white.
        // It is drawn before the window shows, as OpenGL starts up, and once more as it shows, at a maximized one's new size.
        fun ground() {
            glfwGetFramebufferSize(window, w, h)
            gl.clear(w[0], h[0])
            glfwSwapBuffers(window)
        }
        ground()
        if (visible) {
            show(window, maximized = restore?.maximized == true)
            // Full screen at once, not after the other windows have opened.
            tracker?.let { commands.runPending(window, it, uiShown = child?.covers == true, pageShown = child?.covers == true) }
            ground()
        }
        // While an edge is dragged, Windows runs its own message loop, and runWindows' passes wait for it to end.
        // So the window draws, and lays out the web view, from the repaints Windows asks for meanwhile.
        // Otherwise the part it grows by stays white until the mouse lets go.
        glfwSetWindowRefreshCallback(window) { _ -> step() }
        running.set(true)
        child?.attach(hooks.nativeHandle(window))
    }

    /**
     * The window's first show, [maximized] if it was left so.
     *
     * Maximizing a hidden window leaves it hidden, so it is shown too. A shortcut can ask for a normal window, which
     * ends maximized, so it is set again then; a start asked minimized stays minimized.
     */
    private fun show(window: Long, maximized: Boolean) {
        if (maximized) glfwMaximizeWindow(window)
        glfwShowWindow(window)
        if (maximized && glfwGetWindowAttrib(window, GLFW_ICONIFIED) == GLFW_FALSE) glfwMaximizeWindow(window)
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
        // GLFW leaves no context current when wglMakeCurrent fails: draw nothing then, not into nothing.
        if (glfwGetCurrentContext() != window) return@with true.also { contextLost = true }
        GL.setCapabilities(capabilities)
        // After a sleep the picture's old objects draw it in wrong colors, so make them anew. The layers keep
        // theirs: a layer's close is final (the HUD's ends its repaint timer).
        if (contextLost) {
            contextLost = false
            this@WindowLoop.gl?.delete()
            this@WindowLoop.gl = PictureGl(commands.ground(window, child?.covers == true))
            picture = null
        }
        val gl = checkNotNull(this@WindowLoop.gl)
        tracker?.let { gl.ground = commands.runPending(window, it, uiShown = child?.covers == true, pageShown = child?.covers == true) }
        shownRequest.getAndSet(null)?.let { applyShown(window, it) }
        streamRequest.getAndSet(null)?.let { request ->
            minRequest.getAndSet(null)?.let { minSize = it }
            applyStream(window, request.size, request.pixelAspect)
        }
        keepsShapeRequest.getAndSet(null)?.let { applyKeepsShape(window, it) }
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
            picture = Size(fresh.width, fresh.height)
            pictureSize = WindowSize(fresh.width, fresh.height).withPixels(pixelAspect).let { Size(it.width, it.height) }
        }
        // A resize repaints the last picture even when no new one has arrived, or black before the first.
        glfwGetFramebufferSize(window, w, h)
        val resized = Size(w[0], h[0]).takeIf { it != framebufferSize && it.width > 0 && it.height > 0 }
        framebufferSize = Size(w[0], h[0])
        titles.next(framebufferSize, pictureSize)?.let { glfwSetWindowTitle(window, it) }
        resized?.let(onResize)
        // The settings cover CarPlay and leave it at once; the AltScreen's HUD and views change through black.
        child?.layout(w[0], h[0])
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
            else -> gl.draw(pictureSize, w[0], h[0])
        }
        gl.dim(1f - content.brightness, w[0], h[0])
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
        tracker?.let { runCatching { onPlacement(it.placement().copy(fullscreen = commands.keepsFullscreen(window))) } }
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
    val animating: Boolean get() = viewFade?.moving == true || owner.topLayer?.animating == true
}
